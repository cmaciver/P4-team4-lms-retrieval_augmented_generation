"""Cuts extracted text into overlapping chunks with stable ids."""

import hashlib
import re
from collections.abc import Sequence
from pathlib import PurePath
from uuid import UUID

from langchain_text_splitters import RecursiveCharacterTextSplitter

from app.contracts import Chunk, TextBlock

# keeps ids well inside the database's 200 characters
MAX_NAME_LENGTH = 60


def chunk(
    blocks: Sequence[TextBlock],
    *,
    source_name: str,
    document_id: UUID,
    version: int,
    chunk_size: int,
    chunk_overlap: int,
) -> list[Chunk]:
    """Splits each block on its own, so no chunk crosses a page or section.

    Sizes are in characters. Ordinals count across the whole document.
    """
    splitter = RecursiveCharacterTextSplitter(chunk_size=chunk_size, chunk_overlap=chunk_overlap)
    prefix = f"{_short_name(source_name)}-{document_id.hex[:8]}-v{version}"
    pieces = ((block, text) for block in blocks for text in splitter.split_text(block.text))
    return [
        Chunk(
            id=f"{prefix}-p{block.page or 0:03d}-c{ordinal:02d}",
            ordinal=ordinal,
            page=block.page,
            section=block.section,
            content=text,
            content_hash=hashlib.sha256(text.encode()).hexdigest(),
            # a word count, close enough until a model is chosen
            token_count=len(text.split()),
        )
        for ordinal, (block, text) in enumerate(pieces, start=1)
    ]


def _short_name(source_name: str) -> str:
    """'Java Guide.pdf' becomes 'java-guide'."""
    slug = re.sub(r"[^a-z0-9]+", "-", PurePath(source_name).stem.lower())
    return slug[:MAX_NAME_LENGTH].strip("-") or "document"
