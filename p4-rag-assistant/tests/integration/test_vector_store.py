from datetime import UTC, datetime
from uuid import UUID, uuid4

import pytest
from sqlalchemy import delete, select, text
from sqlalchemy.exc import IntegrityError, OperationalError
from sqlalchemy.orm import Session, sessionmaker

from app.contracts import Chunk, FakeEmbedder, TextBlock
from app.core.errors import NotFoundError
from app.models import ChunkEmbedding, ChunkRow, Document, DocumentVersion
from app.repositories.vector_store import VersionNotReadyError, activate_version, save_chunks
from app.schemas.documents import DocumentStatus, Visibility
from app.services.chunking import chunk

EMBEDDER = FakeEmbedder(dimensions=8)


def add_document(session: Session, versions: int = 1) -> tuple[UUID, list[UUID]]:
    document = Document(
        id=uuid4(),
        source_name="java-guide.pdf",
        source_type="course_material",
        visibility=Visibility.ALL,
        created_by=uuid4(),
    )
    rows = [
        DocumentVersion(
            id=uuid4(),
            document=document,
            version_no=number,
            checksum="a" * 64,
            object_key=f"files/{number}",
            mime_type="application/pdf",
        )
        for number in range(1, versions + 1)
    ]
    ids = [row.id for row in rows]
    document_id = document.id
    session.add_all([document, *rows])
    session.flush()
    return document_id, ids


def make_chunks(document_id: UUID, version: int = 1, pages: int = 3) -> list[Chunk]:
    return chunk(
        [
            TextBlock(f"Page {page} of edition {version}", page, None)
            for page in range(1, pages + 1)
        ],
        source_name="java-guide.pdf",
        document_id=document_id,
        version=version,
        chunk_size=900,
        chunk_overlap=150,
    )


def save(session: Session, version_id: UUID, chunks: list[Chunk], model: str = "fake") -> None:
    vectors = EMBEDDER.embed_documents([item.content for item in chunks])
    save_chunks(session, version_id, chunks, vectors, model, "1")


def saved(session: Session, version_id: UUID) -> list[tuple[Chunk, str, list[float]]]:
    rows = session.execute(
        select(ChunkRow, ChunkEmbedding)
        .join(ChunkEmbedding, ChunkEmbedding.chunk_id == ChunkRow.id)
        .where(ChunkRow.version_id == version_id)
        .order_by(ChunkRow.ordinal, ChunkEmbedding.model)
    )
    return [
        (
            Chunk(
                id=row.id,
                ordinal=row.ordinal,
                page=row.page,
                section=row.section,
                content=row.content,
                content_hash=row.content_hash,
                token_count=row.token_count,
            ),
            embedding.model,
            list(embedding.embedding),
        )
        for row, embedding in rows
    ]


def live_version(session: Session, document_id: UUID) -> UUID | None:
    return session.scalar(select(Document.active_version_id).where(Document.id == document_id))


# save_chunks


def test_saving_twice_gives_the_same_result(db_session: Session) -> None:
    document_id, [version_id] = add_document(db_session)
    chunks = make_chunks(document_id)

    save(db_session, version_id, chunks)
    first = saved(db_session, version_id)
    save(db_session, version_id, chunks)

    assert saved(db_session, version_id) == first
    vectors = EMBEDDER.embed_documents([item.content for item in chunks])
    assert first == [(item, "fake", vector) for item, vector in zip(chunks, vectors, strict=True)]


def test_saving_fewer_chunks_leaves_no_old_ones(db_session: Session) -> None:
    document_id, [version_id, other_id] = add_document(db_session, versions=2)
    save(db_session, version_id, make_chunks(document_id, pages=3))
    save(db_session, other_id, make_chunks(document_id, version=2))

    save(db_session, version_id, make_chunks(document_id, pages=1))

    assert len(saved(db_session, version_id)) == 1
    assert len(saved(db_session, other_id)) == 3


def test_failed_save_keeps_the_earlier_chunks(session_factory: sessionmaker[Session]) -> None:
    with session_factory.begin() as session:
        document_id, [version_id] = add_document(session)
        chunks = make_chunks(document_id)
        save(session, version_id, chunks)

    # the repeated chunk is refused after the old ones have been deleted
    with pytest.raises(IntegrityError), session_factory.begin() as session:
        save(session, version_id, [*chunks, chunks[0]])

    with session_factory() as session:
        assert [item for item, _, _ in saved(session, version_id)] == chunks


@pytest.mark.parametrize(
    ("vectors", "message"),
    [
        ([[1.0], [1.0]], "3 chunks but 2 vectors"),
        ([[1.0], [1.0], [1.0, 2.0]], "same length"),
        ([[], [], []], "same length"),
    ],
)
def test_refuses_vectors_that_do_not_fit(
    db_session: Session, vectors: list[list[float]], message: str
) -> None:
    document_id, [version_id] = add_document(db_session)
    save(db_session, version_id, make_chunks(document_id))
    before = saved(db_session, version_id)

    with pytest.raises(ValueError, match=message):
        save_chunks(db_session, version_id, make_chunks(document_id), vectors, "fake", "1")

    assert saved(db_session, version_id) == before


def test_refuses_no_chunks(db_session: Session) -> None:
    _, [version_id] = add_document(db_session)
    with pytest.raises(ValueError, match="no chunks"):
        save_chunks(db_session, version_id, [], [], "fake", "1")


def test_refuses_to_save_for_an_unknown_version(db_session: Session) -> None:
    with pytest.raises(NotFoundError):
        save(db_session, uuid4(), make_chunks(uuid4()))


