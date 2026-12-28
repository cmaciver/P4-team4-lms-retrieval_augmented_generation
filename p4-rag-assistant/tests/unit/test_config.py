from pathlib import Path

import pytest
from pydantic import ValidationError

from app.core.config import PROJECT_ROOT, Settings
from app.main import create_app

SECRET = "another-test-secret-of-32-bytes-or-more"


@pytest.fixture(autouse=True)
def clean_environment(monkeypatch: pytest.MonkeyPatch) -> None:
    for name in Settings.model_fields:
        monkeypatch.delenv(name.upper(), raising=False)
    monkeypatch.setenv("JWT_SECRET", SECRET)


def test_reads_env_file_and_ignores_other_lines(tmp_path: Path) -> None:
    env_file = tmp_path / ".env"
    env_file.write_text("TOP_K=8\nLLM_MODEL=\nSOMETHING_ELSE=1\n", encoding="utf-8")

    settings = Settings(_env_file=env_file)

    assert settings.top_k == 8
    assert settings.llm_model is None


def test_environment_wins_over_env_file(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> None:
    env_file = tmp_path / ".env"
    env_file.write_text("TOP_K=8\n", encoding="utf-8")
    monkeypatch.setenv("TOP_K", "3")

    assert Settings(_env_file=env_file).top_k == 3


def test_env_example_loads_and_covers_every_setting() -> None:
    example = PROJECT_ROOT / ".env.example"
    lines = example.read_text(encoding="utf-8").splitlines()
    names = {line.split("=")[0].lower() for line in lines if "=" in line and line[0] != "#"}

    Settings(_env_file=example)
    assert set(Settings.model_fields) <= names


def test_env_example_has_no_secret(monkeypatch: pytest.MonkeyPatch) -> None:
    monkeypatch.delenv("JWT_SECRET")

    with pytest.raises(ValidationError, match="jwt_secret"):
        Settings(_env_file=PROJECT_ROOT / ".env.example")


@pytest.mark.parametrize("secret", [None, "", "x" * 31])
def test_app_does_not_start_without_a_strong_secret(
    secret: str | None, monkeypatch: pytest.MonkeyPatch
) -> None:
    monkeypatch.setenv("DATABASE_URL", "postgresql://app:db-password@localhost/x")
    monkeypatch.delenv("JWT_SECRET")
    if secret is not None:
        monkeypatch.setenv("JWT_SECRET", secret)

    with pytest.raises(ValidationError, match="jwt_secret") as error:
        create_app(Settings(_env_file=None))
    assert "db-password" not in str(error.value)
    assert "x" * 31 not in str(error.value)


def test_database_password_is_hidden() -> None:
    settings = Settings(_env_file=PROJECT_ROOT / ".env.example")

    assert "change-me" not in repr(settings)
    assert SECRET not in repr(settings)


def test_overlap_must_be_smaller_than_chunk(monkeypatch: pytest.MonkeyPatch) -> None:
    monkeypatch.setenv("CHUNK_SIZE", "100")
    monkeypatch.setenv("CHUNK_OVERLAP", "100")

    with pytest.raises(ValidationError, match="CHUNK_OVERLAP"):
        Settings(_env_file=None)
