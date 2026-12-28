import pytest
from pydantic import ValidationError

from app.contracts import Visibility
from app.schemas.ask import AskRequest
from app.schemas.documents import DocumentUploadMetadata, ReindexRequest


@pytest.mark.parametrize("question", ["", "   hi   ", "x" * 4001])
def test_ask_rejects_bad_question_length(question: str) -> None:
    with pytest.raises(ValidationError):
        AskRequest(question=question)


@pytest.mark.parametrize("course_id", ["JAVA-FS-01", 0, 1.5])
def test_ask_rejects_course_ids_that_are_not_p3_numbers(course_id: object) -> None:
    with pytest.raises(ValidationError):
        AskRequest.model_validate({"question": "What is Java?", "course_id": course_id})


@pytest.mark.parametrize("name", ["tenant_id", "user_id", "role", "visibility"])
def test_ask_rejects_scope_from_the_client(name: str) -> None:
    with pytest.raises(ValidationError, match="Extra inputs"):
        AskRequest.model_validate({"question": "What is Java?", name: "x"})


def test_upload_reads_form_values() -> None:
    metadata = DocumentUploadMetadata.model_validate(
        {
            "source_type": "course_material",
            "course_id": "12",
            "visibility": "course",
            "source_version": "1",
        }
    )

    assert metadata.course_id == 12
    assert metadata.visibility is Visibility.COURSE
    assert metadata.source_version == 1


@pytest.mark.parametrize(
    "fields",
    [
        {"source_type": "course_material", "visibility": "course"},
        {"source_type": "learner_guidance", "visibility": "learner-private"},
        {"source_type": "unknown", "visibility": "course"},
    ],
)
def test_upload_rejects_bad_scope(fields: dict[str, str]) -> None:
    with pytest.raises(ValidationError):
        DocumentUploadMetadata.model_validate(fields)


@pytest.mark.parametrize("document_ids", [[], [""]])
def test_reindex_needs_document_ids(document_ids: list[str]) -> None:
    with pytest.raises(ValidationError):
        ReindexRequest(document_ids=document_ids)
