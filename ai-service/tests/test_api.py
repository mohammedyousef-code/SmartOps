from fastapi.testclient import TestClient

from tests.test_documents import make_pdf


def test_every_endpoint_requires_authentication(client):
    for method, url in [("post", "/ai/classify"), ("get", "/ai/tickets/1/analysis"), ("post", "/ai/rag/query"),
                        ("get", "/documents"), ("get", "/ai/usage")]:
        response = getattr(client, method)(url)
        assert response.status_code == 401, url
        assert response.json()["title"] == "Authentification requise"


def test_invalid_expired_or_foreign_tokens_are_rejected(client, make_token):
    from cryptography.hazmat.primitives import serialization
    from cryptography.hazmat.primitives.asymmetric import rsa
    attacker = rsa.generate_private_key(public_exponent=65537, key_size=2048).private_bytes(
        serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, serialization.NoEncryption())
    for token in (make_token(expires_in=-10), make_token(issuer="autre-emetteur"), make_token(private=attacker), "n'importe quoi"):
        response = client.get("/documents", headers={"Authorization": f"Bearer {token}"})
        assert response.status_code == 401


def test_classify_is_open_to_any_authenticated_role_and_works_without_llm(client, auth):
    response = client.post("/ai/classify", json={"text": "My computer cannot connect to the company Wi-Fi since this morning."},
                           headers=auth("EMPLOYEE"))
    assert response.status_code == 200
    assert response.json() == {"category": "NETWORK", "priority": "MEDIUM", "incident_type": "CONNECTIVITY", "department": "IT",
                               "required_skills": ["NETWORK_ADMINISTRATION"], "source": "FALLBACK"}


def test_classify_validates_its_input(client, auth):
    response = client.post("/ai/classify", json={"text": "x"}, headers=auth("EMPLOYEE"))
    assert response.status_code == 422
    body = response.json()
    assert body["title"] == "Requête invalide" and "text" in body["errors"]


def test_employees_cannot_use_technical_endpoints(client, auth):
    headers = auth("EMPLOYEE")
    assert client.get("/documents", headers=headers).status_code == 403
    assert client.post("/ai/rag/query", json={"question": "comment faire ?"}, headers=headers).status_code == 403
    assert client.get("/ai/tickets/1/analysis", headers=headers).status_code == 403


def test_only_admins_can_upload_or_delete_documents(client, auth):
    files = {"file": ("guide.pdf", make_pdf(["texte"]), "application/pdf")}
    assert client.post("/documents", files=files, headers=auth("TECHNICIAN")).status_code == 403
    assert client.delete("/documents/1", headers=auth("MANAGER")).status_code == 403


def test_upload_rejects_non_pdf_files(client, auth):
    response = client.post("/documents", files={"file": ("virus.exe", b"MZ\x90\x00", "application/octet-stream")}, headers=auth("ADMIN"))
    assert response.status_code == 400 and "PDF" in response.json()["detail"]
    fake = client.post("/documents", files={"file": ("faux.pdf", b"MZ\x90\x00 pas un pdf", "application/pdf")}, headers=auth("ADMIN"))
    assert fake.status_code == 400 and "ne correspond pas" in fake.json()["detail"]


def test_document_lifecycle_upload_index_ask_delete(client, auth):
    pdf = make_pdf(["Pour redemarrer un point d'acces wifi, debrancher l'alimentation dix secondes puis la rebrancher."])
    created = client.post("/documents", files={"file": ("guide-wifi.pdf", pdf, "application/pdf")}, headers=auth("ADMIN"))
    assert created.status_code == 202
    document_id = created.json()["id"]
    # la tâche de fond s'exécute avant le retour du TestClient : le document est indexé
    listed = client.get("/documents", headers=auth("TECHNICIAN")).json()
    assert listed[0]["filename"] == "guide-wifi.pdf" and listed[0]["status"] == "INDEXED" and listed[0]["chunkCount"] == 1

    answer = client.post("/ai/rag/query", json={"question": "Comment redemarrer le point d'acces wifi ?"}, headers=auth("TECHNICIAN")).json()
    assert answer["sufficient"] is True and answer["degraded"] is True  # pas de LLM : extraits
    assert answer["sources"][0]["filename"] == "guide-wifi.pdf" and answer["sources"][0]["documentId"] == document_id

    off_topic = client.post("/ai/rag/query", json={"question": "recette de la tarte aux pommes"}, headers=auth("TECHNICIAN")).json()
    assert off_topic["sufficient"] is False and off_topic["sources"] == []

    assert client.delete(f"/documents/{document_id}", headers=auth("ADMIN")).status_code == 204
    assert client.get("/documents", headers=auth("ADMIN")).json() == []
    assert client.delete(f"/documents/{document_id}", headers=auth("ADMIN")).status_code == 404


