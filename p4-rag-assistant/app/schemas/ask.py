"""Request and response bodies for POST /api/v1/ask."""

from uuid import UUID

from pydantic import BaseModel, ConfigDict, Field


class AskRequest(BaseModel):
    # Rejects extra fields, so a caller can't send its own tenant, role or user id
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)

    question: str = Field(min_length=3, max_length=4000)
    session_id: UUID | None = None
    course_id: int | None = Field(default=None, ge=1)


class SourceCitation(BaseModel):
    document: str
    page: int | None = None
    section: str | None = None
    chunk_id: str


class AskResponse(BaseModel):
    answer: str
    sources: list[SourceCitation]
    grounded: bool
    session_id: UUID | None = None
    request_id: str
