import math
from dataclasses import dataclass, field
from typing import Any, Protocol

from sqlalchemy import delete, func, select
from sqlalchemy.orm import Session, sessionmaker

from app.db import session_scope
from app.models import VectorEntry


class VectorStoreUnavailable(Exception):
    """Base vectorielle injoignable : la recherche est dégradée, le reste du service continue."""


@dataclass
class VectorHit:
    id: str
    score: float  # similarité cosinus, 1 = identique
    text: str
    metadata: dict[str, Any] = field(default_factory=dict)


class VectorStore(Protocol):
    def upsert(self, collection: str, ids: list[str], embeddings: list[list[float]], texts: list[str],
               metadatas: list[dict[str, Any]]) -> None: ...

    def query(self, collection: str, embedding: list[float], top_k: int) -> list[VectorHit]: ...

    def delete_owner(self, collection: str, owner_id: int) -> None: ...

    def count(self, collection: str) -> int: ...

    def ping(self) -> bool: ...


def cosine(a: list[float], b: list[float]) -> float:
    dot = sum(x * y for x, y in zip(a, b))
    na = math.sqrt(sum(x * x for x in a))
    nb = math.sqrt(sum(y * y for y in b))
    return dot / (na * nb) if na and nb else 0.0


def _owner(metadata: dict[str, Any]) -> int | None:
    value = metadata.get("document_id", metadata.get("ticket_id"))
    return int(value) if value is not None else None


class InMemoryVectorStore:
    """Pour les tests et le développement sans base."""

    def __init__(self) -> None:
        self._data: dict[str, dict[str, tuple[list[float], str, dict[str, Any]]]] = {}

    def upsert(self, collection, ids, embeddings, texts, metadatas):
        bucket = self._data.setdefault(collection, {})
        for i, e, t, m in zip(ids, embeddings, texts, metadatas):
            bucket[i] = (e, t, m)

    def query(self, collection, embedding, top_k):
        hits = [VectorHit(i, cosine(embedding, e), t, m) for i, (e, t, m) in self._data.get(collection, {}).items()]
        return sorted(hits, key=lambda h: h.score, reverse=True)[:top_k]

    def delete_owner(self, collection, owner_id):
        bucket = self._data.get(collection, {})
        for key in [k for k, (_, _, m) in bucket.items() if _owner(m) == owner_id]:
            del bucket[key]

    def count(self, collection):
        return len(self._data.get(collection, {}))

    def ping(self):
        return True


class SqlVectorStore:
    """Vecteurs stockés dans la base du service (smartops_ai_db) ; recherche exacte par similarité cosinus.

    Adapté à l'échelle du projet (quelques milliers de passages) : aucun conteneur supplémentaire, données
    sauvegardées avec le reste. Pour de gros volumes, basculer sur Chroma (VECTOR_STORE=chroma).
    """

    def __init__(self, session_factory: sessionmaker[Session]):
        self._factory = session_factory

    def upsert(self, collection, ids, embeddings, texts, metadatas):
        try:
            with session_scope(self._factory) as session:
                for i, e, t, m in zip(ids, embeddings, texts, metadatas):
                    entry = session.get(VectorEntry, i)
                    if entry is None:
                        session.add(VectorEntry(id=i, collection=collection, owner_id=_owner(m), text=t, meta=m, embedding=e))
                    else:
                        entry.text, entry.meta, entry.embedding, entry.owner_id = t, m, e, _owner(m)
        except Exception as exc:
            raise VectorStoreUnavailable(str(exc)) from exc

    def query(self, collection, embedding, top_k):
        try:
            with session_scope(self._factory) as session:
                rows = session.execute(
                    select(VectorEntry.id, VectorEntry.text, VectorEntry.meta, VectorEntry.embedding)
                    .where(VectorEntry.collection == collection)).all()
        except Exception as exc:
            raise VectorStoreUnavailable(str(exc)) from exc
        hits = [VectorHit(r.id, cosine(embedding, r.embedding), r.text, r.meta) for r in rows]
        return sorted(hits, key=lambda h: h.score, reverse=True)[:top_k]

    def delete_owner(self, collection, owner_id):
        try:
            with session_scope(self._factory) as session:
                session.execute(delete(VectorEntry).where(VectorEntry.collection == collection, VectorEntry.owner_id == owner_id))
        except Exception as exc:
            raise VectorStoreUnavailable(str(exc)) from exc

    def count(self, collection):
        try:
            with session_scope(self._factory) as session:
                return session.scalar(select(func.count()).select_from(VectorEntry).where(VectorEntry.collection == collection)) or 0
        except Exception as exc:
            raise VectorStoreUnavailable(str(exc)) from exc

    def ping(self):
        try:
            self.count("__ping__")
            return True
        except VectorStoreUnavailable:
            return False


class ChromaVectorStore:
    """ChromaDB (serveur HTTP). Le client est créé à la demande : le service démarre même si Chroma est absent."""

    def __init__(self, host: str, port: int, client: Any = None):
        self._host, self._port = host, port
        self._client = client

    def _connect(self):
        if self._client is None:
            try:
                import chromadb

                self._client = chromadb.HttpClient(host=self._host, port=self._port)
            except Exception as exc:
                raise VectorStoreUnavailable(str(exc)) from exc
        return self._client

    def _collection(self, name: str):
        try:
            return self._connect().get_or_create_collection(name=name, metadata={"hnsw:space": "cosine"})
        except VectorStoreUnavailable:
            raise
        except Exception as exc:
            raise VectorStoreUnavailable(str(exc)) from exc

    def upsert(self, collection, ids, embeddings, texts, metadatas):
        try:
            self._collection(collection).upsert(ids=ids, embeddings=embeddings, documents=texts, metadatas=metadatas)
        except VectorStoreUnavailable:
            raise
        except Exception as exc:
            raise VectorStoreUnavailable(str(exc)) from exc

    def query(self, collection, embedding, top_k):
        try:
            coll = self._collection(collection)
            if coll.count() == 0:
                return []
            result = coll.query(query_embeddings=[embedding], n_results=min(top_k, coll.count()),
                                include=["documents", "metadatas", "distances"])
            return [VectorHit(i, 1.0 - float(d), doc, meta or {}) for i, d, doc, meta in zip(
                result["ids"][0], result["distances"][0], result["documents"][0], result["metadatas"][0])]
        except VectorStoreUnavailable:
            raise
        except Exception as exc:
            raise VectorStoreUnavailable(str(exc)) from exc

    def delete_owner(self, collection, owner_id):
        key = "document_id" if collection == "tech_docs" else "ticket_id"
        try:
            self._collection(collection).delete(where={key: owner_id})
        except VectorStoreUnavailable:
            raise
        except Exception as exc:
            raise VectorStoreUnavailable(str(exc)) from exc

    def count(self, collection):
        try:
            return int(self._collection(collection).count())
        except VectorStoreUnavailable:
            raise
        except Exception as exc:
            raise VectorStoreUnavailable(str(exc)) from exc

    def ping(self):
        try:
            self._connect().heartbeat()
            return True
        except Exception:
            return False


def build_vector_store(kind: str, session_factory: sessionmaker[Session], chroma_host: str, chroma_port: int) -> VectorStore:
    if kind == "chroma":
        return ChromaVectorStore(chroma_host, chroma_port)
    if kind == "memory":
        return InMemoryVectorStore()
    return SqlVectorStore(session_factory)
