"""Manual check against the real provider: python -m scripts.try_embeddings"""

import math

from app.core.config import get_settings
from app.services.embeddings import OpenAICompatibleEmbedder


def cosine(a: list[float], b: list[float]) -> float:
    dot = sum(x * y for x, y in zip(a, b, strict=True))
    return dot / (math.hypot(*a) * math.hypot(*b))


base, related, unrelated = OpenAICompatibleEmbedder(get_settings()).embed_documents(
    [
        "How do I submit my Java assignment?",
        "Where can learners upload their Java homework?",
        "The cafeteria serves soup on Fridays.",
    ]
)
print(f"related:   {cosine(base, related):.3f}")
print(f"unrelated: {cosine(base, unrelated):.3f}")
assert cosine(base, related) > cosine(base, unrelated), "related text should score higher"