def test_analysis_is_404_until_the_event_has_been_processed_then_available(client, auth):
    assert client.get("/ai/tickets/42/analysis", headers=auth("TECHNICIAN")).status_code == 404
    from tests.test_analysis_events import created_event
    client.container.handler.handle(created_event())
    body = client.get("/ai/tickets/42/analysis", headers=auth("TECHNICIAN")).json()
    assert body["ticketId"] == 42 and body["category"] == "NETWORK" and body["source"] == "FALLBACK"
    assert set(body) >= {"incidentType", "requiredSkills", "possibleCauses", "similarTickets", "recommendedDocs", "createdAt"}


def test_usage_endpoint_reports_token_consumption(client, auth):
    usage = client.get("/ai/usage", headers=auth("ADMIN")).json()
    assert usage["provider"] == "none" and usage["configured"] is False and usage["totalRequests"] == 0
    assert client.get("/ai/usage", headers=auth("TECHNICIAN")).status_code == 403


def test_usage_counts_tokens_when_an_llm_is_configured(settings, auth):
    from app.container import build_container
    from app.db import Base, make_engine, session_scope
    from app.embeddings import HashingEmbedder
    from app.llm.providers import FakeProvider
    from app.llm.resilient import CircuitBreaker, ResilientLLM
    from app.main import create_app
    from app.models import LlmUsage
    from app.vectorstore import InMemoryVectorStore

    engine = make_engine("sqlite://")
    Base.metadata.create_all(engine)
    holder = {}

    def record(r):
        with session_scope(holder["c"].session_factory) as s:
            s.add(LlmUsage(provider=r.provider, model=r.model, purpose=r.purpose, prompt_tokens=r.prompt_tokens,
                           completion_tokens=r.completion_tokens, latency_ms=r.latency_ms, success=r.success, error=r.error))

    llm = ResilientLLM(FakeProvider('{"category":"NETWORK","priority":"LOW","incident_type":"CONNECTIVITY","department":"IT","required_skills":[]}'),
                       1, CircuitBreaker(5, 30.0), record, sleep=lambda _s: None)
    holder["c"] = build_container(settings, llm=llm, embedder=HashingEmbedder(384), store=InMemoryVectorStore(), engine=engine)
    with TestClient(create_app(settings, holder["c"])) as c:
        first = c.post("/ai/classify", json={"text": "Le wifi est lent aujourd'hui"}, headers=auth("EMPLOYEE")).json()
        assert first["source"] == "LLM" and first["priority"] == "LOW"
        usage = c.get("/ai/usage", headers=auth("MANAGER")).json()
        assert usage["provider"] == "fake" and usage["totalRequests"] == 1 and usage["promptTokens"] > 0
        assert usage["byDay"][0]["requests"] == 1 and usage["circuit"] == "CLOSED"


def test_health_and_metrics_endpoints_are_public(client):
    from tests.test_analysis_events import created_event
    assert client.get("/health/live").json() == {"status": "UP"}
    health = client.get("/health").json()
    assert health["status"] == "UP" and health["components"]["llm"] == "NOT_CONFIGURED" and health["components"]["messaging"] == "DISABLED"
    client.container.handler.handle(created_event())
    metrics = client.get("/metrics")
    assert metrics.status_code == 200
    assert 'smartops_events_handled_total{event_type="TicketCreated",outcome="processed"}' in metrics.text
    assert 'smartops_ticket_analyses_total{source="FALLBACK"}' in metrics.text
