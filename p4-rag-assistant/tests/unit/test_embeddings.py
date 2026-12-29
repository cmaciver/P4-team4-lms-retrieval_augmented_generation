from types import SimpleNamespace
from typing import Any
from unittest.mock import MagicMock

import pytest
from openai import OpenAIError

from app.core.config import Settings
from app.core.errors import ProviderUnavailableError
from app.services.embeddings import OpenAICompatibleEmbedder

SETTINGS = Settings(
    _env_file=None,
    jwt_secret="a-test-secret-that-is-at-least-32-bytes",
    embedding_base_url="http://provider.test/v1",
    embedding_api_key="test-key",
    embedding_model="test-model",
    embedding_batch_size=2,
)


def reply(*vectors: list[float]) -> SimpleNamespace:
    items = [SimpleNamespace(index=i, embedding=v) for i, v in enumerate(vectors)]
    # reversed, to check that the order comes from the index
    return SimpleNamespace(data=items[::-1])


def make(*replies: Any) -> tuple[OpenAICompatibleEmbedder, MagicMock]:
    client = MagicMock()
    client.with_options.return_value = client
    client.embeddings.create.side_effect = replies
    return OpenAICompatibleEmbedder(SETTINGS, client), client


def test_batches_keep_order_and_retry() -> None:
    embedder, client = make(reply([1.0], [2.0]), reply([3.0]))
    assert embedder.embed_documents(["a", "b", "c"]) == [[1.0], [2.0], [3.0]]
    assert client.embeddings.create.call_count == 2
    client.with_options.assert_called_once_with(max_retries=3)


def test_query_is_not_retried() -> None:
    embedder, client = make(reply([1.0]))
    assert embedder.embed_query("a") == [1.0]
    client.with_options.assert_called_once_with(max_retries=0)


@pytest.mark.parametrize(
    "bad",
    [reply([1.0, 2.0], [1.0]), reply([1.0]), reply([], []), OpenAIError("boom")],
)
def test_bad_replies_are_refused(bad: Any) -> None:
    embedder, _ = make(bad)
    with pytest.raises(ProviderUnavailableError):
        embedder.embed_documents(["a", "b"])


def test_missing_settings_are_refused() -> None:
    settings = SETTINGS.model_copy(update={"embedding_api_key": None})
    with pytest.raises(ProviderUnavailableError):
        OpenAICompatibleEmbedder(settings)
