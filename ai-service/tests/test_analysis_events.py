import asyncio
import json

import pytest
from sqlalchemy import select

from app.analysis import AnalysisService, TicketInput, extractive_summary
from app.classification import ClassificationService
from app.db import session_scope
from app.embeddings import EmbeddingUnavailable, HashingEmbedder
from app.events import EventEnvelope, InvalidEvent, parse_envelope, relay_once
from app.llm.base import TransientLLMError
from app.llm.providers import FakeProvider
from app.models import OutboxEvent, ProcessedEvent, TicketAnalysis
from app.vectorstore import InMemoryVectorStore, VectorStoreUnavailable
from tests.conftest import make_llm

LLM_JSON = json.dumps({"category": "NETWORK", "priority": "HIGH", "incident_type": "CONNECTIVITY", "department": "IT",
                       "required_skills": ["NETWORK_ADMINISTRATION"]})


def responder(system: str, user: str) -> str:
    if "résumé factuel" in system:
        return json.dumps({"summary": "Perte de connexion Wi-Fi depuis ce matin.", "possible_causes": ["Point d'accès à redémarrer", "Problème DHCP"]})
    return LLM_JSON


def created_event(ticket_id=42, description="Mon ordinateur ne se connecte plus au Wi-Fi depuis ce matin.", event_id="11111111-1111-1111-1111-111111111111"):
    return parse_envelope(json.dumps({
        "eventId": event_id, "eventType": "TicketCreated", "version": 1, "occurredAt": "2026-11-23T10:00:00Z",
        "correlationId": "corr-abcdef12", "producer": "ticket-service",
        "data": {"ticketId": ticket_id, "reference": f"TCK-2026-{ticket_id:06d}", "title": "Wi-Fi inaccessible",
                 "description": description, "category": "OTHER", "priority": "MEDIUM", "createdBy": 10}}))


def outbox_rows(container):
    with session_scope(container.session_factory) as session:
        return session.execute(select(OutboxEvent).order_by(OutboxEvent.id)).scalars().all()


def test_envelope_parsing_and_poison_messages():
    event = created_event()
    assert event.event_type == "TicketCreated" and event.data["ticketId"] == 42 and event.correlation_id == "corr-abcdef12"
    for bad in ("pas du json", "[]", '{"eventType":"X","data":{}}', '{"eventId":"1","eventType":"X"}', '{"eventId":"1","eventType":"X","data":[]}'):
        with pytest.raises(InvalidEvent):
            parse_envelope(bad)


def test_analysis_with_llm_produces_classification_summary_and_causes(build):
    container = build(make_llm(FakeProvider(responder)))
    result = container.analysis.analyze(TicketInput(42, "TCK-42", "Wi-Fi inaccessible", "Plus de connexion Wi-Fi"))
    assert result.source == "LLM" and result.classification.priority == "HIGH"
    assert result.summary.startswith("Perte de connexion") and len(result.possible_causes) == 2


def test_analysis_without_llm_still_succeeds_with_rules():
    llm = make_llm()
    service = AnalysisService(ClassificationService(llm), llm, HashingEmbedder(384), InMemoryVectorStore(), 0.12, 0.25)
    result = service.analyze(TicketInput(1, None, "Wi-Fi inaccessible", "Mon ordinateur ne se connecte plus au Wi-Fi"))
    assert result.source == "FALLBACK" and result.classification.category == "NETWORK"
    assert result.summary is None and result.possible_causes == []  # description courte : pas de résumé inventé


def test_long_descriptions_get_an_extractive_summary_without_llm():
    long_text = "Depuis ce matin le poste ne démarre plus. " + "Il affiche un écran noir avec un curseur clignotant. " * 12
    summary = extractive_summary(long_text)
    assert summary and len(summary) <= 290 and summary.startswith("Depuis ce matin")
    assert extractive_summary("Court.") is None


def test_similar_tickets_and_documentation_are_found(build):
    container = build()
    analysis = container.analysis
    analysis.index_ticket(TicketInput(7, "TCK-7", "Wi-Fi coupé au 2e étage", "Le wifi du deuxième étage est coupé depuis hier"))
    analysis.index_ticket(TicketInput(8, "TCK-8", "Imprimante en panne", "Plus d'encre dans l'imprimante du service"))
    container.rag.ingest(3, "guide-wifi.pdf", [(5, "Redémarrer le point d'accès wifi du deuxième étage en cas de coupure")])

    result = analysis.analyze(TicketInput(42, "TCK-42", "Wi-Fi inaccessible", "Le wifi du deuxième étage ne fonctionne plus, coupure"))

    assert [s["id"] for s in result.similar_tickets] == [7]
    assert result.recommended_docs == [{"documentId": 3, "filename": "guide-wifi.pdf", "page": 5}]


