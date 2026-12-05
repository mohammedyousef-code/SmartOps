import logging
from datetime import datetime, timedelta, timezone

from fastapi import APIRouter, BackgroundTasks, Depends, File, HTTPException, Request, UploadFile
from sqlalchemy import select

from app.container import Container
from app.db import session_scope
from app.documents import InvalidDocument
from app.embeddings import EmbeddingUnavailable
from app.models import LlmUsage, TicketAnalysis
from app.schemas import (AnalysisResponse, ClassifyRequest, ClassifyResponse, DocumentResponse, RagRequest, RagResponse,
                         RagSourceResponse, UsageDay, UsageResponse)
from app.security import CurrentUser, get_current_user, require_roles
from app.vectorstore import VectorStoreUnavailable

log = logging.getLogger("smartops.api")
router = APIRouter()

TECH_ROLES = ("ADMIN", "MANAGER", "TECHNICIAN")


def container(request: Request) -> Container:
    return request.app.state.container


@router.post("/ai/classify", response_model=ClassifyResponse)
def classify(body: ClassifyRequest, c: Container = Depends(container), _: CurrentUser = Depends(get_current_user)):
    """Suggestion de catégorie, priorité, type, département et compétences pour un texte libre (formulaire de ticket).
    Toujours disponible : sans LLM, les règles prennent le relais (source = FALLBACK)."""
    classification, source = c.classifier.classify(body.text)
    return ClassifyResponse(**classification.model_dump(), source=source)


@router.get("/ai/tickets/{ticket_id}/analysis", response_model=AnalysisResponse)
def ticket_analysis(ticket_id: int, c: Container = Depends(container), _: CurrentUser = Depends(require_roles(*TECH_ROLES))):
    with session_scope(c.session_factory) as session:
        analysis = session.get(TicketAnalysis, ticket_id)
        if analysis is None:
            raise HTTPException(status_code=404, detail="Aucune analyse disponible pour ce ticket (en cours ou pas encore reçue)")
        return AnalysisResponse.model_validate(analysis)


@router.post("/ai/rag/query", response_model=RagResponse)
def rag_query(body: RagRequest, c: Container = Depends(container), _: CurrentUser = Depends(require_roles(*TECH_ROLES))):
    try:
        answer = c.rag.answer(body.question)
    except (EmbeddingUnavailable, VectorStoreUnavailable) as exc:
        log.warning("Recherche documentaire indisponible : %s", exc)
        raise HTTPException(status_code=503, detail="La recherche documentaire est temporairement indisponible") from exc
    return RagResponse(answer=answer.answer, sufficient=answer.sufficient, degraded=answer.degraded,
                       sources=[RagSourceResponse(document_id=s.document_id, filename=s.filename, page=s.page, excerpt=s.excerpt)
                                for s in answer.sources])


@router.get("/documents", response_model=list[DocumentResponse])
def list_documents(c: Container = Depends(container), _: CurrentUser = Depends(require_roles(*TECH_ROLES))):
    return [DocumentResponse.model_validate(d) for d in c.documents.list()]


@router.post("/documents", response_model=DocumentResponse, status_code=202)
async def upload_document(background: BackgroundTasks, file: UploadFile = File(...), c: Container = Depends(container),
                          user: CurrentUser = Depends(require_roles("ADMIN"))):
    """Réception immédiate (202) ; l'extraction et l'indexation se font en tâche de fond (statut PROCESSING -> INDEXED/FAILED)."""
    content = await file.read(c.settings.max_document_bytes + 1)
    try:
        document = c.documents.register(file.filename, content, user.id)
    except InvalidDocument as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    background.add_task(c.documents.process, document.id)
    return DocumentResponse.model_validate(document)


@router.delete("/documents/{document_id}", status_code=204)
def delete_document(document_id: int, c: Container = Depends(container), _: CurrentUser = Depends(require_roles("ADMIN"))):
    try:
        found = c.documents.delete(document_id)
    except VectorStoreUnavailable as exc:
        raise HTTPException(status_code=503, detail="Base vectorielle indisponible : suppression des passages impossible") from exc
    if not found:
        raise HTTPException(status_code=404, detail="Document introuvable")


@router.get("/ai/usage", response_model=UsageResponse)
def usage(c: Container = Depends(container), _: CurrentUser = Depends(require_roles("ADMIN", "MANAGER"))):
    """Consommation de tokens et latence du fournisseur LLM (30 derniers jours)."""
    since = datetime.now(timezone.utc) - timedelta(days=30)
    with session_scope(c.session_factory) as session:
        rows = session.execute(select(LlmUsage).where(LlmUsage.created_at >= since)).scalars().all()
        total = len(rows)
        failed = sum(1 for r in rows if not r.success)
        latencies = [r.latency_ms for r in rows if r.success]
        days: dict[str, list[int]] = {}
        for r in rows:
            d = days.setdefault(r.created_at.strftime("%Y-%m-%d"), [0, 0, 0])
            d[0] += 1
            d[1] += r.prompt_tokens
            d[2] += r.completion_tokens
        return UsageResponse(
            provider=c.llm.provider.name, model=c.llm.provider.model, configured=c.llm.configured, circuit=c.llm.breaker.state,
            total_requests=total, failed_requests=failed, prompt_tokens=sum(r.prompt_tokens for r in rows),
            completion_tokens=sum(r.completion_tokens for r in rows),
            average_latency_ms=round(sum(latencies) / len(latencies), 1) if latencies else None,
            by_day=[UsageDay(day=k, requests=v[0], prompt_tokens=v[1], completion_tokens=v[2]) for k, v in sorted(days.items())])
