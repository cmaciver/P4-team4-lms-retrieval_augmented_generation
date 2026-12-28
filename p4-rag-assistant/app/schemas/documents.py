"""Request and response bodies for /api/v1/documents and /api/v1/reindex."""

from enum import StrEnum
from typing import Self
from uuid import UUID

from pydantic import BaseModel, ConfigDict, Field, model_validator


# These two match the checks in docs/DATABASE.md
class Visibility(StrEnum):
    # any logged-in user
    ALL = "ALL"
    COURSE = "COURSE"
    TRAINER = "TRAINER"


class DocumentStatus(StrEnum):
    RECEIVED = "RECEIVED"
    VALIDATING = "VALIDATING"
    REJECTED = "REJECTED"
    QUEUED = "QUEUED"
    PROCESSING = "PROCESSING"
    INDEXED = "INDEXED"
    FAILED = "FAILED"
    REINDEX_QUEUED = "REINDEX_QUEUED"
    DELETED = "DELETED"


class DocumentUploadMetadata(BaseModel):
    """The form fields sent next to the file."""

    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)

    # for example course_material or policy
    source_type: str = Field(min_length=1, max_length=50)
    visibility: Visibility
    course_id: int | None = Field(default=None, ge=1)
    source_version: int = Field(default=1, ge=1)

    @model_validator(mode="after")
    def check_course(self) -> Self:
        if self.visibility is Visibility.COURSE and self.course_id is None:
            raise ValueError("course_id is required when visibility is COURSE")
        return self


class DocumentAcceptedResponse(BaseModel):
    document_id: UUID
    status: DocumentStatus
    status_url: str


class DocumentStatusResponse(BaseModel):
    document_id: UUID
    status: DocumentStatus
    version: int
    chunk_count: int
    error_code: str | None = None


class ReindexRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")

    document_ids: list[UUID] = Field(min_length=1, max_length=100)


class ReindexResponse(BaseModel):
    documents: list[DocumentAcceptedResponse]
