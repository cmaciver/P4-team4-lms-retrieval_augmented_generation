"""SQLAlchemy classes for the tables. docs/DATABASE.md explains what each table is for.

The migrations create the tables, not these classes. `alembic check` must find no differences.

When saving new rows together, link the objects, as in `DocumentVersion(document=document)`.
SQLAlchemy then inserts them in the right order. With only the ids, it can get the order wrong.
"""

from datetime import datetime
from uuid import UUID

from pgvector.sqlalchemy import VECTOR
from sqlalchemy import (
    CHAR,
    BigInteger,
    CheckConstraint,
    DateTime,
    ForeignKey,
    ForeignKeyConstraint,
    Identity,
    Index,
    String,
    Text,
    UniqueConstraint,
    func,
    text,
)
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column, relationship


class Base(DeclarativeBase):
    type_annotation_map = {datetime: DateTime(timezone=True)}  # noqa: RUF012


class Document(Base):
    __tablename__ = "documents"
    __table_args__ = (
        CheckConstraint(
            "visibility IN ('ALL', 'COURSE', 'TRAINER')", name="ck_documents_visibility"
        ),
        CheckConstraint(
            "visibility <> 'COURSE' OR course_id IS NOT NULL", name="ck_documents_course"
        ),
        # The live version must belong to the same document.
        # use_alter, because the two tables point at each other
        ForeignKeyConstraint(
            ["id", "active_version_id"],
            ["document_versions.document_id", "document_versions.id"],
            name="fk_documents_active_version",
            use_alter=True,
        ),
        Index("ix_documents_scope", "tenant_id", "visibility", "course_id"),
    )

    id: Mapped[UUID] = mapped_column(primary_key=True, server_default=func.gen_random_uuid())
    tenant_id: Mapped[str] = mapped_column(String(50), server_default="lms")
    # shown in citations
    source_name: Mapped[str] = mapped_column(String(255))
    source_type: Mapped[str] = mapped_column(String(50))
    visibility: Mapped[str] = mapped_column(String(20))
    # P3's course id
    course_id: Mapped[int | None] = mapped_column(BigInteger)
    # the only version that search may use
    active_version_id: Mapped[UUID | None]
    # P3's user id
    created_by: Mapped[UUID]
    created_at: Mapped[datetime] = mapped_column(server_default=func.now())
    updated_at: Mapped[datetime] = mapped_column(server_default=func.now(), onupdate=func.now())
    # set means soft deleted
    deleted_at: Mapped[datetime | None]


class DocumentVersion(Base):
    __tablename__ = "document_versions"
    __table_args__ = (
        UniqueConstraint("document_id", "version_no", name="uk_versions_document_no"),
        UniqueConstraint("document_id", "id", name="uk_versions_document_id"),
        CheckConstraint("version_no >= 1", name="ck_versions_no"),
        CheckConstraint(
            "status IN ('RECEIVED', 'VALIDATING', 'REJECTED', 'QUEUED', 'PROCESSING', "
            "'INDEXED', 'FAILED', 'REINDEX_QUEUED', 'DELETED')",
            name="ck_versions_status",
        ),
        Index("ix_versions_checksum", "checksum"),
    )

    id: Mapped[UUID] = mapped_column(primary_key=True, server_default=func.gen_random_uuid())
    document_id: Mapped[UUID] = mapped_column(ForeignKey("documents.id", ondelete="CASCADE"))
    version_no: Mapped[int]
    # SHA-256 hex, finds duplicates
    checksum: Mapped[str] = mapped_column(CHAR(64))
    # where the original file is stored
    object_key: Mapped[str] = mapped_column(String(500))
    mime_type: Mapped[str] = mapped_column(String(100))
    status: Mapped[str] = mapped_column(String(20), server_default="RECEIVED")
    created_at: Mapped[datetime] = mapped_column(server_default=func.now())
    updated_at: Mapped[datetime] = mapped_column(server_default=func.now(), onupdate=func.now())

    # named, because the tables are linked in both directions
    document: Mapped[Document] = relationship(foreign_keys=[document_id])


