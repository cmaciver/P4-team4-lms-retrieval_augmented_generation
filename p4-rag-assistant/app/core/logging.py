"""JSON logs that carry the request id and leave out private text."""

import json
import logging
import re
import sys
import traceback
from contextvars import ContextVar
from datetime import UTC, datetime
from types import TracebackType
from typing import Any

SERVICE = "p4-rag-assistant"

# The only `extra` fields that get written. Others are dropped, so a private value can't slip in.
# Never add one that can hold a question, prompt, document text or token.
EXTRA_FIELDS = ("method", "route", "status", "durationMs", "code")

request_id: ContextVar[str | None] = ContextVar("request_id", default=None)

_TOKEN = re.compile(r"\bBearer\s+\S+|\beyJ[\w-]+\.[\w-]+\.[\w-]*", re.IGNORECASE)


class JsonFormatter(logging.Formatter):
    def __init__(self, environment: str) -> None:
        super().__init__()
        self._environment = environment

    def format(self, record: logging.LogRecord) -> str:
        line: dict[str, Any] = {
            "timestamp": datetime.fromtimestamp(record.created, UTC).isoformat(),
            "level": record.levelname,
            "service": SERVICE,
            "environment": self._environment,
            "logger": record.name,
            "requestId": request_id.get(),
            "message": _TOKEN.sub("[token removed]", record.getMessage()),
        }
        for name in EXTRA_FIELDS:
            if hasattr(record, name):
                line[name] = getattr(record, name)
        if record.exc_info and record.exc_info[1]:
            error, trace = record.exc_info[1], record.exc_info[2]
            line["error"] = type(error).__name__
            line["stack"] = _stack(trace)
            if error.__cause__:
                line["cause"] = type(error.__cause__).__name__
        return json.dumps(line, default=str)


def _stack(trace: TracebackType | None) -> list[str]:
    """Where it failed. The error's own message is left out because it can quote user input."""
    return [f"{at.filename}:{at.lineno} {at.name}" for at in traceback.extract_tb(trace)]


class JsonHandler(logging.StreamHandler[Any]):
    """A type of its own, so a second app replaces this handler and no one else's."""


def configure_logging(level: str, environment: str) -> None:
    handler = JsonHandler(sys.stdout)
    handler.setFormatter(JsonFormatter(environment))

    root = logging.getLogger()
    for old in [item for item in root.handlers if isinstance(item, JsonHandler)]:
        root.removeHandler(old)
    root.addHandler(handler)
    # Libraries stay at WARNING. At DEBUG, HTTP and LLM clients log headers and prompts.
    root.setLevel(logging.WARNING)
    logging.getLogger("app").setLevel(level)

    for name in ("uvicorn", "uvicorn.error"):
        server = logging.getLogger(name)
        server.handlers.clear()
        server.propagate = True
    # it logs full URLs, and RequestMiddleware already logs each request
    logging.getLogger("uvicorn.access").disabled = True
