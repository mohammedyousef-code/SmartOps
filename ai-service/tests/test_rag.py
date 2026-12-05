import pytest

from app.embeddings import HashingEmbedder
from app.llm.base import TransientLLMError
from app.llm.providers import FakeProvider
from app.rag import INSUFFICIENT_MESSAGE, RagService, chunk_pages
from app.vectorstore import InMemoryVectorStore
from tests.conftest import make_llm

PAGES = [(1, "Pour redémarrer un point d'accès Wi-Fi, débrancher l'alimentation pendant dix secondes puis la rebrancher. "
              "Attendre que le voyant réseau devienne vert avant de tester la connexion."),
         (2, "La sauvegarde du serveur de fichiers s'exécute chaque nuit à 2 heures. Vérifier le journal de sauvegarde le matin.")]


def service(llm=None):
    store = InMemoryVectorStore()
    rag = RagService(llm or make_llm(), HashingEmbedder(384), store, top_k=5, min_score=0.12)
    rag.ingest(1, "guide-reseau.pdf", PAGES)
    return rag, store


def test_chunking_keeps_page_numbers_and_overlaps():
    words = " ".join(f"mot{i}" for i in range(500))
    chunks = chunk_pages([(3, words), (4, "court texte")], words_per_chunk=200, overlap=50)
    assert [c.page for c in chunks] == [3, 3, 3, 4]
    assert chunks[0].text.split()[-50:] == chunks[1].text.split()[:50]
    assert [c.index for c in chunks] == [0, 1, 2, 3]


def test_chunking_ignores_blank_pages_and_validates_overlap():
    assert chunk_pages([(1, "   "), (2, "")]) == []
    with pytest.raises(ValueError):
        chunk_pages([(1, "texte")], words_per_chunk=10, overlap=10)


def test_ingest_stores_chunks_with_document_metadata():
    rag, store = service()
    assert store.count("tech_docs") == 2
    hit = store.query("tech_docs", HashingEmbedder(384).embed(["sauvegarde serveur"])[0], 1)[0]
    assert hit.metadata == {"document_id": 1, "filename": "guide-reseau.pdf", "page": 2, "chunk_index": 1}


def test_says_so_when_the_documentation_is_insufficient_without_calling_the_llm():
    provider = FakeProvider("ne devrait pas être appelé")
    rag, _ = service(make_llm(provider))
    answer = rag.answer("Quelle est la recette de la tarte aux pommes ?")
    assert answer.sufficient is False and answer.answer == INSUFFICIENT_MESSAGE and answer.sources == []
    assert provider.calls == []


def test_llm_answer_uses_context_and_keeps_only_cited_sources():
    provider = FakeProvider("Débranchez l'alimentation 10 secondes puis rebranchez [1].")
    rag, _ = service(make_llm(provider))
    answer = rag.answer("Comment redémarrer le point d'accès Wi-Fi ?")
    assert answer.sufficient and "[1]" in answer.answer and not answer.degraded
    assert [(s.filename, s.page) for s in answer.sources] == [("guide-reseau.pdf", 1)]
    system, user = provider.calls[0]
    assert "UNIQUEMENT" in system and "<extraits>" in user and "point d'accès" in user


def test_llm_can_declare_the_context_insufficient():
    rag, _ = service(make_llm(FakeProvider("INSUFFISANT")))
    answer = rag.answer("Comment redémarrer le point d'accès Wi-Fi ?")
    assert answer.sufficient is False and answer.sources == []


def test_without_llm_returns_extracts_instead_of_inventing_an_answer():
    rag, _ = service(make_llm())
    answer = rag.answer("Comment redémarrer le point d'accès Wi-Fi ?")
    assert answer.sufficient and answer.degraded
    assert "extraits" in answer.answer and "guide-reseau.pdf" in answer.answer
    assert answer.sources[0].excerpt.startswith("Pour redémarrer")


def test_llm_failure_degrades_to_extracts():
    class Down:
        name, model = "down", "x"

        def complete(self, *a, **k):
            raise TransientLLMError("HTTP 503")

    rag, _ = service(make_llm(Down(), max_retries=0))
    answer = rag.answer("Comment redémarrer le point d'accès Wi-Fi ?")
    assert answer.degraded and answer.sufficient


def test_deleting_a_document_removes_its_passages():
    rag, store = service()
    rag.delete_document(1)
    assert store.count("tech_docs") == 0
    assert rag.answer("redémarrer le point d'accès Wi-Fi").sufficient is False
