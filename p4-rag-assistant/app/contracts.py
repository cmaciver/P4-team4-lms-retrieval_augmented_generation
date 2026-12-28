"""Types, protocols and fakes shared by every module.

Code against the protocols. Use the fakes in tests, or in place of a module that isn't built yet.
Methods that do I/O are async. Parsing and splitting are not.
"""

import hashlib
import math
import re
from collections.abc import Iterable, Mapping, Sequence
from dataclasses import dataclass, field, replace
from datetime import UTC, datetime
from enum import StrEnum
from typing import ClassVar, Protocol

# ---------- Errors ----------


class RagError(Exception):
    """Base for expected failures. The API layer turns `code` into a response."""

    code: ClassVar[str] = "INTERNAL_ERROR"


class InvalidTokenError(RagError):
    code = "UNAUTHENTICATED"


class AccessDeniedError(RagError):
    code = "FORBIDDEN"


class NotFoundError(RagError):
    code = "NOT_FOUND"


class UnsupportedFileError(RagError):
    code = "UNSUPPORTED_FILE"


class FileTooLargeError(RagError):
    code = "FILE_TOO_LARGE"


class ProviderUnavailableError(RagError):
    code = "PROVIDER_UNAVAILABLE"


# ---------- Types ----------


class Role(StrEnum):
    """Values of the `roles` claim in P3 tokens."""

    ADMIN = "ADMIN"
    TRAINER = "TRAINER"
    LEARNER = "LEARNER"


class Visibility(StrEnum):
    COURSE = "course"
    TRAINER = "trainer"
    LEARNER_PRIVATE = "learner-private"


class SourceType(StrEnum):
    COURSE_MATERIAL = "course_material"
    LEARNING_POLICY = "learning_policy"
    TECHNICAL_DOCUMENTATION = "technical_documentation"
    LEARNER_GUIDANCE = "learner_guidance"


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


@dataclass(frozen=True, slots=True)
class Principal:
    """The verified caller. Built from the token, never from a request body."""

    user_id: str
    # from TENANT_ID in the settings, because P3 serves one organisation
    tenant_id: str
    roles: frozenset[Role]
    # passed on to P3 calls and kept out of repr so it can't reach a log
    access_token: str = field(default="", repr=False)


@dataclass(frozen=True, slots=True)
class Scope:
    """Who a document or chunk belongs to."""

    tenant_id: str
    visibility: Visibility
    # None means the whole tenant
    course_id: int | None = None
    # the learner a learner-private document belongs to
    owner_id: str | None = None


@dataclass(frozen=True, slots=True)
class AccessFilter:
    """What a caller may read. The defaults allow nothing.

    A vector store must apply the same rules as `allows` inside its query, not to the results.
    """

    tenant_id: str
    user_id: str
    visibilities: frozenset[Visibility] = frozenset()
    course_ids: frozenset[int] = frozenset()
    all_courses: bool = False

    def allows(self, scope: Scope) -> bool:
        if scope.tenant_id != self.tenant_id or scope.visibility not in self.visibilities:
            return False
        if scope.visibility is Visibility.LEARNER_PRIVATE and scope.owner_id != self.user_id:
            return False
        return scope.course_id is None or self.all_courses or scope.course_id in self.course_ids

    def for_course(self, course_id: int) -> "AccessFilter":
        """Limits the filter to one course. Documents for the whole tenant stay readable."""
        if not self.all_courses and course_id not in self.course_ids:
            raise AccessDeniedError("No access to this course")
        return replace(self, course_ids=frozenset({course_id}), all_courses=False)


@dataclass(frozen=True, slots=True)
class NewDocument:
    """An upload before it is stored."""

    file_name: str
    content: bytes = field(repr=False)
    source_type: SourceType
    visibility: Visibility
    course_id: int | None = None
    source_version: int = 1


@dataclass(frozen=True, slots=True)
class Document:
    document_id: str
    source_name: str
    source_type: SourceType
    scope: Scope
    version: int
    checksum: str
    status: DocumentStatus
    object_key: str
    created_at: datetime
    updated_at: datetime
    chunk_count: int = 0
    error_code: str | None = None


@dataclass(frozen=True, slots=True)
class ExtractedSection:
    """Text from one page or section, in reading order."""

    text: str = field(repr=False)
    page: int | None = None
    section: str | None = None


@dataclass(frozen=True, slots=True)
class Chunk:
    # stable across reindexing, for example java-guide-v3-p004-c02
    chunk_id: str
    document_id: str
    document_version: int
    ordinal: int
    text: str = field(repr=False)
    source_name: str
    scope: Scope
    content_hash: str
    token_count: int
    page: int | None = None
    section: str | None = None


@dataclass(frozen=True, slots=True)
class EmbeddedChunk:
    chunk: Chunk
    vector: tuple[float, ...] = field(repr=False)
    embedding_model: str


