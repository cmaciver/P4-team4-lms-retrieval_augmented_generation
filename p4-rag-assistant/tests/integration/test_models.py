import subprocess
from datetime import UTC, datetime, timedelta
from uuid import uuid4

import pytest
from sqlalchemy import select, text
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session, sessionmaker

from app.models import (
    AuditEvent,
    Base,
    ChunkEmbedding,
    ChunkRow,
    Conversation,
    ConversationMessage,
    Document,
    DocumentVersion,
    IngestionJob,
)
from app.schemas.documents import DocumentStatus, Visibility


def new_document() -> Document:
    return Document(
        id=uuid4(),
        source_name="java-guide.pdf",
        source_type="course_material",
        visibility=Visibility.COURSE,
        course_id=7,
        created_by=uuid4(),
    )


def new_version(document: Document, version_no: int = 1) -> DocumentVersion:
    return DocumentVersion(
        id=uuid4(),
        document=document,
        version_no=version_no,
        checksum="a" * 64,
        object_key="files/java-guide.pdf",
        mime_type="application/pdf",
    )


def test_saves_and_reads_every_table(session_factory: sessionmaker[Session]) -> None:
    document = new_document()
    version = new_version(document)
    chunk = ChunkRow(
        id="java-guide-1a2b3c4d-v1-p004-c02",
        version=version,
        ordinal=0,
        page=4,
        section="Loops",
        content="A for loop repeats.",
        content_hash="b" * 64,
        token_count=5,
    )
    conversation = Conversation(
        id=uuid4(), user_id=uuid4(), expires_at=datetime.now(UTC) + timedelta(days=1)
    )
    rows: list[Base] = [
        document,
        version,
        chunk,
        ChunkEmbedding(chunk=chunk, model="fake", model_version="1", embedding=[0.5, 0.0, -1.0]),
        IngestionJob(version=version),
        conversation,
        ConversationMessage(conversation=conversation, role="USER", content="What is it?"),
        AuditEvent(action="DOCUMENT_UPLOAD", resource_type="document", outcome="SUCCESS"),
    ]
    # a new table must be added to this test
    assert {type(row).__tablename__ for row in rows} == set(Base.metadata.tables)
    version_id, owner_id = version.id, conversation.user_id
    with session_factory.begin() as session:
        # children first, to show that the links set the order
        session.add_all(reversed(rows))
        session.flush()
        document.active_version_id = version.id

    # a new session, so everything comes from the database and not from memory
    with session_factory() as session:
        saved_document = session.scalars(select(Document)).one()
        assert saved_document.source_name == "java-guide.pdf"
        assert saved_document.visibility == "COURSE"
        assert saved_document.course_id == 7
        assert saved_document.tenant_id == "lms"
        assert saved_document.active_version_id == version_id
        assert saved_document.created_at.tzinfo is not None
        assert saved_document.deleted_at is None

        saved_version = session.scalars(select(DocumentVersion)).one()
        assert saved_version.status == DocumentStatus.RECEIVED
        assert saved_version.checksum == "a" * 64

        saved_chunk = session.scalars(select(ChunkRow)).one()
        assert (saved_chunk.page, saved_chunk.section) == (4, "Loops")
        assert saved_chunk.content == "A for loop repeats."

        assert list(session.scalars(select(ChunkEmbedding)).one().embedding) == [0.5, 0.0, -1.0]

        job = session.scalars(select(IngestionJob)).one()
        assert (job.status, job.attempts, job.error_code) == ("QUEUED", 0, None)

        assert session.scalars(select(Conversation)).one().user_id == owner_id
        assert session.scalars(select(ConversationMessage)).one().content == "What is it?"
        assert session.scalars(select(AuditEvent)).one().actor_id is None


def test_live_version_must_belong_to_the_same_document(db_session: Session) -> None:
    first, second = new_document(), new_document()
    other_version = new_version(second)
    db_session.add_all([first, second, other_version])
    db_session.flush()

    first.active_version_id = other_version.id
    with pytest.raises(IntegrityError, match="fk_documents_active_version"):
        db_session.flush()


def test_changing_a_row_moves_updated_at(session_factory: sessionmaker[Session]) -> None:
    document = new_document()
    with session_factory.begin() as session:
        session.add(document)
    with session_factory.begin() as session:
        saved = session.scalars(select(Document)).one()
        before = saved.updated_at
        saved.source_name = "java-guide-2.pdf"
    with session_factory() as session:
        assert session.scalars(select(Document)).one().updated_at > before


def test_alembic_check_finds_no_differences(
    alembic_check: subprocess.CompletedProcess[str],
) -> None:
    assert alembic_check.returncode == 0, alembic_check.stdout + alembic_check.stderr


def test_check_rules_match_the_tables(db_session: Session) -> None:
    """Compares the rules themselves, by having Postgres write both sets out the same way."""
    query = text(
        "SELECT conname, pg_get_constraintdef(oid) FROM pg_constraint "
        "WHERE contype = 'c' AND connamespace = CAST(:schema AS regnamespace)"
    )
    from_migration = {name: rule for name, rule in db_session.execute(query, {"schema": "public"})}

    # build the tables from the classes in a spare schema, which the rollback removes
    db_session.execute(text("CREATE SCHEMA from_classes"))
    db_session.execute(text("SET LOCAL search_path TO from_classes, public"))
    Base.metadata.create_all(db_session.connection(), checkfirst=False)
    from_classes = {
        name: rule for name, rule in db_session.execute(query, {"schema": "from_classes"})
    }
    db_session.rollback()

    assert from_migration
    assert from_classes == from_migration
