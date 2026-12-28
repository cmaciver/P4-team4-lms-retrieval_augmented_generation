"""Request and response bodies for /api/v1/documents and /api/v1/reindex."""

from typing import Annotated, Self

from pydantic import BaseModel, ConfigDict, Field, model_validator

from app.contracts import DocumentStatus, SourceType, Visibility

DocumentId = Annotated[str, Field(min_length=1)]


class DocumentUploadMetadata(BaseModel):
    """The form fields sent next to the file."""

    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)

    source_type: SourceType
    visibility: Visibility
    course_id: int | None = Field(default=None, ge=1)
    source_version: int = Field(default=1, ge=1)

    @model_validator(mode="after")
    def check_scope(self) -> Self:
        if self.visibility is Visibility.LEARNER_PRIVATE:
            raise ValueError("learner-private documents can't be uploaded in this release")
        # without a course the document would be visible across the whole tenant
        if self.source_type is SourceType.COURSE_MATERIAL and self.course_id is None:
            raise ValueError("course_id is required for course_material")
        return self


class DocumentAcceptedResponse(BaseModel):
    document_id: str
    status: DocumentStatus
    status_url: str


class DocumentStatusResponse(BaseModel):
    document_id: str
    status: DocumentStatus
    version: int
    chunk_count: int
    error_code: str | None = None


class ReindexRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")

    document_ids: list[DocumentId] = Field(min_length=1, max_length=100)


class ReindexResponse(BaseModel):
    documents: list[DocumentAcceptedResponse]