@dataclass(frozen=True, slots=True)
class RetrievedChunk:
    chunk: Chunk
    # higher is closer
    score: float


@dataclass(frozen=True, slots=True)
class ConversationTurn:
    question: str = field(repr=False)
    answer: str = field(repr=False)


@dataclass(frozen=True, slots=True)
class LLMResult:
    text: str = field(repr=False)
    # None when the provider doesn't report them
    input_tokens: int | None = None
    output_tokens: int | None = None


@dataclass(frozen=True, slots=True)
class Citation:
    chunk_id: str
    document: str
    page: int | None = None
    section: str | None = None


@dataclass(frozen=True, slots=True)
class Answer:
    text: str
    citations: tuple[Citation, ...]
    # set by our citation checks, never by the LLM
    grounded: bool
    session_id: str | None = None


# ---------- Protocols ----------


class TokenVerifier(Protocol):
    async def verify(self, token: str) -> Principal:
        """Raises InvalidTokenError."""
        ...


class P3Client(Protocol):
    async def accessible_course_ids(self, principal: Principal) -> frozenset[int]:
        """Courses P3 lets this caller read. Raises ProviderUnavailableError."""
        ...


class AccessPolicy(Protocol):
    async def filter_for(self, principal: Principal) -> AccessFilter: ...


class TextExtractor(Protocol):
    def extract(self, content: bytes, file_name: str) -> list[ExtractedSection]:
        """Raises UnsupportedFileError."""
        ...


class Chunker(Protocol):
    def split(self, document: Document, sections: Sequence[ExtractedSection]) -> list[Chunk]: ...


class Embedder(Protocol):
    @property
    def model(self) -> str: ...

    async def embed_documents(self, texts: Sequence[str]) -> list[tuple[float, ...]]: ...

    async def embed_query(self, text: str) -> tuple[float, ...]: ...


class VectorStore(Protocol):
    async def upsert(self, chunks: Sequence[EmbeddedChunk]) -> None:
        """Safe to repeat. New chunks stay hidden until their version is activated."""
        ...

    async def activate_version(self, document_id: str, version: int) -> None:
        """Makes this the only searchable version of the document."""
        ...

    async def search(
        self, vector: Sequence[float], access: AccessFilter, top_k: int
    ) -> list[RetrievedChunk]:
        """Best matches first. The filter is required and applies inside the query."""
        ...

    async def delete_document(self, document_id: str) -> None: ...


class DocumentRepository(Protocol):
    async def save(self, document: Document) -> None:
        """Inserts or replaces by document_id."""
        ...

    async def get(self, document_id: str) -> Document | None: ...

    async def find_duplicate(self, checksum: str, scope: Scope) -> Document | None:
        """An indexed document with the same content and scope."""
        ...


class ObjectStorage(Protocol):
    async def put(self, key: str, content: bytes) -> None: ...

    async def get(self, key: str) -> bytes:
        """Raises NotFoundError."""
        ...

    async def delete(self, key: str) -> None: ...


class IngestionQueue(Protocol):
    async def enqueue(self, document_id: str, version: int) -> None: ...


class DocumentService(Protocol):
    """What the documents router calls. Every method checks the caller's permission."""

    async def submit(self, document: NewDocument, principal: Principal) -> Document: ...

    async def get(self, document_id: str, principal: Principal) -> Document:
        """Raises NotFoundError, also when the document is in another tenant."""
        ...

    async def reindex(self, document_ids: Sequence[str], principal: Principal) -> list[Document]:
        """Queues all of them, or none if one can't be found."""
        ...


class Retriever(Protocol):
    async def retrieve(
        self, question: str, principal: Principal, top_k: int, course_id: int | None = None
    ) -> list[RetrievedChunk]: ...


class LLMClient(Protocol):
    async def complete(self, system: str, prompt: str) -> LLMResult:
        """Raises ProviderUnavailableError."""
        ...


class ConversationStore(Protocol):
    """Sessions belong to one user in one tenant. Raises NotFoundError for anyone else's."""

    async def history(self, session_id: str, principal: Principal) -> list[ConversationTurn]: ...

    async def append(
        self, session_id: str, principal: Principal, turn: ConversationTurn
    ) -> None: ...


class RagService(Protocol):
    """What the ask router calls."""

    async def answer(
        self,
        question: str,
        principal: Principal,
        session_id: str | None = None,
        course_id: int | None = None,
    ) -> Answer: ...


# ---------- Fakes ----------
# In memory and repeatable. For tests and local work only, never wired into create_app.


class FakeTokenVerifier:
    """Accepts only the tokens it was given."""

    def __init__(self, principals: Mapping[str, Principal]) -> None:
        self._principals = dict(principals)

    async def verify(self, token: str) -> Principal:
        if token not in self._principals:
            raise InvalidTokenError("Unknown token")
        return self._principals[token]


