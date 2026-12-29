"""LangChain client for OpenAI-compatible LLM providers."""

from langchain_core.messages import HumanMessage, SystemMessage
from langchain_openai import ChatOpenAI
from openai import OpenAIError

from app.contracts import LlmResult
from app.core.config import Settings
from app.core.errors import ProviderUnavailableError


class LangChainLlmClient:
    """Connects the RAG service to an OpenAI-compatible provider."""

    def __init__(self, settings: Settings) -> None:
        if (
            not settings.llm_base_url
            or not settings.llm_api_key
            or not settings.llm_model
        ):
            raise ProviderUnavailableError(
                "LLM provider configuration is incomplete"
            )

        self._client = ChatOpenAI(
            model=settings.llm_model,
            base_url=settings.llm_base_url,
            api_key=settings.llm_api_key,
            temperature=0,
            timeout=settings.llm_timeout_seconds,
            max_retries=0,
        )

    def complete(self, system: str, user: str) -> LlmResult:
        """Generate an answer and return its token usage."""

        messages = [
            SystemMessage(content=system),
            HumanMessage(content=user),
        ]

        try:
            response = self._client.invoke(messages)
        except OpenAIError:
            raise ProviderUnavailableError(
                "LLM provider request failed"
            ) from None

        if not isinstance(response.content, str):
            raise ProviderUnavailableError(
                "LLM provider returned an unsupported response"
            )

        usage = response.usage_metadata

        return LlmResult(
            text=response.content,
            input_tokens=usage["input_tokens"] if usage else None,
            output_tokens=usage["output_tokens"] if usage else None,
        )
