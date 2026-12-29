"""Search with hand-made vectors, so the right order and the right documents are known."""

import hashlib
from collections.abc import Sequence
from datetime import UTC, datetime
from uuid import uuid4

import pytest
from sqlalchemy.orm import Session

from app.contracts import AccessScope, Chunk, RetrievedChunk
from app.core.config import PROJECT_ROOT
from app.models import Document, DocumentVersion
from app.repositories.vector_store import SEARCH, activate_version, save_chunks, search
from app.schemas.documents import Visibility

JAVA, DOCKER = 1, 2
QUESTION = [1.0, 0.0]


def scope(
    *,
    takes: Sequence[int] = (),
    teaches: Sequence[int] = (),
    trainer: bool = False,
    admin: bool = False,
    tenant: str = "lms",
) -> AccessScope:
    return AccessScope(
        tenant_id=tenant,
        is_admin=admin,
        is_trainer=trainer,
        course_ids=frozenset([*takes, *teaches]),
        taught_course_ids=frozenset(teaches),
    )


ADMIN = scope(admin=True)


def add_version(
    session: Session,
    document: Document,
    number: int,
    vectors: Sequence[Sequence[float]],
    *,
    live: bool = True,
    model: str = "fake",
    model_version: str = "1",
) -> None:
    version = DocumentVersion(
        id=uuid4(),
        document=document,
        version_no=number,
        checksum="a" * 64,
        object_key="files/x",
        mime_type="text/plain",
    )
    session.add(version)
    session.flush()
    name = document.source_name
    chunks = [
        Chunk(
            id=f"{name}-v{number}-c{ordinal}",
            ordinal=ordinal,
            page=ordinal,
            section=f"Section {ordinal}",
            content=f"{name} text {ordinal}",
            content_hash=hashlib.sha256(name.encode()).hexdigest(),
            token_count=3,
        )
        for ordinal in range(1, len(vectors) + 1)
    ]
    save_chunks(session, version.id, chunks, vectors, model, model_version)
    if live:
        activate_version(session, document.id, version.id)


def add_document(
    session: Session,
    name: str,
    visibility: Visibility = Visibility.ALL,
    course_id: int | None = None,
    *,
    vectors: Sequence[Sequence[float]] = ([1.0, 0.0],),
    live: bool = True,
    tenant: str = "lms",
    model: str = "fake",
    model_version: str = "1",
) -> Document:
    document = Document(
        id=uuid4(),
        tenant_id=tenant,
        source_name=name,
        source_type="course_material",
        visibility=visibility,
        course_id=course_id,
        created_by=uuid4(),
    )
    session.add(document)
    add_version(session, document, 1, vectors, live=live, model=model, model_version=model_version)
    return document


@pytest.fixture
def library(db_session: Session) -> Session:
    """One document for each kind of access."""
    add_document(db_session, "policy")
    add_document(db_session, "java-news", Visibility.ALL, JAVA)
    add_document(db_session, "java-guide", Visibility.COURSE, JAVA)
    add_document(db_session, "docker-guide", Visibility.COURSE, DOCKER)
    add_document(db_session, "trainer-handbook", Visibility.TRAINER)
    add_document(db_session, "java-answers", Visibility.TRAINER, JAVA)
    add_document(db_session, "docker-answers", Visibility.TRAINER, DOCKER)
    return db_session


def find(
    session: Session, who: AccessScope, course_id: int | None = None, top_k: int = 50
) -> list[RetrievedChunk]:
    return search(session, QUESTION, who, top_k, "fake", "1", course_id)


def names(results: list[RetrievedChunk]) -> set[str]:
    return {result.source_name for result in results}


OPEN = {"policy", "java-news"}
JAVA_DOCS = {"java-guide", "java-answers"}
DOCKER_DOCS = {"docker-guide", "docker-answers"}