class FakeP3Client:
    def __init__(self, courses_by_user: Mapping[str, Iterable[int]] | None = None) -> None:
        self._courses = {
            user_id: frozenset(course_ids)
            for user_id, course_ids in (courses_by_user or {}).items()
        }

    async def accessible_course_ids(self, principal: Principal) -> frozenset[int]:
        return self._courses.get(principal.user_id, frozenset())


class FakeAccessPolicy:
    def __init__(self, p3: P3Client) -> None:
        self._p3 = p3

    async def filter_for(self, principal: Principal) -> AccessFilter:
        visibilities: set[Visibility] = set()
        if principal.roles:
            visibilities |= {Visibility.COURSE, Visibility.LEARNER_PRIVATE}
        if principal.roles & {Role.TRAINER, Role.ADMIN}:
            visibilities.add(Visibility.TRAINER)
        return AccessFilter(
            tenant_id=principal.tenant_id,
            user_id=principal.user_id,
            visibilities=frozenset(visibilities),
            course_ids=await self._p3.accessible_course_ids(principal),
            all_courses=Role.ADMIN in principal.roles,
        )


class FakeTextExtractor:
    """Reads .txt and .md as one section."""

    def extract(self, content: bytes, file_name: str) -> list[ExtractedSection]:
        if not file_name.lower().endswith((".txt", ".md")):
            raise UnsupportedFileError("Only .txt and .md are supported")
        return [ExtractedSection(text=content.decode("utf-8"))]


class FakeChunker:
    """Makes one chunk per section that has text."""

    def split(self, document: Document, sections: Sequence[ExtractedSection]) -> list[Chunk]:
        kept = [section for section in sections if section.text.strip()]
        return [
            Chunk(
                chunk_id=f"{document.document_id}-v{document.version}-c{ordinal:02d}",
                document_id=document.document_id,
                document_version=document.version,
                ordinal=ordinal,
                text=section.text,
                source_name=document.source_name,
                scope=document.scope,
                content_hash=_sha256(section.text.encode()),
                token_count=len(section.text.split()),
                page=section.page,
                section=section.section,
            )
            for ordinal, section in enumerate(kept, start=1)
        ]


class FakeEmbedder:
    """Counts hashed words, so texts that share words score as similar."""

    def __init__(self, dimensions: int = 256) -> None:
        self._dimensions = dimensions

    @property
    def model(self) -> str:
        return "fake-embedder"

    async def embed_documents(self, texts: Sequence[str]) -> list[tuple[float, ...]]:
        return [self._embed(text) for text in texts]

    async def embed_query(self, text: str) -> tuple[float, ...]:
        return self._embed(text)

    def _embed(self, text: str) -> tuple[float, ...]:
        vector = [0.0] * self._dimensions
        for word in re.findall(r"\w+", text.lower()):
            digest = hashlib.sha256(word.encode()).digest()
            vector[int.from_bytes(digest[:4]) % self._dimensions] += 1.0
        return tuple(vector)


class FakeVectorStore:
    def __init__(self) -> None:
        self._chunks: dict[str, EmbeddedChunk] = {}
        self._active: dict[str, int] = {}

    async def upsert(self, chunks: Sequence[EmbeddedChunk]) -> None:
        self._chunks.update({item.chunk.chunk_id: item for item in chunks})

    async def activate_version(self, document_id: str, version: int) -> None:
        self._active[document_id] = version

    async def search(
        self, vector: Sequence[float], access: AccessFilter, top_k: int
    ) -> list[RetrievedChunk]:
        matches = [
            RetrievedChunk(item.chunk, _cosine(vector, item.vector))
            for item in self._chunks.values()
            if self._active.get(item.chunk.document_id) == item.chunk.document_version
            and access.allows(item.chunk.scope)
        ]
        matches.sort(key=lambda match: (-match.score, match.chunk.chunk_id))
        return matches[:top_k]

    async def delete_document(self, document_id: str) -> None:
        self._active.pop(document_id, None)
        self._chunks = {
            chunk_id: item
            for chunk_id, item in self._chunks.items()
            if item.chunk.document_id != document_id
        }


class FakeDocumentRepository:
    def __init__(self) -> None:
        self._documents: dict[str, Document] = {}

    async def save(self, document: Document) -> None:
        self._documents[document.document_id] = document

    async def get(self, document_id: str) -> Document | None:
        return self._documents.get(document_id)

    async def find_duplicate(self, checksum: str, scope: Scope) -> Document | None:
        for document in self._documents.values():
            if (
                document.status is DocumentStatus.INDEXED
                and document.checksum == checksum
                and document.scope == scope
            ):
                return document
        return None


