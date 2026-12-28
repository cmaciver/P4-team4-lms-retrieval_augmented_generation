import pytest
from pydantic import ValidationError

from app.schemas.ask import AskRequest
from app.schemas.documents import DocumentUploadMetadata, ReindexRequest, Visibility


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
            "visibility": "COURSE",
            "source_version": "1",
        }
    )

    assert metadata.course_id == 12
    assert metadata.visibility is Visibility.COURSE
    assert metadata.source_version == 1


@pytest.mark.parametrize("visibility", ["ALL", "TRAINER"])
def test_upload_needs_a_course_only_for_course_visibility(visibility: str) -> None:
    metadata = DocumentUploadMetadata.model_validate(
        {"source_type": "policy", "visibility": visibility}
    )

    assert metadata.course_id is None


@pytest.mark.parametrize(
    "fields",
    [
        {"source_type": "course_material", "visibility": "COURSE"},
        {"source_type": "policy", "visibility": "learner-private"},
        {"source_type": "", "visibility": "ALL"},
        {"source_type": "x" * 51, "visibility": "ALL"},
    ],
)
def test_upload_rejects_bad_scope(fields: dict[str, str]) -> None:
    with pytest.raises(ValidationError):
        DocumentUploadMetadata.model_validate(fields)


def test_ask_rejects_a_session_id_that_is_not_a_uuid() -> None:
    with pytest.raises(ValidationError):
        AskRequest.model_validate({"question": "What is Java?", "session_id": "session-123"})


@pytest.mark.parametrize("document_ids", [[], [""], ["doc-123"]])
def test_reindex_needs_document_ids(document_ids: list[str]) -> None:
    with pytest.raises(ValidationError):
        ReindexRequest.model_validate({"document_ids": document_ids})
