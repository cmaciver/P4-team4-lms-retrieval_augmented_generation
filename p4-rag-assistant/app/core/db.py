"""Database sessions for the API and the worker."""

from collections.abc import Iterator
from functools import lru_cache
from typing import Annotated

from fastapi import Depends
from sqlalchemy import create_engine
from sqlalchemy.orm import Session, sessionmaker

from app.core.config import get_settings


def create_session_factory(database_url: str) -> sessionmaker[Session]:
    engine = create_engine(
        database_url,
        # replaces connections that dropped while idle
        pool_pre_ping=True,
        # keeps questions and document text out of SQLAlchemy's error messages
        hide_parameters=True,
    )
    return sessionmaker(engine)


@lru_cache
def get_session_factory() -> sessionmaker[Session]:
    """One per process, so everything shares the same pool of connections."""
    url = get_settings().database_url
    if url is None:
        raise RuntimeError("Set DATABASE_URL")
    return create_session_factory(url.get_secret_value())


def get_session() -> Iterator[Session]:
    """One session per request. Nothing is saved unless the code using it commits."""
    with get_session_factory()() as session:
        yield session


DbSession = Annotated[Session, Depends(get_session)]