def test_two_workers_cannot_mix_their_chunks(session_factory: sessionmaker[Session]) -> None:
    with session_factory.begin() as session:
        document_id, [version_id] = add_document(session)
    chunks = make_chunks(document_id, pages=6)

    with session_factory() as first, session_factory() as second:
        save(first, version_id, chunks[:3])
        second.execute(text("SET LOCAL lock_timeout = '100ms'"))
        # different chunks, so only the lock on the version can stop them
        with pytest.raises(OperationalError, match="lock timeout"):
            save(second, version_id, chunks[3:])


# activate_version


def test_goes_live_and_replaces_the_old_version(db_session: Session) -> None:
    document_id, [first, second] = add_document(db_session, versions=2)
    for number, version_id in enumerate([first, second], start=1):
        save(db_session, version_id, make_chunks(document_id, version=number))
        assert live_version(db_session, document_id) != version_id

        activate_version(db_session, document_id, version_id)

        assert live_version(db_session, document_id) == version_id
        status = select(DocumentVersion.status).where(DocumentVersion.id == version_id)
        assert db_session.scalar(status) == DocumentStatus.INDEXED
    # the old version's chunks are kept
    assert len(saved(db_session, first)) == 3


def test_activating_the_live_version_again_is_harmless(db_session: Session) -> None:
    document_id, [version_id] = add_document(db_session)
    save(db_session, version_id, make_chunks(document_id))
    activate_version(db_session, document_id, version_id)
    activate_version(db_session, document_id, version_id)
    assert live_version(db_session, document_id) == version_id


def test_failure_halfway_leaves_the_old_version_live(
    session_factory: sessionmaker[Session],
) -> None:
    with session_factory.begin() as session:
        document_id, [first, second] = add_document(session, versions=2)
        save(session, first, make_chunks(document_id))
        activate_version(session, document_id, first)

    with pytest.raises(RuntimeError, match="crash"), session_factory.begin() as session:
        save(session, second, make_chunks(document_id, version=2))
        activate_version(session, document_id, second)
        raise RuntimeError("crash")

    with session_factory() as session:
        assert live_version(session, document_id) == first
        assert len(saved(session, first)) == 3
        assert saved(session, second) == []
        status = select(DocumentVersion.status).where(DocumentVersion.id == second)
        assert session.scalar(status) == DocumentStatus.RECEIVED


@pytest.mark.parametrize("missing", [1, 2])
def test_refuses_missing_chunks(db_session: Session, missing: int) -> None:
    document_id, [version_id] = add_document(db_session)
    save(db_session, version_id, make_chunks(document_id))
    db_session.execute(delete(ChunkRow).where(ChunkRow.ordinal == missing))

    with pytest.raises(VersionNotReadyError, match="missing chunks"):
        activate_version(db_session, document_id, version_id)
    assert live_version(db_session, document_id) is None


def test_refuses_a_version_with_no_chunks(db_session: Session) -> None:
    document_id, [version_id] = add_document(db_session)
    with pytest.raises(VersionNotReadyError, match="no chunks"):
        activate_version(db_session, document_id, version_id)


def test_refuses_a_missing_vector(db_session: Session) -> None:
    document_id, [version_id] = add_document(db_session)
    chunks = make_chunks(document_id)
    save(db_session, version_id, chunks)
    db_session.execute(delete(ChunkEmbedding).where(ChunkEmbedding.chunk_id == chunks[1].id))
    # another model covers that chunk, but no model covers all three
    db_session.add(
        ChunkEmbedding(chunk_id=chunks[1].id, model="other", model_version="1", embedding=[1.0])
    )

    with pytest.raises(VersionNotReadyError, match="missing vectors"):
        activate_version(db_session, document_id, version_id)
    assert live_version(db_session, document_id) is None


def test_refuses_an_older_version(db_session: Session) -> None:
    document_id, [first, second] = add_document(db_session, versions=2)
    save(db_session, first, make_chunks(document_id))
    save(db_session, second, make_chunks(document_id, version=2))
    activate_version(db_session, document_id, second)

    with pytest.raises(VersionNotReadyError, match="older"):
        activate_version(db_session, document_id, first)
    assert live_version(db_session, document_id) == second


def test_slow_worker_cannot_bring_back_an_older_version(
    session_factory: sessionmaker[Session],
) -> None:
    with session_factory.begin() as session:
        document_id, [first, second, empty] = add_document(session, versions=3)
        save(session, first, make_chunks(document_id))
        save(session, second, make_chunks(document_id, version=2))

    with session_factory() as slow, session_factory() as fast:
        # the slow worker reads the document before the fast one changes it
        loaded = slow.get_one(Document, document_id)
        assert loaded.active_version_id is None

        activate_version(fast, document_id, second)
        slow.execute(text("SET LOCAL lock_timeout = '100ms'"))
        # Has to wait first. Without the lock, this fails at once for having no chunks.
        with pytest.raises(OperationalError, match="lock timeout"), slow.begin_nested():
            activate_version(slow, document_id, empty)

        fast.commit()
        with pytest.raises(VersionNotReadyError, match="older"):
            activate_version(slow, document_id, first)


def test_refuses_unknown_deleted_and_mismatched(db_session: Session) -> None:
    document_id, [version_id] = add_document(db_session)
    save(db_session, version_id, make_chunks(document_id))
    other_id, _ = add_document(db_session)

    for wrong_document, wrong_version in (
        (uuid4(), version_id),
        (document_id, uuid4()),
        (other_id, version_id),
    ):
        with pytest.raises(NotFoundError):
            activate_version(db_session, wrong_document, wrong_version)

    db_session.get_one(Document, document_id).deleted_at = datetime.now(UTC)
    with pytest.raises(NotFoundError):
        activate_version(db_session, document_id, version_id)
