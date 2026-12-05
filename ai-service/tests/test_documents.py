from pathlib import Path

import pytest
from fpdf import FPDF

from app.db import session_scope
from app.documents import InvalidDocument, extract_pages, sanitize_filename, validate_pdf
from app.models import Document

MAX = 20 * 1024 * 1024


def make_pdf(pages: list[str]) -> bytes:
    pdf = FPDF()
    for text in pages:
        pdf.add_page()
        pdf.set_font("Helvetica", size=12)
        pdf.multi_cell(0, 8, text)
    return bytes(pdf.output())


def test_validation_accepts_a_real_pdf_and_sanitizes_the_name():
    assert validate_pdf("Guide Réseau (v2).PDF", make_pdf(["bonjour"]), MAX) == "Guide_R_seau__v2_.PDF"


@pytest.mark.parametrize("name,content,message", [
    ("notes.txt", b"%PDF-1.4", "Seuls les fichiers PDF"),
    (None, b"%PDF-1.4", "Seuls les fichiers PDF"),
    ("vide.pdf", b"", "vide"),
    ("faux.pdf", b"MZ\x90\x00 executable", "ne correspond pas"),
    ("gros.pdf", b"%PDF" + b"0" * 100, "taille maximale"),
])
def test_validation_rejects_bad_files(name, content, message):
    limit = 50 if name == "gros.pdf" else MAX
    with pytest.raises(InvalidDocument, match=message):
        validate_pdf(name, content, limit)


def test_path_traversal_in_file_names_is_neutralized():
    assert sanitize_filename("../../etc/passwd.pdf") == "passwd.pdf"
    assert sanitize_filename("..\\..\\evil.pdf") == "evil.pdf"


def test_text_extraction_keeps_page_numbers(tmp_path: Path):
    path = tmp_path / "doc.pdf"
    path.write_bytes(make_pdf(["Premiere page : redemarrer le routeur", "", "Troisieme page : sauvegarde nocturne"]))
    pages = extract_pages(path, 500)
    assert [p for p, _ in pages] == [1, 3]
    assert "redemarrer le routeur" in pages[0][1]


def test_pdf_without_text_is_rejected(tmp_path: Path):
    path = tmp_path / "blank.pdf"
    pdf = FPDF()
    pdf.add_page()
    path.write_bytes(bytes(pdf.output()))
    with pytest.raises(InvalidDocument, match="Aucun texte extractible"):
        extract_pages(path, 500)


def test_register_then_process_indexes_the_document(build):
    container = build()
    docs = container.documents
    document = docs.register("guide.pdf", make_pdf(["Pour redemarrer le point d'acces wifi debrancher puis rebrancher"]), uploaded_by=1)
    assert document.status == "PROCESSING" and Path(document.storage_path).exists()
    docs.process(document.id)
    listed = docs.list()
    assert listed[0].status == "INDEXED" and listed[0].chunk_count == 1
    assert container.store.count("tech_docs") == 1


def test_failed_indexation_is_visible_in_the_status(build):
    container = build()
    document = container.documents.register("vide.pdf", b"%PDF-1.4\n%%EOF", uploaded_by=1)
    container.documents.process(document.id)
    with session_scope(container.session_factory) as session:
        stored = session.get(Document, document.id)
        assert stored.status == "FAILED" and stored.error


def test_delete_removes_file_row_and_passages(build):
    container = build()
    document = container.documents.register("guide.pdf", make_pdf(["texte technique sur le routeur"]), uploaded_by=1)
    container.documents.process(document.id)
    path = Path(document.storage_path)
    assert container.documents.delete(document.id) is True
    assert not path.exists() and container.store.count("tech_docs") == 0 and container.documents.list() == []
    assert container.documents.delete(document.id) is False