class ChunkRow(Base):
    """A saved chunk. `contracts.Chunk` is the one that chunking hands over."""

    __tablename__ = "chunks"
    __table_args__ = (UniqueConstraint("version_id", "ordinal", name="uk_chunks_version_ordinal"),)

    # for example java-guide-1a2b3c4d-v3-p004-c02
    id: Mapped[str] = mapped_column(String(200), primary_key=True)
    version_id: Mapped[UUID] = mapped_column(ForeignKey("document_versions.id", ondelete="CASCADE"))
    # order within the version
    ordinal: Mapped[int]
    page: Mapped[int | None]
    section: Mapped[str | None] = mapped_column(String(255))
    content: Mapped[str] = mapped_column(Text)
    content_hash: Mapped[str] = mapped_column(CHAR(64))
    token_count: Mapped[int]
    created_at: Mapped[datetime] = mapped_column(server_default=func.now())

    version: Mapped[DocumentVersion] = relationship()


class ChunkEmbedding(Base):
    __tablename__ = "chunk_embeddings"

    chunk_id: Mapped[str] = mapped_column(
        String(200), ForeignKey("chunks.id", ondelete="CASCADE"), primary_key=True
    )
    model: Mapped[str] = mapped_column(String(100), primary_key=True)
    model_version: Mapped[str] = mapped_column(String(50), primary_key=True)
    # the size isn't fixed until the model is chosen
    embedding: Mapped[list[float]] = mapped_column(VECTOR())
    created_at: Mapped[datetime] = mapped_column(server_default=func.now())

    chunk: Mapped[ChunkRow] = relationship()


class IngestionJob(Base):
    __tablename__ = "ingestion_jobs"
    __table_args__ = (
        CheckConstraint(
            "status IN ('QUEUED', 'RUNNING', 'SUCCEEDED', 'FAILED')", name="ck_jobs_status"
        ),
        Index("ix_jobs_version", "version_id"),
        Index("ix_jobs_status", "status", "created_at"),
    )

    id: Mapped[UUID] = mapped_column(primary_key=True, server_default=func.gen_random_uuid())
    version_id: Mapped[UUID] = mapped_column(ForeignKey("document_versions.id", ondelete="CASCADE"))
    status: Mapped[str] = mapped_column(String(20), server_default="QUEUED")
    attempts: Mapped[int] = mapped_column(server_default=text("0"))
    error_code: Mapped[str | None] = mapped_column(String(50))
    created_at: Mapped[datetime] = mapped_column(server_default=func.now())
    updated_at: Mapped[datetime] = mapped_column(server_default=func.now(), onupdate=func.now())

    version: Mapped[DocumentVersion] = relationship()


class Conversation(Base):
    __tablename__ = "conversations"
    __table_args__ = (
        Index("ix_conversations_user", "user_id"),
        Index("ix_conversations_expiry", "expires_at"),
    )

    # the session_id in the API
    id: Mapped[UUID] = mapped_column(primary_key=True, server_default=func.gen_random_uuid())
    tenant_id: Mapped[str] = mapped_column(String(50), server_default="lms")
    # the owner, to check on every call
    user_id: Mapped[UUID]
    created_at: Mapped[datetime] = mapped_column(server_default=func.now())
    expires_at: Mapped[datetime]


class ConversationMessage(Base):
    __tablename__ = "conversation_messages"
    __table_args__ = (
        CheckConstraint("role IN ('USER', 'ASSISTANT')", name="ck_messages_role"),
        Index("ix_messages_conversation", "conversation_id", "id"),
    )

    id: Mapped[int] = mapped_column(BigInteger, Identity(always=True), primary_key=True)
    conversation_id: Mapped[UUID] = mapped_column(
        ForeignKey("conversations.id", ondelete="CASCADE")
    )
    role: Mapped[str] = mapped_column(String(20))
    content: Mapped[str] = mapped_column(Text)
    created_at: Mapped[datetime] = mapped_column(server_default=func.now())

    conversation: Mapped[Conversation] = relationship()


class AuditEvent(Base):
    __tablename__ = "audit_events"
    __table_args__ = (
        CheckConstraint("outcome IN ('SUCCESS', 'DENIED', 'FAILED')", name="ck_audit_outcome"),
        Index("ix_audit_occurred", "occurred_at"),
    )

    id: Mapped[int] = mapped_column(BigInteger, Identity(always=True), primary_key=True)
    # None when the caller is unknown
    actor_id: Mapped[UUID | None]
    # for example DOCUMENT_UPLOAD or REINDEX
    action: Mapped[str] = mapped_column(String(50))
    resource_type: Mapped[str] = mapped_column(String(50))
    resource_id: Mapped[str | None] = mapped_column(String(200))
    outcome: Mapped[str] = mapped_column(String(20))
    correlation_id: Mapped[str | None] = mapped_column(String(100))
    occurred_at: Mapped[datetime] = mapped_column(server_default=func.now())