class FakeObjectStorage:
    def __init__(self) -> None:
        self._objects: dict[str, bytes] = {}

    async def put(self, key: str, content: bytes) -> None:
        self._objects[key] = content

    async def get(self, key: str) -> bytes:
        if key not in self._objects:
            raise NotFoundError("Object not found")
        return self._objects[key]

    async def delete(self, key: str) -> None:
        self._objects.pop(key, None)


class FakeIngestionQueue:
    """Keeps the jobs in `jobs` so a test can look at them."""

    def __init__(self) -> None:
        self.jobs: list[tuple[str, int]] = []

    async def enqueue(self, document_id: str, version: int) -> None:
        self.jobs.append((document_id, version))


class FakeDocumentService:
    """Accepts uploads from admins and leaves them queued."""

    def __init__(self) -> None:
        self._documents: dict[str, Document] = {}

    async def submit(self, document: NewDocument, principal: Principal) -> Document:
        self._require_admin(principal)
        document_id = f"doc-{len(self._documents) + 1}"
        now = datetime.now(UTC)
        stored = Document(
            document_id=document_id,
            source_name=document.file_name,
            source_type=document.source_type,
            scope=Scope(principal.tenant_id, document.visibility, document.course_id),
            version=document.source_version,
            checksum=_sha256(document.content),
            status=DocumentStatus.QUEUED,
            object_key=f"fake/{document_id}",
            created_at=now,
            updated_at=now,
        )
        self._documents[document_id] = stored
        return stored

    async def get(self, document_id: str, principal: Principal) -> Document:
        self._require_admin(principal)
        document = self._documents.get(document_id)
        if document is None or document.scope.tenant_id != principal.tenant_id:
            raise NotFoundError("Document not found")
        return document

    async def reindex(self, document_ids: Sequence[str], principal: Principal) -> list[Document]:
        found = [await self.get(document_id, principal) for document_id in document_ids]
        queued = [
            replace(document, status=DocumentStatus.REINDEX_QUEUED, updated_at=datetime.now(UTC))
            for document in found
        ]
        self._documents.update({document.document_id: document for document in queued})
        return queued

    @staticmethod
    def _require_admin(principal: Principal) -> None:
        if Role.ADMIN not in principal.roles:
            raise AccessDeniedError("Admin role required")


class FakeRetriever:
    """Returns the given chunks the caller may read, in the given order."""

    def __init__(self, policy: AccessPolicy, chunks: Sequence[RetrievedChunk] = ()) -> None:
        self._policy = policy
        self._chunks = list(chunks)

    async def retrieve(
        self, question: str, principal: Principal, top_k: int, course_id: int | None = None
    ) -> list[RetrievedChunk]:
        access = await self._policy.filter_for(principal)
        if course_id is not None:
            access = access.for_course(course_id)
        return [item for item in self._chunks if access.allows(item.chunk.scope)][:top_k]


class FakeLLMClient:
    """Always gives the same reply. Keeps what it was sent in `calls`."""

    def __init__(self, reply: str = "Fake answer.") -> None:
        self._reply = reply
        self.calls: list[tuple[str, str]] = []

    async def complete(self, system: str, prompt: str) -> LLMResult:
        self.calls.append((system, prompt))
        return LLMResult(
            self._reply, len((system + " " + prompt).split()), len(self._reply.split())
        )


class FakeConversationStore:
    def __init__(self) -> None:
        self._owners: dict[str, tuple[str, str]] = {}
        self._turns: dict[str, list[ConversationTurn]] = {}

    async def history(self, session_id: str, principal: Principal) -> list[ConversationTurn]:
        if self._owners.get(session_id) != (principal.tenant_id, principal.user_id):
            raise NotFoundError("Session not found")
        return list(self._turns[session_id])

    async def append(self, session_id: str, principal: Principal, turn: ConversationTurn) -> None:
        caller = (principal.tenant_id, principal.user_id)
        if self._owners.setdefault(session_id, caller) != caller:
            raise NotFoundError("Session not found")
        self._turns.setdefault(session_id, []).append(turn)


class FakeRagService:
    """Gives a fixed answer. By default it says there isn't enough information."""

    def __init__(self, answer: Answer | None = None) -> None:
        self._answer = answer or Answer(
            text="Approved sources do not contain enough information.",
            citations=(),
            grounded=False,
        )

    async def answer(
        self,
        question: str,
        principal: Principal,
        session_id: str | None = None,
        course_id: int | None = None,
    ) -> Answer:
        return replace(self._answer, session_id=session_id or "fake-session")


def _sha256(content: bytes) -> str:
    return f"sha256:{hashlib.sha256(content).hexdigest()}"


def _cosine(left: Sequence[float], right: Sequence[float]) -> float:
    dot = sum(a * b for a, b in zip(left, right, strict=True))
    norm = math.hypot(*left) * math.hypot(*right)
    return dot / norm if norm else 0.0
