"""Événements RabbitMQ : lecture de l'enveloppe, traitement de TicketCreated, outbox vers TicketAnalyzed."""
import asyncio
import json
import logging
import uuid
from dataclasses import dataclass
from datetime import datetime, timezone
from typing import Any, Protocol

from sqlalchemy import select
from sqlalchemy.orm import Session, sessionmaker

from app.analysis import AnalysisResult, AnalysisService, TicketInput
from app.db import session_scope
from app.metrics import EVENTS_HANDLED
from app.models import OutboxEvent, ProcessedEvent, TicketAnalysis, utcnow

log = logging.getLogger("smartops.events")

CONSUMER = "ai-service.ticket-created"
EXCHANGE = "smartops.events"
QUEUE = "ai.ticket-created"


class InvalidEvent(ValueError):
    """Message illisible ou incomplet : après les essais, il part en DLQ."""


@dataclass
class EventEnvelope:
    event_id: str
    event_type: str
    occurred_at: str | None
    correlation_id: str | None
    producer: str | None
    data: dict[str, Any]


def parse_envelope(body: bytes | str) -> EventEnvelope:
    try:
        root = json.loads(body)
    except (ValueError, TypeError) as exc:
        raise InvalidEvent("JSON invalide") from exc
    if not isinstance(root, dict):
        raise InvalidEvent("Enveloppe d'événement invalide")
    event_id, event_type, data = root.get("eventId"), root.get("eventType"), root.get("data")
    if not event_id or not event_type or not isinstance(data, dict):
        raise InvalidEvent("Enveloppe incomplète (eventId, eventType et data sont obligatoires)")
    return EventEnvelope(str(event_id), str(event_type), root.get("occurredAt"), root.get("correlationId"),
                         root.get("producer"), data)


def analyzed_event(event_id: str, correlation_id: str | None, result: AnalysisResult) -> dict[str, Any]:
    c = result.classification
    return {
        "eventId": event_id, "eventType": "TicketAnalyzed", "version": 1,
        "occurredAt": datetime.now(timezone.utc).isoformat(), "correlationId": correlation_id, "producer": "ai-service",
        "data": {
            "ticketId": result.ticket_id, "reference": result.reference, "category": c.category, "priority": c.priority,
            "incidentType": c.incident_type, "department": c.department, "requiredSkills": c.required_skills,
            "summary": result.summary, "possibleCauses": result.possible_causes,
            "similarTicketIds": [s["id"] for s in result.similar_tickets if s.get("id") is not None],
            "source": result.source,
        },
    }


class TicketCreatedHandler:
    """Analyse un ticket créé. Idempotent ; l'analyse et l'événement TicketAnalyzed sont écrits dans UNE transaction (outbox)."""

    def __init__(self, session_factory: sessionmaker[Session], analysis: AnalysisService):
        self._factory = session_factory
        self._analysis = analysis

    def handle(self, event: EventEnvelope) -> bool:
        if event.event_type != "TicketCreated":
            EVENTS_HANDLED.labels(event.event_type, "ignored").inc()
            return False
        with session_scope(self._factory) as session:
            if session.get(ProcessedEvent, (event.event_id, CONSUMER)) is not None:
                EVENTS_HANDLED.labels(event.event_type, "duplicate").inc()
                return False

        data = event.data
        try:
            ticket = TicketInput(int(data["ticketId"]), data.get("reference"), str(data.get("title") or ""),
                                 str(data.get("description") or ""))
        except (KeyError, TypeError, ValueError) as exc:
            raise InvalidEvent("TicketCreated sans ticketId exploitable") from exc

        result = self._analysis.analyze(ticket)  # appels réseau (LLM, embeddings) HORS transaction

        out_id = str(uuid.uuid4())
        with session_scope(self._factory) as session:
            if session.get(ProcessedEvent, (event.event_id, CONSUMER)) is not None:
                return False
            session.add(ProcessedEvent(event_id=event.event_id, consumer=CONSUMER, processed_at=utcnow()))
            c = result.classification
            session.merge(TicketAnalysis(
                ticket_id=result.ticket_id, reference=result.reference, category=c.category, priority=c.priority,
                incident_type=c.incident_type, department=c.department, required_skills=c.required_skills,
                summary=result.summary, possible_causes=result.possible_causes, similar_tickets=result.similar_tickets,
                recommended_docs=result.recommended_docs, source=result.source, created_at=utcnow()))
            payload = analyzed_event(out_id, event.correlation_id, result)
            session.add(OutboxEvent(event_id=out_id, event_type="TicketAnalyzed", routing_key="ticket.analyzed",
                                    payload=json.dumps(payload, ensure_ascii=False), correlation_id=event.correlation_id,
                                    created_at=utcnow()))
        self._analysis.index_ticket(ticket)  # après le commit : un échec d'indexation n'annule pas l'analyse
        EVENTS_HANDLED.labels(event.event_type, "processed").inc()
        return True


class Publisher(Protocol):
    async def publish(self, routing_key: str, body: bytes, message_id: str, correlation_id: str | None) -> None: ...


def _pending(factory: sessionmaker[Session], limit: int) -> list[tuple[int, str, str, str, str | None]]:
    with session_scope(factory) as session:
        rows = session.execute(select(OutboxEvent).where(OutboxEvent.published_at.is_(None))
                               .order_by(OutboxEvent.id).limit(limit)).scalars().all()
        return [(r.id, r.event_id, r.routing_key, r.payload, r.correlation_id) for r in rows]


def _mark_published(factory: sessionmaker[Session], row_id: int) -> None:
    with session_scope(factory) as session:
        session.get(OutboxEvent, row_id).published_at = utcnow()


async def relay_once(factory: sessionmaker[Session], publisher: Publisher, limit: int = 50) -> int:
    """Publie les événements en attente, dans l'ordre. S'arrête à la première erreur (broker indisponible) :
    les événements restent en base et sont republiés plus tard — au moins une fois."""
    published = 0
    for row_id, event_id, routing_key, payload, correlation_id in await asyncio.to_thread(_pending, factory, limit):
        await publisher.publish(routing_key, payload.encode("utf-8"), event_id, correlation_id)
        await asyncio.to_thread(_mark_published, factory, row_id)
        published += 1
    return published
