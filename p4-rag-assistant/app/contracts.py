"""Types, protocols and fakes shared by every module. CLAUDE.md is the agreed version.

Other people build against these, so tell the team before changing one.
"""

import hashlib
import re
from collections.abc import Sequence
from dataclasses import dataclass, field
from typing import Protocol
from uuid import UUID


@dataclass(frozen=True)
class Principal:
    """Who is calling, from the checked token."""

    user_id: UUID
    # ADMIN, TRAINER, LEARNER
    roles: frozenset[str]
    # passed on to P3 and never logged
    token: str = field(repr=False)


@dataclass(frozen=True)
class AccessScope:
    """What the caller may see."""

    tenant_id: str
    is_admin: bool
    is_trainer: bool
    # every course they take or teach
    course_ids: frozenset[int]
    # only the ones they teach, for trainer-only documents
    taught_course_ids: frozenset[int]


@dataclass(frozen=True)
class TextBlock:
    """Goes from extraction to chunking."""

    text: str
    page: int | None
    section: str | None


@dataclass(frozen=True)
class Chunk:
    """Goes from chunking to storage."""

    id: str
    ordinal: int
    page: int | None
    section: str | None
    content: str
    # SHA-256 hex
    content_hash: str
    token_count: int


@dataclass(frozen=True)
class RetrievedChunk:
    """Goes from search to the answer."""

    chunk_id: str
    content: str
    source_name: str
    page: int | None
    section: str | None
    # smaller is a closer match
    distance: float


@dataclass(frozen=True)
class LlmResult:
    text: str
    # None when the provider doesn't report them
    input_tokens: int | None
    output_tokens: int | None


class Embedder(Protocol):
    @property
    def model(self) -> str: ...

    @property
    def model_version(self) -> str: ...

    def embed_documents(self, texts: Sequence[str]) -> list[list[float]]: ...

    def embed_query(self, text: str) -> list[float]: ...


class LlmClient(Protocol):
    def complete(self, system: str, user: str) -> LlmResult: ...


# Fakes for tests, so tests never call a paid API


class FakeEmbedder:
    """Counts hashed words, so texts that share words come out close together."""

    model = "fake-embedder"
    model_version = "1"

    def __init__(self, dimensions: int = 256) -> None:
        self._dimensions = dimensions

    def embed_documents(self, texts: Sequence[str]) -> list[list[float]]:
        return [self.embed_query(text) for text in texts]

    def embed_query(self, text: str) -> list[float]:
        vector = [0.0] * self._dimensions
        for word in re.findall(r"\w+", text.lower()):
            digest = hashlib.sha256(word.encode()).digest()
            vector[int.from_bytes(digest[:4]) % self._dimensions] += 1.0
        return vector


class FakeLlm:
    """Always gives the same reply. Keeps what it was sent in `calls`."""

    def __init__(self, reply: str = "Fake answer.") -> None:
        self._reply = reply
        self.calls: list[tuple[str, str]] = []

    def complete(self, system: str, user: str) -> LlmResult:
        self.calls.append((system, user))
        sent = len(f"{system} {user}".split())
        return LlmResult(self._reply, input_tokens=sent, output_tokens=len(self._reply.split()))
