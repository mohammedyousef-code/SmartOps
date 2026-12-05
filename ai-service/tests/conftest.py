import time
from datetime import datetime, timedelta, timezone

import jwt
import pytest
from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from fastapi.testclient import TestClient

from app.config import Settings
from app.container import build_container
from app.db import Base, make_engine
from app.embeddings import HashingEmbedder
from app.llm.providers import NoProvider
from app.llm.resilient import CircuitBreaker, ResilientLLM
from app.main import create_app
from app.vectorstore import InMemoryVectorStore


@pytest.fixture(scope="session")
def key_pair(tmp_path_factory):
    private = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    public_pem = private.public_key().public_bytes(serialization.Encoding.PEM, serialization.PublicFormat.SubjectPublicKeyInfo)
    private_pem = private.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, serialization.NoEncryption())
    path = tmp_path_factory.mktemp("keys") / "public.pem"
    path.write_bytes(public_pem)
    return {"private": private_pem, "public_path": str(path)}


@pytest.fixture
def make_token(key_pair):
    def _make(user_id=1, role="ADMIN", email="user@smartops.local", issuer="smartops-user-service", expires_in=900, private=None):
        now = datetime.now(timezone.utc)
        claims = {"sub": str(user_id), "email": email, "role": role, "iss": issuer, "iat": now,
                  "exp": now + timedelta(seconds=expires_in)}
        return jwt.encode(claims, private or key_pair["private"], algorithm="RS256")

    return _make


@pytest.fixture
def auth(make_token):
    def _headers(role="ADMIN", user_id=1, **kwargs):
        return {"Authorization": f"Bearer {make_token(user_id=user_id, role=role, **kwargs)}"}

    return _headers


@pytest.fixture
def settings(tmp_path, key_pair):
    return Settings(database_url="sqlite://", auto_create_tables=False, storage_dir=str(tmp_path / "storage"),
                    jwt_public_key_path=key_pair["public_path"], llm_provider="none", vector_store="memory",
                    rag_min_score=0.12, similar_min_score=0.25)


def make_llm(provider=None, max_retries=2, threshold=5, clock=time.monotonic, recorder=None):
    return ResilientLLM(provider or NoProvider(), max_retries, CircuitBreaker(threshold, 30.0, clock), recorder,
                        sleep=lambda _s: None)


@pytest.fixture
def build(settings):
    """Fabrique un conteneur complet (SQLite en mémoire, base vectorielle en mémoire)."""

    def _build(llm=None, store=None):
        engine = make_engine("sqlite://")
        Base.metadata.create_all(engine)
        return build_container(settings, llm=llm or make_llm(), embedder=HashingEmbedder(384),
                               store=store or InMemoryVectorStore(), engine=engine)

    return _build


@pytest.fixture
def client(settings, build):
    container = build()
    with TestClient(create_app(settings, container)) as test_client:
        test_client.container = container
        yield test_client
