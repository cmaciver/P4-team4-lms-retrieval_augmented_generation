import hashlib
from uuid import UUID

from app.contracts import Chunk, TextBlock
from app.services.chunking import chunk

FIRST = UUID("1a2b3c4d-0000-4000-8000-000000000001")
SECOND = UUID("9f8e7d6c-0000-4000-8000-000000000002")


def run(
    blocks: list[TextBlock],
    name: str = "Java Guide.pdf",
    document_id: UUID = FIRST,
    version: int = 3,
) -> list[Chunk]:
    return chunk(
        blocks,
        source_name=name,
        document_id=document_id,
        version=version,
        chunk_size=50,
        chunk_overlap=10,
    )


BLOCKS = [
    TextBlock("alpha " * 30, page=4, section="Basics"),
    TextBlock("omega " * 30, page=5, section=None),
]


def test_same_input_gives_same_chunks() -> None:
    assert run(BLOCKS) == run(BLOCKS)


def test_id_format() -> None:
    assert run([TextBlock("hello", 4, None)])[0].id == "java-guide-1a2b3c4d-v3-p004-c01"
    assert run([TextBlock("hello", None, None)])[0].id == "java-guide-1a2b3c4d-v3-p000-c01"


def test_chunks_stay_on_their_page_and_section() -> None:
    chunks = run(BLOCKS)
    assert [item.ordinal for item in chunks] == list(range(1, len(chunks) + 1))
    for item in chunks:
        assert len(item.content) <= 50
        expected = ("alpha", 4, "Basics") if item.page == 4 else ("omega", 5, None)
        assert (set(item.content.split()), item.page, item.section) == (
            {expected[0]},
            expected[1],
            expected[2],
        )


def test_hash_and_token_count() -> None:
    item = run([TextBlock("two words", 1, None)])[0]
    assert item.content_hash == hashlib.sha256(b"two words").hexdigest()
    assert item.token_count == 2


def test_same_file_name_does_not_clash() -> None:
    first = {item.id for item in run(BLOCKS)}
    second = {item.id for item in run(BLOCKS, document_id=SECOND)}
    assert first.isdisjoint(second)


def test_blank_text_and_odd_names() -> None:
    assert run([TextBlock("  \n ", 1, None)]) == []
    assert run([TextBlock("x", 1, None)], name="???.txt")[0].id.startswith("document-")
    assert len(run([TextBlock("x", 1, None)], name="a" * 500 + ".md")[0].id) < 200
