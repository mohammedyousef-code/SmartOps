from functools import lru_cache

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Configuration par variables d'environnement (jamais de clé dans le code ni dans le frontend)."""

    model_config = SettingsConfigDict(extra="ignore")

    # --- base de données ---
    database_url: str = "sqlite:///./ai.db"  # prod : mysql+pymysql://smartops_ai:***@mysql:3306/smartops_ai_db
    auto_create_tables: bool = False  # développement sans Alembic

    # --- sécurité (clé PUBLIQUE du user-service uniquement) ---
    jwt_public_key_path: str = "../backend/user-service/keys/public.pem"
    jwt_issuer: str = "smartops-user-service"

    # --- documents ---
    storage_dir: str = "./storage"
    max_document_bytes: int = 20 * 1024 * 1024
    max_pdf_pages: int = 500

    # --- fournisseur LLM : none | openai_compatible | anthropic | fake ---
    llm_provider: str = "none"
    llm_api_key: str = ""
    llm_base_url: str = "https://api.openai.com/v1"
    llm_model: str = "gpt-4o-mini"
    llm_timeout_seconds: float = 15.0
    llm_max_retries: int = 1
    llm_breaker_threshold: int = 5
    llm_breaker_reset_seconds: float = 30.0

    # --- embeddings : hash (local, sans clé) | openai_compatible ---
    embedding_provider: str = "hash"
    embedding_api_key: str = ""
    embedding_base_url: str = "https://api.openai.com/v1"
    embedding_model: str = "text-embedding-3-small"
    embedding_dimensions: int = 384

    # --- base vectorielle : memory | sql | chroma ---
    vector_store: str = "sql"
    chroma_host: str = "localhost"
    chroma_port: int = 8000

    # --- recherche ---
    rag_top_k: int = 5
    rag_min_score: float = 0.12
    similar_min_score: float = 0.25

    # --- RabbitMQ (hôte vide = messagerie désactivée) ---
    rabbitmq_host: str = ""
    rabbitmq_port: int = 5672
    rabbitmq_user: str = "smartops"
    rabbitmq_password: str = ""

    @property
    def messaging_enabled(self) -> bool:
        return bool(self.rabbitmq_host)

    @property
    def rabbitmq_url(self) -> str:
        return f"amqp://{self.rabbitmq_user}:{self.rabbitmq_password}@{self.rabbitmq_host}:{self.rabbitmq_port}/"


@lru_cache
def get_settings() -> Settings:
    return Settings()
