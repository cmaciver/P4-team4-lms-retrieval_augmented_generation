"""Unit tests for citation validation and abstention."""

import pytest

from app.contracts import RetrievedChunk
from app.services.citations import CitationResult, validate_citations
from app.services.prompts import ABSTENTION_MESSAGE


def make_chunk(
    chunk_id: str = "source-1",
    content: str = "Spring supports dependency injection.",
    source_name: str = "Spring Guide",
    page: int | None = 1,
    section: str | None = "Dependency Injection",
) -> RetrievedChunk:
    return RetrievedChunk(
        chunk_id=chunk_id,
        content=content,
        source_name=source_name,
        page=page,
        section=section,
        distance=0.1,
    )


def assert_abstention(result: CitationResult) -> None:
    assert result.answer == ABSTENTION_MESSAGE
    assert result.sources == []
    assert result.grounded is False


def test_valid_citation() -> None:
    chunk = make_chunk()

    answer = (
        "Spring supports dependency injection. "
        "[chunk_id=source-1]"
    )

    result = validate_citations(answer, [chunk])

    assert result.answer == answer
    assert result.grounded is True
    assert len(result.sources) == 1
    assert result.sources[0].chunk_id == chunk.chunk_id


def test_source_metadata_is_resolved_server_side() -> None:
    chunk = make_chunk(
        source_name="Approved Spring Documentation",
        page=12,
        section="Bean Management",
    )

    result = validate_citations(
        "Spring supports dependency injection. [chunk_id=source-1]",
        [chunk],
    )

    source = result.sources[0]

    assert source.document == "Approved Spring Documentation"
    assert source.page == 12
    assert source.section == "Bean Management"
    assert source.chunk_id == "source-1"


def test_invented_citation() -> None:
    result = validate_citations(
        "Spring supports dependency injection. [chunk_id=fake-source]",
        [make_chunk()],
    )

    assert_abstention(result)


def test_missing_citations() -> None:
    result = validate_citations(
        "Spring supports dependency injection.",
        [make_chunk()],
    )

    assert_abstention(result)


def test_mixed_valid_and_invalid_citations() -> None:
    answer = (
        "Spring supports dependency injection. "
        "[chunk_id=source-1] [chunk_id=fake-source]"
    )

    result = validate_citations(answer, [make_chunk()])

    assert result.grounded is True
    assert len(result.sources) == 1
    assert result.sources[0].chunk_id == "source-1"

    assert "[chunk_id=source-1]" in result.answer
    assert "[chunk_id=fake-source]" not in result.answer


def test_no_retrieved_evidence() -> None:
    result = validate_citations(
        "Spring supports dependency injection. [chunk_id=source-1]",
        [],
    )

    assert_abstention(result)


def test_duplicate_citations_are_deduplicated() -> None:
    answer = (
        "Spring supports dependency injection. [chunk_id=source-1] "
        "Spring also manages beans. [chunk_id=source-1]"
    )

    result = validate_citations(answer, [make_chunk()])

    assert result.grounded is True
    assert len(result.sources) == 1
    assert result.sources[0].chunk_id == "source-1"

    assert result.answer.count("[chunk_id=source-1]") == 2


def test_multiple_valid_citations() -> None:
    chunks = [
        make_chunk(chunk_id="source-1"),
        make_chunk(
            chunk_id="source-2",
            content="Spring manages application beans.",
            page=2,
        ),
    ]

    answer = (
        "Spring supports dependency injection. [chunk_id=source-1] "
        "Spring manages application beans. [chunk_id=source-2]"
    )

    result = validate_citations(answer, chunks)

    assert result.grounded is True
    assert len(result.sources) == 2

    assert [source.chunk_id for source in result.sources] == [
        "source-1",
        "source-2",
    ]


def test_sources_follow_citation_order() -> None:
    chunks = [
        make_chunk(chunk_id="source-1"),
        make_chunk(chunk_id="source-2"),
    ]

    answer = (
        "Spring supports dependency injection. "
        "[chunk_id=source-2] [chunk_id=source-1]"
    )

    result = validate_citations(answer, chunks)

    assert [source.chunk_id for source in result.sources] == [
        "source-2",
        "source-1",
    ]


def test_uncited_chunks_are_not_returned() -> None:
    chunks = [
        make_chunk(chunk_id="source-1"),
        make_chunk(chunk_id="source-2"),
    ]

    result = validate_citations(
        "Spring supports dependency injection. [chunk_id=source-1]",
        chunks,
    )

    assert result.grounded is True
    assert len(result.sources) == 1
    assert result.sources[0].chunk_id == "source-1"


def test_citation_outside_supplied_context() -> None:
    included_chunks = [
        make_chunk(chunk_id="included-source"),
    ]

    result = validate_citations(
        "Spring supports dependency injection. [chunk_id=excluded-source]",
        included_chunks,
    )

    assert_abstention(result)


@pytest.mark.parametrize("answer", ["", " ", "\n\t"])
def test_empty_answer(answer: str) -> None:
    result = validate_citations(answer, [make_chunk()])

    assert_abstention(result)


@pytest.mark.parametrize("content", ["", " ", "\n\t"])
def test_empty_evidence_content(content: str) -> None:
    chunk = make_chunk(content=content)

    result = validate_citations(
        "Spring supports dependency injection. [chunk_id=source-1]",
        [chunk],
    )

    assert_abstention(result)


def test_explicit_abstention() -> None:
    result = validate_citations(
        ABSTENTION_MESSAGE,
        [make_chunk()],
    )

    assert_abstention(result)


def test_abstention_with_valid_citation() -> None:
    answer = f"{ABSTENTION_MESSAGE} [chunk_id=source-1]"

    result = validate_citations(answer, [make_chunk()])

    assert_abstention(result)


def test_case_insensitive_abstention() -> None:
    result = validate_citations(
        ABSTENTION_MESSAGE.upper(),
        [make_chunk()],
    )

    assert_abstention(result)


def test_answer_containing_only_citations() -> None:
    result = validate_citations(
        "[chunk_id=source-1]",
        [make_chunk()],
    )

    assert_abstention(result)


def test_optional_source_metadata() -> None:
    chunk = make_chunk(
        page=None,
        section=None,
    )

    result = validate_citations(
        "Spring supports dependency injection. [chunk_id=source-1]",
        [chunk],
    )

    assert result.grounded is True
    assert len(result.sources) == 1
    assert result.sources[0].page is None
    assert result.sources[0].section is None


@pytest.mark.parametrize(
    "citation",
    [
        "[chunk_id=]",
        "[chunk_id=source-1",
        "chunk_id=source-1]",
        "[source-1]",
        "[chunk_id=SOURCE-1]",
    ],
)
def test_malformed_or_unrecognized_citations(citation: str) -> None:
    result = validate_citations(
        f"Spring supports dependency injection. {citation}",
        [make_chunk()],
    )

    assert_abstention(result)


def test_llm_grounded_claim_is_not_trusted() -> None:
    answer = (
        "Spring supports dependency injection. "
        "grounded=true"
    )

    result = validate_citations(answer, [make_chunk()])

    assert_abstention(result)
