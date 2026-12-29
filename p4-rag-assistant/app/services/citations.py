"""Validate generated citations against supplied evidence."""

import re
from collections.abc import Sequence
from dataclasses import dataclass

from app.contracts import RetrievedChunk
from app.schemas.ask import SourceCitation
from app.services.prompts import ABSTENTION_MESSAGE

CITATION_PATTERN = re.compile(r"\[chunk_id=([^\[\]\r\n]+)\]")


@dataclass(frozen=True)
class CitationResult:
    answer: str
    sources: list[SourceCitation]
    grounded: bool


def _abstain() -> CitationResult:
    """Return the standard insufficient-evidence response."""

    return CitationResult(
        answer=ABSTENTION_MESSAGE,
        sources=[],
        grounded=False,
    )


def validate_citations(
    answer: str,
    chunks: Sequence[RetrievedChunk],
) -> CitationResult:
    """Validate citations and resolve trusted source metadata."""

    if not chunks or not answer.strip():
        return _abstain()

    if ABSTENTION_MESSAGE.casefold() in answer.casefold():
        return _abstain()

    chunks_by_id = {
        chunk.chunk_id: chunk
        for chunk in chunks
        if chunk.content.strip()
    }

    cited_ids = CITATION_PATTERN.findall(answer)

    if not cited_ids:
        return _abstain()

    sources: list[SourceCitation] = []
    seen_ids: set[str] = set()

    for chunk_id in cited_ids:
        chunk = chunks_by_id.get(chunk_id)

        if chunk is None or chunk_id in seen_ids:
            continue

        sources.append(
            SourceCitation(
                document=chunk.source_name,
                page=chunk.page,
                section=chunk.section,
                chunk_id=chunk.chunk_id,
            )
        )

        seen_ids.add(chunk_id)

    if not sources:
        return _abstain()

    def remove_invalid_citation(match: re.Match[str]) -> str:
        chunk_id = match.group(1)

        if chunk_id not in chunks_by_id:
            return ""

        return match.group(0)

    cleaned_answer = CITATION_PATTERN.sub(
        remove_invalid_citation,
        answer,
    ).strip()

    # An answer containing only citation markers is not useful.
    answer_without_citations = CITATION_PATTERN.sub(
        "",
        cleaned_answer,
    ).strip()

    if not answer_without_citations:
        return _abstain()

    return CitationResult(
        answer=cleaned_answer,
        sources=sources,
        grounded=True,
    )
