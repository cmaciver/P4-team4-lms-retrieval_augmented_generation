import math
from uuid import uuid4

from app.contracts import Embedder, FakeEmbedder, FakeLlm, LlmClient, LlmResult, Principal


def distance(left: list[float], right: list[float]) -> float:
    dot = sum(a * b for a, b in zip(left, right, strict=True))
    return 1 - dot / (math.hypot(*left) * math.hypot(*right))


def test_fake_embedder_puts_similar_texts_closer() -> None:
    embedder: Embedder = FakeEmbedder()
    query = embedder.embed_query("java prerequisites")
    java, leave = embedder.embed_documents(["Prerequisites for Java.", "How to request leave."])

    assert distance(query, java) < distance(query, leave)
    assert embedder.embed_query("java prerequisites") == query


def test_fake_embedder_size_can_match_the_database() -> None:
    assert len(FakeEmbedder(dimensions=1536).embed_query("java")) == 1536


def test_fake_llm_keeps_what_it_was_sent() -> None:
    fake = FakeLlm("Basic programming.")
    llm: LlmClient = fake

    assert llm.complete("Use the evidence", "What is needed?") == LlmResult(
        "Basic programming.", input_tokens=6, output_tokens=2
    )
    assert fake.calls == [("Use the evidence", "What is needed?")]


def test_token_is_not_in_repr() -> None:
    assert "secret-token" not in repr(Principal(uuid4(), frozenset({"LEARNER"}), "secret-token"))