def test_a_ticket_is_never_similar_to_itself(build):
    container = build()
    ticket = TicketInput(9, "TCK-9", "Écran noir", "L'écran reste noir au démarrage")
    container.analysis.index_ticket(ticket)
    assert container.analysis.analyze(ticket).similar_tickets == []


def test_vector_store_outage_does_not_block_the_analysis():
    class Down(InMemoryVectorStore):
        def query(self, *a, **k):
            raise VectorStoreUnavailable("chroma injoignable")

        def upsert(self, *a, **k):
            raise VectorStoreUnavailable("chroma injoignable")

    class NoEmbeddings:
        dimensions = 4

        def embed(self, texts):
            raise EmbeddingUnavailable("API embeddings KO")

    llm = make_llm()
    for store, embedder in ((Down(), HashingEmbedder(8)), (InMemoryVectorStore(), NoEmbeddings())):
        service = AnalysisService(ClassificationService(llm), llm, embedder, store, 0.12, 0.25)
        ticket = TicketInput(1, None, "Wi-Fi", "Le wifi ne marche pas")
        result = service.analyze(ticket)
        assert result.classification.category == "NETWORK" and result.similar_tickets == [] and result.recommended_docs == []
        assert service.index_ticket(ticket) is False


def test_handler_stores_the_analysis_and_writes_a_ticket_analyzed_event(build):
    container = build(make_llm(FakeProvider(responder)))

    assert container.handler.handle(created_event()) is True

    with session_scope(container.session_factory) as session:
        analysis = session.get(TicketAnalysis, 42)
        assert analysis.category == "NETWORK" and analysis.priority == "HIGH" and analysis.source == "LLM"
        assert session.get(ProcessedEvent, ("11111111-1111-1111-1111-111111111111", "ai-service.ticket-created")) is not None
    rows = outbox_rows(container)
    assert len(rows) == 1 and rows[0].routing_key == "ticket.analyzed" and rows[0].published_at is None
    envelope = json.loads(rows[0].payload)
    assert envelope["eventType"] == "TicketAnalyzed" and envelope["producer"] == "ai-service"
    assert envelope["correlationId"] == "corr-abcdef12" and envelope["eventId"] == rows[0].event_id
    assert envelope["data"] == {
        "ticketId": 42, "reference": "TCK-2026-000042", "category": "NETWORK", "priority": "HIGH",
        "incidentType": "CONNECTIVITY", "department": "IT", "requiredSkills": ["NETWORK_ADMINISTRATION"],
        "summary": "Perte de connexion Wi-Fi depuis ce matin.", "possibleCauses": ["Point d'accès à redémarrer", "Problème DHCP"],
        "similarTicketIds": [], "source": "LLM"}


def test_scenario_2_llm_provider_down_ticket_is_still_analysed_by_rules(build):
    """Scénario 2 du cahier des charges : fournisseur LLM indisponible -> la création continue, l'IA se dégrade."""
    class Down:
        name, model = "down", "x"

        def complete(self, *a, **k):
            raise TransientLLMError("HTTP 503")

    container = build(make_llm(Down(), max_retries=1))

    assert container.handler.handle(created_event()) is True

    envelope = json.loads(outbox_rows(container)[0].payload)
    assert envelope["data"]["source"] == "FALLBACK" and envelope["data"]["category"] == "NETWORK"
    assert envelope["data"]["possibleCauses"] == []


def test_handler_is_idempotent(build):
    container = build()
    assert container.handler.handle(created_event()) is True
    assert container.handler.handle(created_event()) is False  # même eventId : doublon ignoré
    assert len(outbox_rows(container)) == 1


