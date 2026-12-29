"""Unit tests for the OpenAI-compatible LLM client."""

from unittest.mock import patch

import httpx
import pytest
from langchain_core.messages import AIMessage, HumanMessage, SystemMessage
from openai import APIConnectionError, APITimeoutError, RateLimitError
from pydantic import SecretStr

from app.contracts import LlmClient
from app.core.config import Settings
from app.core.errors import ProviderUnavailableError
from app.services.llm import LangChainLlmClient


@pytest.fixture
def settings() -> Settings:
    return Settings(
        jwt_secret=SecretStr("test-secret-key-with-at-least-32-characters"),
        llm_base_url="https://provider.example.invalid/v1",
        llm_api_key=SecretStr("fake-api-key"),
        llm_model="test-model",
        llm_timeout_seconds=12.0,
    )


def test_client_configuration(settings: Settings) -> None:
    with patch("app.services.llm.ChatOpenAI") as mock_client:
        LangChainLlmClient(settings)

        mock_client.assert_called_once_with(
            model="test-model",
            base_url="https://provider.example.invalid/v1",
            api_key=settings.llm_api_key,
            temperature=0,
            timeout=12.0,
            max_retries=0,
        )


def test_successful_completion(settings: Settings) -> None:
    with patch("app.services.llm.ChatOpenAI") as mock_client:
        mock_client.return_value.invoke.return_value = AIMessage(
            content="Java supports object-oriented programming.",
            usage_metadata={
                "input_tokens": 20,
                "output_tokens": 10,
                "total_tokens": 30,
            },
        )

        client: LlmClient = LangChainLlmClient(settings)

        result = client.complete(
            system="Answer using approved documents only.",
            user="What is Java?",
        )

        assert result.text == "Java supports object-oriented programming."
        assert result.input_tokens == 20
        assert result.output_tokens == 10

        mock_client.return_value.invoke.assert_called_once_with(
            [
                SystemMessage(
                    content="Answer using approved documents only."
                ),
                HumanMessage(content="What is Java?"),
            ]
        )


def test_completion_without_token_usage(settings: Settings) -> None:
    with patch("app.services.llm.ChatOpenAI") as mock_client:
        mock_client.return_value.invoke.return_value = AIMessage(
            content="An answer without token metadata."
        )

        client = LangChainLlmClient(settings)
        result = client.complete("System instructions", "Question")

        assert result.text == "An answer without token metadata."
        assert result.input_tokens is None
        assert result.output_tokens is None


def test_provider_timeout(settings: Settings) -> None:
    request = httpx.Request(
        "POST",
        "https://provider.example.invalid/v1/chat/completions",
    )

    with patch("app.services.llm.ChatOpenAI") as mock_client:
        mock_client.return_value.invoke.side_effect = APITimeoutError(
            request=request
        )

        client = LangChainLlmClient(settings)

        with pytest.raises(ProviderUnavailableError):
            client.complete("System instructions", "Question")

        mock_client.return_value.invoke.assert_called_once()


def test_provider_rate_limit(settings: Settings) -> None:
    request = httpx.Request(
        "POST",
        "https://provider.example.invalid/v1/chat/completions",
    )

    response = httpx.Response(
        status_code=429,
        request=request,
    )

    with patch("app.services.llm.ChatOpenAI") as mock_client:
        mock_client.return_value.invoke.side_effect = RateLimitError(
            message="Rate limit exceeded",
            response=response,
            body=None,
        )

        client = LangChainLlmClient(settings)

        with pytest.raises(ProviderUnavailableError):
            client.complete("System instructions", "Question")

        mock_client.return_value.invoke.assert_called_once()


def test_provider_outage(settings: Settings) -> None:
    request = httpx.Request(
        "POST",
        "https://provider.example.invalid/v1/chat/completions",
    )

    with patch("app.services.llm.ChatOpenAI") as mock_client:
        mock_client.return_value.invoke.side_effect = APIConnectionError(
            request=request
        )

        client = LangChainLlmClient(settings)

        with pytest.raises(ProviderUnavailableError):
            client.complete("System instructions", "Question")


@pytest.mark.parametrize(
    "missing_field",
    ["llm_base_url", "llm_api_key", "llm_model"],
)
def test_missing_configuration(
    settings: Settings,
    missing_field: str,
) -> None:
    incomplete_settings = settings.model_copy(
        update={missing_field: None}
    )

    with (
        patch("app.services.llm.ChatOpenAI") as mock_client,
        pytest.raises(ProviderUnavailableError),
    ):
        LangChainLlmClient(incomplete_settings)

    mock_client.assert_not_called()


def test_unsupported_response(settings: Settings) -> None:
    with patch("app.services.llm.ChatOpenAI") as mock_client:
        mock_client.return_value.invoke.return_value = AIMessage(
            content=[
                {
                    "type": "text",
                    "text": "Unsupported structured response",
                }
            ]
        )

        client = LangChainLlmClient(settings)

        with pytest.raises(ProviderUnavailableError):
            client.complete("System instructions", "Question")


def test_provider_error_is_sanitized(settings: Settings) -> None:
    request = httpx.Request(
        "POST",
        "https://provider.example.invalid/v1/chat/completions",
    )

    with patch("app.services.llm.ChatOpenAI") as mock_client:
        mock_client.return_value.invoke.side_effect = APIConnectionError(
            message="Sensitive provider information",
            request=request,
        )

        client = LangChainLlmClient(settings)

        with pytest.raises(ProviderUnavailableError) as error:
            client.complete("System instructions", "Question")

        assert str(error.value) == "LLM provider request failed"
        assert "Sensitive provider information" not in str(error.value)
        assert error.value.__suppress_context__ is True
