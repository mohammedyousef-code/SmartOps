from datetime import datetime

from pydantic import BaseModel, ConfigDict, Field
from pydantic.alias_generators import to_camel


class CamelModel(BaseModel):
    model_config = ConfigDict(alias_generator=to_camel, populate_by_name=True, from_attributes=True)


class ClassifyRequest(BaseModel):
    text: str = Field(min_length=3, max_length=4000)


class ClassifyResponse(BaseModel):
    """Format du cahier des charges (snake_case) + source de la décision."""

    category: str
    priority: str
    incident_type: str
    department: str
    required_skills: list[str]
    source: str


class SimilarTicket(CamelModel):
    id: int | None = None
    reference: str | None = None
    title: str | None = None
    score: float | None = None


class RecommendedDoc(CamelModel):
    document_id: int | None = None
    filename: str | None = None
    page: int | None = None


class AnalysisResponse(CamelModel):
    ticket_id: int
    reference: str | None = None
    category: str
    priority: str
    incident_type: str
    department: str
    required_skills: list[str]
    summary: str | None = None
    possible_causes: list[str]
    similar_tickets: list[SimilarTicket]
    recommended_docs: list[RecommendedDoc]
    source: str
    created_at: datetime | None = None


class RagRequest(BaseModel):
    question: str = Field(min_length=3, max_length=1000)


class RagSourceResponse(CamelModel):
    document_id: int
    filename: str
    page: int | None = None
    excerpt: str


class RagResponse(CamelModel):
    answer: str
    sufficient: bool
    sources: list[RagSourceResponse]
    degraded: bool = False


class DocumentResponse(CamelModel):
    id: int
    filename: str
    size_bytes: int
    status: str
    chunk_count: int
    error: str | None = None
    created_at: datetime


class UsageDay(CamelModel):
    day: str
    requests: int
    prompt_tokens: int
    completion_tokens: int


class UsageResponse(CamelModel):
    provider: str
    model: str
    configured: bool
    circuit: str
    total_requests: int
    failed_requests: int
    prompt_tokens: int
    completion_tokens: int
    average_latency_ms: float | None
    by_day: list[UsageDay]
