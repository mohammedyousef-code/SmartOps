"""Documents techniques : validation, stockage, extraction du texte PDF, indexation."""
import logging
import re
import uuid
from pathlib import Path

from pypdf import PdfReader
from sqlalchemy.orm import Session, sessionmaker

from app.db import session_scope
from app.models import Document
from app.rag import RagService

log = logging.getLogger("smartops.documents")


class InvalidDocument(ValueError):
    """Fichier refusé (type, taille, contenu)."""


def sanitize_filename(name: str) -> str:
    base = re.split(r"[\\/]", name)[-1]
    cleaned = re.sub(r"[^A-Za-z0-9._-]", "_", base)
    return cleaned[:100] if len(cleaned) <= 100 else cleaned[:96] + ".pdf"


def validate_pdf(filename: str | None, content: bytes, max_bytes: int) -> str:
    if not filename or not filename.lower().endswith(".pdf"):
        raise InvalidDocument("Seuls les fichiers PDF sont acceptés")
    if not content:
        raise InvalidDocument("Le fichier est vide")
    if len(content) > max_bytes:
        raise InvalidDocument(f"Le fichier dépasse la taille maximale de {max_bytes // (1024 * 1024)} Mo")
    if not content.startswith(b"%PDF"):
        raise InvalidDocument("Le contenu du fichier ne correspond pas à un PDF")
    return sanitize_filename(filename)


def extract_pages(path: Path, max_pages: int) -> list[tuple[int, str]]:
    reader = PdfReader(str(path))
    if reader.is_encrypted:
        raise InvalidDocument("Les PDF protégés par mot de passe ne sont pas pris en charge")
    pages = []
    for number, page in enumerate(reader.pages[:max_pages], start=1):
        text = (page.extract_text() or "").strip()
        if text:
            pages.append((number, text))
    if not pages:
        raise InvalidDocument("Aucun texte extractible (PDF scanné ? l'OCR n'est pas pris en charge)")
    return pages


class DocumentService:
    def __init__(self, session_factory: sessionmaker[Session], rag: RagService, storage_dir: str,
                 max_bytes: int, max_pages: int):
        self._factory = session_factory
        self._rag = rag
        self._dir = Path(storage_dir) / "documents"
        self._max_bytes = max_bytes
        self._max_pages = max_pages

    def register(self, filename: str | None, content: bytes, uploaded_by: int) -> Document:
        safe_name = validate_pdf(filename, content, self._max_bytes)
        self._dir.mkdir(parents=True, exist_ok=True)
        path = self._dir / f"{uuid.uuid4()}.pdf"
        path.write_bytes(content)
        with session_scope(self._factory) as session:
            document = Document(filename=safe_name, storage_path=str(path), size_bytes=len(content),
                                uploaded_by=uploaded_by, status="PROCESSING")
            session.add(document)
            session.flush()
            return document

    def process(self, document_id: int) -> None:
        """Extraction + indexation (exécutée en tâche de fond). Le résultat est visible dans le statut du document."""
        with session_scope(self._factory) as session:
            document = session.get(Document, document_id)
            if document is None:
                return
            path, filename = Path(document.storage_path), document.filename
        try:
            pages = extract_pages(path, self._max_pages)
            count = self._rag.ingest(document_id, filename, pages)
            self._set_status(document_id, "INDEXED", count, None)
        except Exception as exc:  # échec visible par l'utilisateur, jamais silencieux
            log.exception("Indexation du document %s en échec", document_id)
            self._set_status(document_id, "FAILED", 0, str(exc)[:500])

    def _set_status(self, document_id: int, status: str, chunks: int, error: str | None) -> None:
        with session_scope(self._factory) as session:
            document = session.get(Document, document_id)
            if document is not None:
                document.status, document.chunk_count, document.error = status, chunks, error

    def list(self) -> list[Document]:
        with session_scope(self._factory) as session:
            return list(session.query(Document).order_by(Document.id.desc()).all())

    def delete(self, document_id: int) -> bool:
        with session_scope(self._factory) as session:
            document = session.get(Document, document_id)
            if document is None:
                return False
            path = Path(document.storage_path)
            session.delete(document)
        try:
            self._rag.delete_document(document_id)
        finally:
            path.unlink(missing_ok=True)
        return True
