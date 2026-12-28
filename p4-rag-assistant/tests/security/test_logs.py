"""Tokens and question text must never reach the logs."""

import io
import json
import logging
from datetime import UTC, datetime, timedelta
from typing import Any

import jwt
import pytest
from fastapi.testclient import TestClient

from app.core.config import Settings
from app.core.errors import ProviderUnavailableError
from app.core.logging import JsonHandler
from app.core.security import CurrentPrincipal
from app.main import create_app
from app.schemas.ask import AskRequest

QUESTION = "Why did Lena fail the purple walrus exam?"
SECRET = "log-test-signing-secret-of-32-bytes-or-more"
TOKEN = jwt.encode(
    {
        "iss": "p3-lms",
        "aud": ["p4-rag-api"],
        "sub": "3f2a9c1e-0000-4000-8000-000000000042",
        "roles": ["LEARNER"],
        "exp": datetime.now(UTC) + timedelta(hours=1),
    },
    SECRET,
    algorithm="HS256",
)


class Logs:
    """Reads what the app's own log handler wrote, and anything printed past it."""

    def __init__(self, capsys: pytest.CaptureFixture[str]) -> None:
        self._capsys = capsys
        self.written = io.StringIO()

    def read(self) -> tuple[str, list[dict[str, Any]]]:
        written = self.written.getvalue()
        printed = self._capsys.readouterr()
        # json.loads fails here if any line isn't JSON
        lines = [json.loads(line) for line in written.splitlines()]
        return written + printed.out + printed.err, lines


@pytest.fixture
def logs(capsys: pytest.CaptureFixture[str]) -> Logs:
    return Logs(capsys)


@pytest.fixture
def client(logs: Logs) -> TestClient:
    # DEBUG is the setting most likely to leak
    app = create_app(Settings(_env_file=None, log_level="DEBUG", jwt_secret=SECRET))
    [handler] = [item for item in logging.getLogger().handlers if isinstance(item, JsonHandler)]
    handler.setStream(logs.written)

    @app.post("/ask/{outcome}")
    def ask(outcome: str, body: AskRequest, principal: CurrentPrincipal) -> str:
        logging.getLogger("app.test").info("Answering for %s", principal.user_id)
        if outcome == "crash":
            raise RuntimeError(f"failed on {body.question} with {principal.token}")
        if outcome == "chained":
            try:
                raise ValueError(f"{body.question} {principal.token}")
            except ValueError as error:
                raise ProviderUnavailableError(body.question) from error
        return "ok"

    return TestClient(app)


@pytest.mark.parametrize(
    ("outcome", "token", "body", "status"),
    [
        ("answer", TOKEN, {"question": QUESTION}, 200),
        ("answer", TOKEN, {"question": QUESTION, "course_id": "bad"}, 400),
        ("answer", TOKEN, {"question": QUESTION * 200}, 400),
        ("answer", TOKEN, {QUESTION: QUESTION}, 400),
        ("answer", TOKEN + "x", {"question": QUESTION}, 401),
        ("crash", TOKEN, {"question": QUESTION}, 500),
        ("chained", TOKEN, {"question": QUESTION}, 503),
    ],
)
def test_token_and_question_are_not_logged(
    client: TestClient, logs: Logs, outcome: str, token: str, body: dict[str, Any], status: int
) -> None:
    response = client.post(
        f"/ask/{outcome}",
        params={"q": QUESTION, "token": token},
        headers={"Authorization": f"Bearer {token}"},
        json=body,
    )
    assert response.status_code == status

    text, lines = logs.read()
    assert lines[-1]["message"] == "Request finished"
    for secret in ("purple", "walrus", *TOKEN.split(".")):
        assert secret not in text
    assert {line["requestId"] for line in lines} == {response.headers["X-Request-ID"]}


def test_question_in_an_unknown_path_is_not_logged(client: TestClient, logs: Logs) -> None:
    client.get("/purple-walrus")

    text, lines = logs.read()
    assert "walrus" not in text
    assert lines[-1]["route"] == "unmatched"


def test_crash_log_says_where_it_failed(client: TestClient, logs: Logs) -> None:
    client.post(
        "/ask/crash", headers={"Authorization": f"Bearer {TOKEN}"}, json={"question": QUESTION}
    )

    _, lines = logs.read()
    crash = next(line for line in lines if line["level"] == "ERROR")
    assert crash["error"] == "RuntimeError"
    assert "test_logs.py" in crash["stack"][-1]


def test_log_line_fields(client: TestClient, logs: Logs) -> None:
    client.get("/health")

    _, [line] = logs.read()
    assert line.pop("timestamp").endswith("+00:00")
    assert line.pop("durationMs") >= 0
    assert line.pop("requestId")
    assert line == {
        "level": "INFO",
        "service": "p4-rag-assistant",
        "environment": "local",
        "logger": "app.core.errors",
        "message": "Request finished",
        "method": "GET",
        "route": "/health",
        "status": 200,
    }


def test_careless_logging_is_cleaned(client: TestClient, logs: Logs) -> None:
    logger = logging.getLogger("app.test")
    logger.info("Calling P3 with Bearer %s", TOKEN)
    logger.info("Got %s back", TOKEN)
    logger.info("Searching", extra={"question": QUESTION})

    text, lines = logs.read()
    assert len(lines) == 3
    assert "eyJ" not in text
    assert "walrus" not in text


def test_library_debug_logs_and_url_logs_are_off(client: TestClient, logs: Logs) -> None:
    logging.getLogger("openai").debug(QUESTION)
    logging.getLogger("httpx").info(QUESTION)
    logging.getLogger("uvicorn.access").info(QUESTION)

    assert logs.read() == ("", [])
