"""Settings from environment variables and the project's .env file."""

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
        # other modules may keep their own lines in .env
        extra="ignore",
    )

    app_env: Literal["local", "dev", "qa", "staging", "production"] = "local"
    log_level: Literal["DEBUG", "INFO", "WARNING", "ERROR", "CRITICAL"] = "INFO"

    # secret because the URL holds the password
    database_url: SecretStr | None = None
    vector_backend: str = "pgvector"

    llm_provider: str | None = None
    llm_model: str | None = None
    embedding_model: str | None = None

    # P3 is one organisation, so every user and document gets this tenant
    tenant_id: str = "lms"

    p3_base_url: str | None = None
    p3_audience: str = "p4-rag-api"

    top_k: int = Field(default=5, ge=1, le=50)
    chunk_size: int = Field(default=900, ge=1)
    chunk_overlap: int = Field(default=150, ge=0)

    @model_validator(mode="after")
    def check_overlap(self) -> Self:
        if self.chunk_overlap >= self.chunk_size:
            raise ValueError("CHUNK_OVERLAP must be smaller than CHUNK_SIZE")
        return self


@lru_cache
def get_settings() -> Settings:
    return Settings()