def test_reanalysing_a_ticket_replaces_the_stored_analysis(build):
    container = build()
    container.handler.handle(created_event(event_id="aaaaaaaa-0000-0000-0000-000000000001"))
    container.handler.handle(created_event(event_id="aaaaaaaa-0000-0000-0000-000000000002", description="Urgent : serveur de production down, tout le monde est bloqué"))
    with session_scope(container.session_factory) as session:
        assert len(session.execute(select(TicketAnalysis)).scalars().all()) == 1


def test_other_event_types_and_broken_tickets(build):
    container = build()
    other = EventEnvelope("22222222-0000-0000-0000-000000000000", "TicketUpdated", None, None, None, {"ticketId": 1})
    assert container.handler.handle(other) is False
    broken = EventEnvelope("33333333-0000-0000-0000-000000000000", "TicketCreated", None, None, None, {"title": "sans id"})
    with pytest.raises(InvalidEvent):
        container.handler.handle(broken)
    assert outbox_rows(container) == []


class FakePublisher:
    def __init__(self, fail_after=None):
        self.sent, self.fail_after = [], fail_after

    async def publish(self, routing_key, body, message_id, correlation_id):
        if self.fail_after is not None and len(self.sent) >= self.fail_after:
            raise ConnectionError("broker indisponible")
        self.sent.append((routing_key, json.loads(body), message_id, correlation_id))


def test_relay_publishes_pending_events_once_and_in_order(build):
    container = build()
    for i in range(3):
        container.handler.handle(created_event(ticket_id=100 + i, event_id=f"bbbbbbbb-0000-0000-0000-00000000000{i}"))
    publisher = FakePublisher()

    assert asyncio.run(relay_once(container.session_factory, publisher)) == 3
    assert [m[1]["data"]["ticketId"] for m in publisher.sent] == [100, 101, 102]
    assert all(r.published_at is not None for r in outbox_rows(container))
    assert asyncio.run(relay_once(container.session_factory, publisher)) == 0  # rien n'est republié


def test_broker_outage_keeps_events_in_the_outbox_until_it_recovers(build):
    container = build()
    for i in range(3):
        container.handler.handle(created_event(ticket_id=200 + i, event_id=f"cccccccc-0000-0000-0000-00000000000{i}"))

    flaky = FakePublisher(fail_after=1)
    with pytest.raises(ConnectionError):
        asyncio.run(relay_once(container.session_factory, flaky))
    assert [r.published_at is not None for r in outbox_rows(container)] == [True, False, False]

    healthy = FakePublisher()
    assert asyncio.run(relay_once(container.session_factory, healthy)) == 2
    assert [m[1]["data"]["ticketId"] for m in healthy.sent] == [201, 202]


class FakeMessage:
    def __init__(self, body: bytes):
        self.body, self.acked, self.rejected = body, False, None

    async def ack(self):
        self.acked = True

    async def reject(self, requeue):
        self.rejected = requeue


def rabbit_service(container, handler):
    from app.messaging import RabbitService
    return RabbitService(container.settings, handler, container.session_factory)


def test_message_is_acknowledged_after_successful_handling(build):
    container = build()
    message = FakeMessage(json.dumps({"eventId": "dddddddd-0000-0000-0000-000000000001", "eventType": "TicketCreated",
                                      "data": {"ticketId": 5, "title": "Wi-Fi", "description": "Le wifi ne marche pas"}}).encode())
    asyncio.run(rabbit_service(container, container.handler)._on_message(message))
    assert message.acked and message.rejected is None and len(outbox_rows(container)) == 1


def test_poison_message_is_rejected_without_requeue_so_it_goes_to_the_dlq(build):
    container = build()
    message = FakeMessage(b"ceci n'est pas du JSON")
    asyncio.run(rabbit_service(container, container.handler)._on_message(message))
    assert not message.acked and message.rejected is False


def test_persistent_handler_failure_is_retried_three_times_then_rejected(build, monkeypatch):
    container = build()

    class Failing:
        calls = 0

        def handle(self, event):
            Failing.calls += 1
            raise RuntimeError("base indisponible")

    async def no_sleep(_seconds):
        return None

    monkeypatch.setattr("app.messaging.asyncio.sleep", no_sleep)
    message = FakeMessage(json.dumps({"eventId": "eeeeeeee-0000-0000-0000-000000000001", "eventType": "TicketCreated", "data": {"ticketId": 1}}).encode())
    asyncio.run(rabbit_service(container, Failing())._on_message(message))
    assert Failing.calls == 3 and not message.acked and message.rejected is False
