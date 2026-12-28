from collections.abc import Iterator
from uuid import uuid4

import pytest
from fastapi import FastAPI
from fastapi.testclient import TestClient
from pydantic import SecretStr
from sqlalchemy import func, select, text
from sqlalchemy.exc import DBAPIError
from sqlalchemy.orm import Session, sessionmaker

from app.core import db
from app.core.config import Settings
from app.core.db import DbSession, get_session_factory
from app.models import AuditEvent


@pytest.fixture(autouse=True)
def fresh_factory() -> Iterator[None]:
    get_session_factory.cache_clear()
    yield
    get_session_factory.cache_clear()


def new_event() -> AuditEvent:
    return AuditEvent(action="TEST", resource_type="test", outcome="SUCCESS")


def test_tests_use_a_separate_database(db_session: Session) -> None:
    configured = Settings().database_url
    assert configured is not None
    current = db_session.scalar(text("SELECT current_database()"))
    assert current == configured.get_secret_value().rsplit("/", 1)[1] + "_test"


@pytest.mark.parametrize("run", [1, 2])
def test_starts_empty_even_after_a_commit(session_factory: sessionmaker[Session], run: int) -> None:
    with session_factory.begin() as session:
        assert session.scalar(select(func.count()).select_from(AuditEvent)) == 0
        session.add(new_event())


def test_request_session_saves_only_what_is_committed(
    session_factory: sessionmaker[Session], monkeypatch: pytest.MonkeyPatch
) -> None:
    monkeypatch.setattr(db, "get_session_factory", lambda: session_factory)
    app = FastAPI()

    @app.post("/events")
    def add_event(session: DbSession, commit: bool) -> None:
        session.add(new_event())
        session.flush()
        if commit:
            session.commit()

    client = TestClient(app)
    for commit, expected in ((False, 0), (True, 1)):
        assert client.post("/events", params={"commit": commit}).status_code == 200
        with session_factory() as session:
            assert session.scalar(select(func.count()).select_from(AuditEvent)) == expected


def test_factory_is_shared_and_uses_the_settings(
    test_database_url: str, monkeypatch: pytest.MonkeyPatch
) -> None:
    settings = Settings(database_url=SecretStr(test_database_url))
    monkeypatch.setattr(db, "get_settings", lambda: settings)

    factory = get_session_factory()

    assert get_session_factory() is factory
    with factory() as session:
        assert session.scalar(text("SELECT 1")) == 1
    factory.kw["bind"].dispose()


def test_missing_url_gives_a_clear_error(monkeypatch: pytest.MonkeyPatch) -> None:
    settings = Settings().model_copy(update={"database_url": None})
    monkeypatch.setattr(db, "get_settings", lambda: settings)

    with pytest.raises(RuntimeError, match="DATABASE_URL"):
        get_session_factory()


def test_errors_leave_out_the_values(db_session: Session) -> None:
    private = f"private question {uuid4()}"
    with pytest.raises(DBAPIError) as caught:
        db_session.execute(text("SELECT :value FROM missing_table"), {"value": private})
    assert private not in str(caught.value)
