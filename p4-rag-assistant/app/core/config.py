from functools import lru_cache
from pathlib import Path
from typing import Literal, Self

from pydantic import Field, SecretStr, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

PROJECT_ROOT = Path(__file__).resolve().parents[2]


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=PROJECT_ROOT / ".env",
        env_file_encoding="utf-8",
        env_ignore_empty=True,
        extra="ignore",
        hide_input_in_errors=True,
    )

    # Application
    app_env: Literal[
        "local", "dev", "qa", "staging", "production"
    ] = "local"
    log_level: Literal[
        "DEBUG", "INFO", "WARNING", "ERROR", "CRITICAL"
    ] = "INFO"

    # Database
    database_url: SecretStr | None = None
    vector_backend: str = "pgvector"

    # LLM configuration
    llm_provider: str | None = None
    llm_base_url: str | None = None
    llm_api_key: SecretStr | None = None
    llm_model: str | None = None
    llm_timeout_seconds: float = Field(
        default=12.0,
        gt=0,
        le=12.0,
    )

    # Embedding configuration
    embedding_base_url: str | None = None
    embedding_api_key: SecretStr | None = None
    embedding_model: str | None = None
    # change this when the provider updates the model behind the same name
    embedding_model_version: str = "1"
    embedding_timeout_seconds: float = Field(default=10.0, gt=0)
    embedding_batch_size: int = Field(default=64, ge=1, le=2048)
    # retries while indexing; questions are never retried
    embedding_max_retries: int = Field(default=3, ge=0)

    # P3 integration
    tenant_id: str = "lms"
    p3_base_url: str | None = None
    p3_issuer: str = "p3-lms"
    p3_audience: str = "p4-rag-api"
    jwt_secret: SecretStr = Field(min_length=32)

    # Retrieval and chunking
    top_k: int = Field(default=5, ge=1, le=50)
    chunk_size: int = Field(default=900, ge=1)
    chunk_overlap: int = Field(default=150, ge=0)

    @model_validator(mode="after")
    def check_overlap(self) -> Self:
        if self.chunk_overlap >= self.chunk_size:
            raise ValueError(
                "CHUNK_OVERLAP must be smaller than CHUNK_SIZE"
            )
        return self


@lru_cache
def get_settings() -> Settings:
    return Settings()
