"""Turns text into vectors with any OpenAI-compatible provider."""

from collections.abc import Sequence

from openai import OpenAI, OpenAIError

from app.core.config import Settings
from app.core.errors import ProviderUnavailableError


class OpenAICompatibleEmbedder:
    def __init__(self, settings: Settings, client: OpenAI | None = None) -> None:
        if not (
            settings.embedding_base_url and settings.embedding_api_key and settings.embedding_model
        ):
            raise ProviderUnavailableError("Embedding provider configuration is incomplete")

        self.model = settings.embedding_model
        self.model_version = settings.embedding_model_version
        self._batch_size = settings.embedding_batch_size
        self._max_retries = settings.embedding_max_retries
        self._length: int | None = None
        self._client = client or OpenAI(
            base_url=settings.embedding_base_url,
            api_key=settings.embedding_api_key.get_secret_value(),
            timeout=settings.embedding_timeout_seconds,
        )

    def embed_documents(self, texts: Sequence[str]) -> list[list[float]]:
        client = self._client.with_options(max_retries=self._max_retries)
        vectors: list[list[float]] = []
        for start in range(0, len(texts), self._batch_size):
            vectors += self._embed(client, list(texts[start : start + self._batch_size]))
        return vectors

    def embed_query(self, text: str) -> list[float]:
        # someone is waiting for the answer, so fail fast
        return self._embed(self._client.with_options(max_retries=0), [text])[0]

    def _embed(self, client: OpenAI, batch: list[str]) -> list[list[float]]:
        try:
            response = client.embeddings.create(
                model=self.model, input=batch, encoding_format="float"
            )
        except OpenAIError:
            # the original error can repeat the text that was sent
            raise ProviderUnavailableError("Embedding request failed") from None

        vectors = [item.embedding for item in sorted(response.data, key=lambda item: item.index)]
        if len(vectors) != len(batch):
            raise ProviderUnavailableError(
                "Embedding provider returned the wrong number of vectors"
            )
        for vector in vectors:
            if self._length is None:
                self._length = len(vector)
            if not vector or len(vector) != self._length:
                raise ProviderUnavailableError("Embedding vectors have different lengths")
        return vectors
