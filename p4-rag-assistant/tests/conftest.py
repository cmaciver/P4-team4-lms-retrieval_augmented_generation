import os
import subprocess
import sys
from collections.abc import Iterator

# app.main builds the app on import, and the app needs a secret
os.environ["JWT_SECRET"] = "test-secret-that-is-at-least-32-bytes"

import pytest
from sqlalchemy import create_engine, make_url, text
from sqlalchemy.exc import OperationalError
from sqlalchemy.orm import Session, sessionmaker

from app.core.config import PROJECT_ROOT, Settings
from app.core.db import create_session_factory
from app.models import Base


@pytest.fixture(scope="session")
def test_database_url() -> str:
    """Rebuilds a separate database from the migrations. The development one is never used."""
    configured = Settings().database_url
    if configured is None:
        pytest.fail("These tests need a database. Set DATABASE_URL in .env")
    url = make_url(configured.get_secret_value())
    # always a new name, so this can't be the development database
    name = f"{url.database}_test"

    # "postgres" is a built-in database, used here only to create ours
    server = create_engine(url.set(database="postgres"), isolation_level="AUTOCOMMIT")
    try:
        with server.connect() as connection:
            connection.execute(text(f'DROP DATABASE IF EXISTS "{name}" WITH (FORCE)'))
            connection.execute(text(f'CREATE DATABASE "{name}"'))
    except OperationalError:
        pytest.fail("Can't reach the database. Start it with: docker compose up -d", pytrace=False)
    finally:
        server.dispose()

    test_url = url.set(database=name).render_as_string(hide_password=False)
    migrated = run_alembic(test_url, "upgrade", "head")
    assert migrated.returncode == 0, migrated.stderr
    return test_url


@pytest.fixture(scope="session")
def migrated_factory(test_database_url: str) -> Iterator[sessionmaker[Session]]:
    factory = create_session_factory(test_database_url)
    yield factory
    factory.kw["bind"].dispose()


@pytest.fixture
def session_factory(migrated_factory: sessionmaker[Session]) -> Iterator[sessionmaker[Session]]:
    """For tests that need several sessions. Real commits work, and every table is emptied after."""
    yield migrated_factory
    tables = ", ".join(Base.metadata.tables)
    with migrated_factory.begin() as session:
        session.execute(text(f"TRUNCATE {tables} RESTART IDENTITY CASCADE"))


@pytest.fixture
def db_session(session_factory: sessionmaker[Session]) -> Iterator[Session]:
    with session_factory() as session:
        yield session


def run_alembic(database_url: str, *args: str) -> subprocess.CompletedProcess[str]:
    # its own process, because migrations/env.py changes the logging setup
    return subprocess.run(
        [sys.executable, "-m", "alembic", *args],
        cwd=PROJECT_ROOT,
        env={**os.environ, "DATABASE_URL": database_url},
        capture_output=True,
        text=True,
        timeout=60,
    )


@pytest.fixture(scope="session")
def alembic_check(test_database_url: str) -> subprocess.CompletedProcess[str]:
    return run_alembic(test_database_url, "check")
