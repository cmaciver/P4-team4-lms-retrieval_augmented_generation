"""Saves chunks with their vectors, makes a finished version live, and searches.

Nothing here commits. The caller does, so that saving and going live succeed or fail together.
"""

from collections.abc import Sequence
from uuid import UUID

from pgvector.sqlalchemy import VECTOR
from sqlalchemy import bindparam, delete, func, insert, select, text
from sqlalchemy.orm import Session

from app.contracts import AccessScope, Chunk, RetrievedChunk
from app.core.errors import NotFoundError
from app.models import ChunkEmbedding, ChunkRow, Document, DocumentVersion
from app.schemas.documents import DocumentStatus

# From docs/DATABASE.md, so change both together. The access rules must stay inside this query.
SEARCH = text("""
SELECT c.id, c.content, c.page, c.section, d.source_name,
       e.embedding <=> CAST(:query_vector AS vector) AS distance
FROM documents d
JOIN chunks c           ON c.version_id = d.active_version_id
JOIN chunk_embeddings e ON e.chunk_id = c.id
WHERE d.deleted_at IS NULL
  AND d.tenant_id = :tenant_id
  AND e.model = :model
  AND e.model_version = :model_version
  AND (   CAST(:course_id AS bigint) IS NULL
       OR d.course_id IS NULL
       OR d.course_id = CAST(:course_id AS bigint))
  AND (   :is_admin
       OR d.visibility = 'ALL'
       OR (d.visibility = 'COURSE' AND d.course_id = ANY(CAST(:allowed_course_ids AS bigint[])))
       OR (d.visibility = 'TRAINER' AND :is_trainer
           AND (d.course_id IS NULL OR d.course_id = ANY(CAST(:taught_course_ids AS bigint[])))) )
ORDER BY distance, c.id
LIMIT :top_k
""").bindparams(bindparam("query_vector", type_=VECTOR()))


class VersionNotReadyError(Exception):
    """The version is incomplete, or older than the live one."""


def save_chunks(
    session: Session,
    version_id: UUID,
    chunks: Sequence[Chunk],
    vectors: Sequence[Sequence[float]],
    model: str,
    model_version: str,
) -> None:
    """Replaces everything saved for this version, so a retry gives the same result.

    Pass all the chunks in one call, with one vector for each, in the same order.
    """
    if not chunks:
        raise ValueError("There are no chunks to save")
    if len(chunks) != len(vectors):
        raise ValueError(f"Got {len(chunks)} chunks but {len(vectors)} vectors")
    sizes = {len(vector) for vector in vectors}
    if len(sizes) != 1 or 0 in sizes:
        raise ValueError(f"Vectors must all have the same length, got {sorted(sizes)}")

    # locked, so two workers can't replace the same chunks at once
    version = select(DocumentVersion.id).where(DocumentVersion.id == version_id).with_for_update()
    if session.scalar(version) is None:
        raise NotFoundError(f"No version {version_id}")

    # the database deletes their vectors too
    session.execute(delete(ChunkRow).where(ChunkRow.version_id == version_id))
    session.execute(
        insert(ChunkRow),
        [
            {
                "id": chunk.id,
                "version_id": version_id,
                "ordinal": chunk.ordinal,
                "page": chunk.page,
                "section": chunk.section,
                "content": chunk.content,
                "content_hash": chunk.content_hash,
                "token_count": chunk.token_count,
            }
            for chunk in chunks
        ],
    )
    session.execute(
        insert(ChunkEmbedding),
        [
            {
                "chunk_id": chunk.id,
                "model": model,
                "model_version": model_version,
                "embedding": list(vector),
            }
            for chunk, vector in zip(chunks, vectors, strict=True)
        ],
    )


def activate_version(session: Session, document_id: UUID, version_id: UUID) -> None:
    """Makes this the only version that search uses. Does nothing if it's already live."""
    # Locked, so two workers can't go live at once. populate_existing reads the row again even if
    # this session loaded it earlier, because another worker may have changed it since.
    document = session.scalar(
        select(Document)
        .where(Document.id == document_id, Document.deleted_at.is_(None))
        .with_for_update()
        .execution_options(populate_existing=True)
    )
    if document is None:
        raise NotFoundError(f"No document {document_id}")
    if document.active_version_id == version_id:
        return

    version = session.get(DocumentVersion, version_id)
    if version is None or version.document_id != document_id:
        raise NotFoundError(f"Document {document_id} has no version {version_id}")

    if document.active_version_id is not None:
        live = session.get_one(DocumentVersion, document.active_version_id)
        if version.version_no < live.version_no:
            raise VersionNotReadyError(
                f"Version {version.version_no} is older than live version {live.version_no}"
            )

    _check_complete(session, version_id)
    document.active_version_id = version_id
    version.status = DocumentStatus.INDEXED
    session.flush()


def search(
    session: Session,
    query_vector: Sequence[float],
    scope: AccessScope,
    top_k: int,
    model: str,
    model_version: str,
    course_id: int | None = None,
) -> list[RetrievedChunk]:
    """The closest chunks this person may see, best first. Weak matches are included.

    `course_id` only narrows the results. Documents that belong to no course still count.
    """
    if top_k < 1:
        raise ValueError(f"top_k must be at least 1, got {top_k}")
    rows = session.execute(
        SEARCH,
        {
            "query_vector": list(query_vector),
            "tenant_id": scope.tenant_id,
            "model": model,
            "model_version": model_version,
            "course_id": course_id,
            "is_admin": scope.is_admin,
            "is_trainer": scope.is_trainer,
            "allowed_course_ids": sorted(scope.course_ids),
            "taught_course_ids": sorted(scope.taught_course_ids),
            "top_k": top_k,
        },
    )
    return [
        RetrievedChunk(
            chunk_id=row.id,
            content=row.content,
            source_name=row.source_name,
            page=row.page,
            section=row.section,
            distance=row.distance,
        )
        for row in rows
    ]


def _check_complete(session: Session, version_id: UUID) -> None:
    """The total isn't stored, so a missing last chunk can't be noticed here.

    save_chunks prevents that by saving all of them or none.
    """
    count, first, last = session.execute(
        select(func.count(), func.min(ChunkRow.ordinal), func.max(ChunkRow.ordinal)).where(
            ChunkRow.version_id == version_id
        )
    ).one()
    if count == 0:
        raise VersionNotReadyError(f"Version {version_id} has no chunks")
    # chunking counts from 1
    if first > 1 or last - first + 1 != count:
        raise VersionNotReadyError(f"Version {version_id} has missing chunks")

    # one model must cover every chunk, because search only looks at one model
    covered = session.scalar(
        select(ChunkEmbedding.model)
        .join(ChunkRow, ChunkRow.id == ChunkEmbedding.chunk_id)
        .where(ChunkRow.version_id == version_id)
        .group_by(ChunkEmbedding.model, ChunkEmbedding.model_version)
        .having(func.count() == count)
        .limit(1)
    )
    if covered is None:
        raise VersionNotReadyError(f"Version {version_id} has missing vectors")
