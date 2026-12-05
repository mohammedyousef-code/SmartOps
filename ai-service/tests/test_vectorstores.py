import httpx
import pytest

from app.db import Base, make_engine, make_session_factory
from app.embeddings import EmbeddingUnavailable, HashingEmbedder, OpenAICompatibleEmbedder
from app.vectorstore import ChromaVectorStore, InMemoryVectorStore, SqlVectorStore, VectorStoreUnavailable, cosine

embedder = HashingEmbedder(384)


def test_hashing_embedder_is_deterministic_and_normalized():
    a1, a2 = embedder.embed(["le wifi ne marche plus"] * 2)
    assert a1 == a2
    assert abs(sum(x * x for x in a1) - 1.0) < 1e-9


def test_related_texts_are_closer_than_unrelated_ones():
    query, related, unrelated = embedder.embed(["wifi inaccessible depuis ce matin", "le wifi ne marche plus au bureau",
                                                "facture fournisseur comptabilité trimestre"])
    assert cosine(query, related) > 0.15 > cosine(query, unrelated)


def test_accents_and_case_do_not_matter():
    a, b = embedder.embed(["Réseau ÉLECTRIQUE défaillant", "reseau electrique defaillant"])
    assert cosine(a, b) > 0.99


def test_empty_text_gives_a_zero_vector_not_an_error():
    assert set(embedder.embed([""])[0]) == {0.0}


def make_stores():
    engine = make_engine("sqlite://")
    Base.metadata.create_all(engine)
    return [InMemoryVectorStore(), SqlVectorStore(make_session_factory(engine))]


@pytest.mark.parametrize("store", make_stores(), ids=["memory", "sql"])
def test_query_ranks_by_similarity_and_supports_delete(store):
    texts = ["redémarrer le point d'accès wifi", "procédure de sauvegarde du serveur de fichiers", "remplacer la cartouche d'encre"]
    store.upsert("tech_docs", ["d1-0", "d2-0", "d3-0"], embedder.embed(texts), texts,
                 [{"document_id": 1, "filename": "wifi.pdf", "page": 2}, {"document_id": 2, "filename": "backup.pdf", "page": 1},
                  {"document_id": 3, "filename": "imprimante.pdf", "page": 4}])
    hits = store.query("tech_docs", embedder.embed(["le wifi ne marche pas, redémarrer le point d'accès"])[0], 2)
    assert hits[0].id == "d1-0" and hits[0].metadata["filename"] == "wifi.pdf" and len(hits) == 2
    assert store.count("tech_docs") == 3
    store.delete_owner("tech_docs", 1)
    assert store.count("tech_docs") == 2
    assert all(h.id != "d1-0" for h in store.query("tech_docs", embedder.embed(["wifi"])[0], 5))


@pytest.mark.parametrize("store", make_stores(), ids=["memory", "sql"])
def test_upsert_replaces_an_existing_entry_and_collections_are_isolated(store):
    store.upsert("tickets", ["ticket-1"], [embedder.embed(["ancien texte"])[0]], ["ancien texte"], [{"ticket_id": 1}])
    store.upsert("tickets", ["ticket-1"], [embedder.embed(["nouveau texte"])[0]], ["nouveau texte"], [{"ticket_id": 1}])
    assert store.count("tickets") == 1
    assert store.query("tickets", embedder.embed(["nouveau texte"])[0], 1)[0].text == "nouveau texte"
    assert store.count("tech_docs") == 0 and store.query("tech_docs", embedder.embed(["x"])[0], 3) == []


def test_sql_store_reports_unavailability_instead_of_crashing():
    engine = make_engine("sqlite://")  # tables jamais créées -> base « cassée »
    store = SqlVectorStore(make_session_factory(engine))
    assert store.ping() is False
    with pytest.raises(VectorStoreUnavailable):
        store.query("tech_docs", [0.1] * 384, 3)


class FakeChromaCollection:
    def __init__(self):
        self.rows = {}
        self.deleted_where = None

    def upsert(self, ids, embeddings, documents, metadatas):
        for i, e, d, m in zip(ids, embeddings, documents, metadatas):
            self.rows[i] = (e, d, m)

    def count(self):
        return len(self.rows)

    def query(self, query_embeddings, n_results, include):
        ranked = sorted(self.rows.items(), key=lambda kv: 1.0 - cosine(query_embeddings[0], kv[1][0]))[:n_results]
        return {"ids": [[i for i, _ in ranked]], "distances": [[1.0 - cosine(query_embeddings[0], v[0]) for _, v in ranked]],
                "documents": [[v[1] for _, v in ranked]], "metadatas": [[v[2] for _, v in ranked]]}

    def delete(self, where):
        self.deleted_where = where


class FakeChromaClient:
    def __init__(self):
        self.collection = FakeChromaCollection()
        self.requested = None

    def get_or_create_collection(self, name, metadata):
        self.requested = (name, metadata)
        return self.collection

    def heartbeat(self):
        return 1


def test_chroma_wrapper_translates_distances_to_scores_and_uses_cosine_space():
    client = FakeChromaClient()
    store = ChromaVectorStore("chroma", 8000, client=client)
    texts = ["point d'accès wifi", "sauvegarde serveur"]
    store.upsert("tech_docs", ["a", "b"], embedder.embed(texts), texts, [{"document_id": 1}, {"document_id": 2}])
    hits = store.query("tech_docs", embedder.embed(["wifi point d'accès"])[0], 5)
    assert hits[0].id == "a" and hits[0].score > hits[1].score
    assert client.requested == ("tech_docs", {"hnsw:space": "cosine"})
    store.delete_owner("tech_docs", 7)
    assert client.collection.deleted_where == {"document_id": 7}
    assert store.ping() is True and store.count("tech_docs") == 2


def test_chroma_wrapper_reports_unavailability():
    class Down:
        def get_or_create_collection(self, **_kw):
            raise ConnectionError("chroma injoignable")

        def heartbeat(self):
            raise ConnectionError("chroma injoignable")

    store = ChromaVectorStore("chroma", 8000, client=Down())
    assert store.ping() is False
    with pytest.raises(VectorStoreUnavailable):
        store.query("tech_docs", [0.1] * 384, 3)
    with pytest.raises(VectorStoreUnavailable):
        store.upsert("tech_docs", ["a"], [[0.1] * 384], ["t"], [{"document_id": 1}])


def test_openai_compatible_embedder_batches_and_reorders():
    calls = []

    def handler(request: httpx.Request) -> httpx.Response:
        import json
        body = json.loads(request.read())
        calls.append(len(body["input"]))
        data = [{"index": i, "embedding": [float(i)]} for i in reversed(range(len(body["input"])))]
        return httpx.Response(200, json={"data": data})

    emb = OpenAICompatibleEmbedder("https://x/v1", "k", "m", 1, client=httpx.Client(transport=httpx.MockTransport(handler)))
    vectors = emb.embed([f"t{i}" for i in range(70)])
    assert calls == [64, 6] and [v[0] for v in vectors[:3]] == [0.0, 1.0, 2.0]


def test_embedder_errors_become_embedding_unavailable():
    emb = OpenAICompatibleEmbedder("https://x/v1", "k", "m", 1, client=httpx.Client(transport=httpx.MockTransport(lambda r: httpx.Response(500))))
    with pytest.raises(EmbeddingUnavailable):
        emb.embed(["a"])