@pytest.mark.parametrize(
    ("who", "expected"),
    [
        pytest.param(scope(takes=[JAVA]), OPEN | {"java-guide"}, id="learner"),
        pytest.param(scope(), OPEN, id="learner with no courses"),
        pytest.param(
            scope(teaches=[DOCKER], trainer=True),
            OPEN | DOCKER_DOCS | {"trainer-handbook"},
            id="trainer",
        ),
        pytest.param(
            scope(trainer=True), OPEN | {"trainer-handbook"}, id="trainer with no courses"
        ),
        pytest.param(
            scope(takes=[JAVA], teaches=[DOCKER], trainer=True),
            OPEN | DOCKER_DOCS | {"trainer-handbook", "java-guide"},
            id="teaches one course and takes another",
        ),
        pytest.param(
            # say, someone whose trainer role was removed but who still owns a course
            scope(teaches=[JAVA]),
            OPEN | {"java-guide"},
            id="owns a course without the trainer role",
        ),
        pytest.param(ADMIN, OPEN | JAVA_DOCS | DOCKER_DOCS | {"trainer-handbook"}, id="admin"),
    ],
)
def test_each_person_sees_exactly_their_documents(
    library: Session, who: AccessScope, expected: set[str]
) -> None:
    assert names(find(library, who)) == expected


@pytest.mark.parametrize(
    ("who", "course_id", "expected"),
    [
        pytest.param(scope(takes=[JAVA, DOCKER]), JAVA, OPEN | {"java-guide"}, id="learner"),
        # java-news is open to everyone, but it belongs to another course
        pytest.param(scope(takes=[JAVA]), DOCKER, {"policy"}, id="a course they can't see"),
        pytest.param(ADMIN, JAVA, OPEN | JAVA_DOCS | {"trainer-handbook"}, id="admin"),
    ],
)
def test_course_only_narrows_the_results(
    library: Session, who: AccessScope, course_id: int, expected: set[str]
) -> None:
    assert names(find(library, who, course_id)) == expected


def test_hidden_documents_never_appear(db_session: Session) -> None:
    add_document(db_session, "visible")
    add_document(db_session, "not-live", live=False)
    add_document(db_session, "deleted").deleted_at = datetime.now(UTC)
    add_document(db_session, "other-tenant", tenant="other")
    add_document(db_session, "other-model", model="other")
    add_document(db_session, "other-model-version", model_version="2")
    db_session.flush()

    assert names(find(db_session, ADMIN)) == {"visible"}


def test_only_the_live_version_is_searched(db_session: Session) -> None:
    document = add_document(db_session, "guide")
    add_version(db_session, document, 2, [[1.0, 0.0]], live=False)
    assert [result.chunk_id for result in find(db_session, ADMIN)] == ["guide-v1-c1"]

    add_version(db_session, document, 3, [[1.0, 0.0]])
    assert [result.chunk_id for result in find(db_session, ADMIN)] == ["guide-v3-c1"]


def test_closest_first_and_no_more_than_top_k(db_session: Session) -> None:
    # opposite, same direction, right angle, and two that tie
    add_document(
        db_session,
        "guide",
        vectors=[[-1.0, 0.0], [2.0, 0.0], [0.0, 1.0], [1.0, 1.0], [2.0, 2.0]],
    )

    results = find(db_session, ADMIN)

    # equal distances are ordered by id, so the same question gives the same answer
    assert [result.page for result in results] == [2, 4, 5, 3, 1]
    assert [result.distance for result in results] == pytest.approx(
        [0, 0.2929, 0.2929, 1, 2], abs=1e-4
    )
    assert find(db_session, ADMIN, top_k=2) == results[:2]


def test_a_closer_hidden_chunk_does_not_use_up_a_place(db_session: Session) -> None:
    """Fails if the access rules ever run after the search instead of inside it."""
    for number in range(3):
        add_document(db_session, f"secret-{number}", Visibility.COURSE, DOCKER)
    add_document(db_session, "java-guide", Visibility.COURSE, JAVA, vectors=[[0.0, 1.0]])

    assert names(find(db_session, scope(takes=[JAVA]), top_k=1)) == {"java-guide"}


def test_result_has_what_a_citation_needs(db_session: Session) -> None:
    add_document(db_session, "guide")
    assert find(db_session, ADMIN) == [
        RetrievedChunk(
            chunk_id="guide-v1-c1",
            content="guide text 1",
            source_name="guide",
            page=1,
            section="Section 1",
            distance=0.0,
        )
    ]


def test_no_documents_gives_an_empty_list(db_session: Session) -> None:
    assert find(db_session, ADMIN) == []


def test_refuses_top_k_below_one(db_session: Session) -> None:
    with pytest.raises(ValueError, match="top_k"):
        find(db_session, ADMIN, top_k=0)


def test_query_matches_the_documented_one() -> None:
    documented = (PROJECT_ROOT / "docs" / "DATABASE.md").read_text(encoding="utf-8")
    assert SEARCH.text.strip() in documented
