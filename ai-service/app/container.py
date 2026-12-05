from dataclasses import dataclass

from sqlalchemy.engine import Engine
from sqlalchemy.orm import Session, sessionmaker

from app.analysis import AnalysisService
from app.classification import ClassificationService
from app.config import Settings
from app.db import Base, make_engine, make_session_factory, session_scope
from app.documents import DocumentService
from app.embeddings import Embedder, build_embedder
from app.events import TicketCreatedHandler
from app.llm.providers import build_provider
from app.llm.resilient import CircuitBreaker, ResilientLLM, UsageRecord
from app.models import LlmUsage
from app.rag import RagService
from app.vectorstore import VectorStore, build_vector_store


@dataclass
class Container:
    settings: Settings
    engine: Engine
    session_factory: sessionmaker[Session]
    llm: ResilientLLM
    embedder: Embedder
    store: VectorStore
    classifier: ClassificationService
    analysis: AnalysisService
    rag: RagService
    documents: DocumentService
    handler: TicketCreatedHandler


def build_container(settings: Settings, *, llm: ResilientLLM | None = None, embedder: Embedder | None = None,
                    store: VectorStore | None = None, engine: Engine | None = None) -> Container:
    """Assemblage des composants. Les paramètres optionnels permettent d'injecter des doublures en test."""
    engine = engine or make_engine(settings.database_url)
    if settings.auto_create_tables:
        Base.metadata.create_all(engine)
    factory = make_session_factory(engine)

    def record_usage(record: UsageRecord) -> None:
        with session_scope(factory) as session:
            session.add(LlmUsage(provider=record.provider, model=record.model, purpose=record.purpose,
                                 prompt_tokens=record.prompt_tokens, completion_tokens=record.completion_tokens,
                                 latency_ms=record.latency_ms, success=record.success, error=record.error))

    llm = llm or ResilientLLM(build_provider(settings), settings.llm_max_retries,
                              CircuitBreaker(settings.llm_breaker_threshold, settings.llm_breaker_reset_seconds), record_usage)
    embedder = embedder or build_embedder(settings)
    store = store or build_vector_store(settings.vector_store, factory, settings.chroma_host, settings.chroma_port)
    classifier = ClassificationService(llm)
    analysis = AnalysisService(classifier, llm, embedder, store, settings.rag_min_score, settings.similar_min_score)
    rag = RagService(llm, embedder, store, settings.rag_top_k, settings.rag_min_score)
    documents = DocumentService(factory, rag, settings.storage_dir, settings.max_document_bytes, settings.max_pdf_pages)
    return Container(settings, engine, factory, llm, embedder, store, classifier, analysis, rag, documents,
                     TicketCreatedHandler(factory, analysis))
