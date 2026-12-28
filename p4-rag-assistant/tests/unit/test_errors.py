from collections.abc import Callable
from typing import Any

import pytest
from fastapi import HTTPException
from fastapi.testclient import TestClient
from pydantic import BaseModel

from app.core import errors as e
from app.core.config import Settings
from app.main import create_app
from app.schemas.ask import AskRequest

FAILURES: dict[str, Callable[[], Exception]] = {
    "bad-request": lambda: HTTPException(400, "Pick a course first"),
    "token": lambda: e.InvalidTokenError("private detail"),
    "denied": lambda: e.AccessDeniedError("private detail"),
    "missing": lambda: e.NotFoundError("private detail"),
    "too-big": lambda: e.FileTooLargeError("private detail"),
    "wrong-type": lambda: e.UnsupportedFileError("private detail"),
    "rate-limit": lambda: HTTPException(429, headers={"Retry-After": "60"}),
    "provider": lambda: e.ProviderUnavailableError("private detail"),
    "unmapped": lambda: e.RagError("private detail"),
    "http-500": lambda: HTTPException(500, "private detail"),
    "crash": lambda: RuntimeError("private detail"),
}


class Reply(BaseModel):
    number: int


@pytest.fixture
def client() -> TestClient:
    app = create_app(Settings(_env_file=None, app_env="local"))

    @app.get("/fail/{name}")
    def fail(name: str) -> None:
        raise FAILURES[name]()

    @app.post("/ask")
    def ask(body: AskRequest) -> str:
        return "ok"

    @app.get("/bad-reply", response_model=Reply)
    def bad_reply() -> Any:
        return {"number": "private detail"}

    return TestClient(app)


@pytest.mark.parametrize(
    ("name", "status", "code"),
    [
        ("bad-request", 400, "BAD_REQUEST"),
        ("token", 401, "UNAUTHENTICATED"),
        ("denied", 403, "FORBIDDEN"),
        ("missing", 404, "NOT_FOUND"),
        ("too-big", 413, "FILE_TOO_LARGE"),
        ("wrong-type", 415, "UNSUPPORTED_FILE"),
        ("rate-limit", 429, "RATE_LIMITED"),
        ("provider", 503, "PROVIDER_UNAVAILABLE"),
        ("unmapped", 500, "INTERNAL_ERROR"),
        ("http-500", 500, "INTERNAL_ERROR"),
        ("crash", 500, "INTERNAL_ERROR"),
    ],
)
def test_each_status_has_the_same_shape(
    client: TestClient, name: str, status: int, code: str
) -> None:
    response = client.get(f"/fail/{name}")

    assert response.status_code == status
    body = response.json()
    assert set(body) == {"message", "fieldErrors", "code", "requestId"}
    assert body["code"] == code
    assert body["message"]
    assert body["fieldErrors"] == []
    assert body["requestId"] == response.headers["X-Request-ID"]
    assert "private detail" not in response.text


def test_crash_says_nothing_about_the_cause(client: TestClient) -> None:
    body = client.get("/fail/crash").json()

    body.pop("requestId")
    assert body == {"message": "Something went wrong", "fieldErrors": [], "code": "INTERNAL_ERROR"}


def test_reply_that_breaks_its_own_schema_is_a_plain_500(client: TestClient) -> None:
    response = client.get("/bad-reply")

    assert response.status_code == 500
    assert "private detail" not in response.text


def test_our_own_message_and_headers_are_kept(client: TestClient) -> None:
    assert client.get("/fail/bad-request").json()["message"] == "Pick a course first"
    assert client.get("/fail/rate-limit").headers["Retry-After"] == "60"
    assert client.get("/fail/token").headers["WWW-Authenticate"] == "Bearer"


def test_unknown_path_and_method(client: TestClient) -> None:
    unknown = client.get("/nope")
    assert (unknown.status_code, unknown.json()["code"]) == (404, "NOT_FOUND")

    wrong_method = client.delete("/health")
    assert (wrong_method.status_code, wrong_method.json()["code"]) == (405, "METHOD_NOT_ALLOWED")
    assert "GET" in wrong_method.headers["Allow"]


@pytest.mark.parametrize(
    ("body", "fields"),
    [
        ('{"question": "x"}', ["question"]),
        ('{"question": "What is Java?", "course_id": "JAVA"}', ["course_id"]),
        ('{"question": "What is Java?", "tenant_id": "x"}', ["tenant_id"]),
        ('{"question": 1, "course_id": 0}', ["question", "course_id"]),
        ('{"question": ', ["body"]),
        ("[]", ["body"]),
        ("", ["body"]),
    ],
)
def test_bad_input_is_400_and_names_the_fields(
    client: TestClient, body: str, fields: list[str]
) -> None:
    response = client.post("/ask", content=body, headers={"Content-Type": "application/json"})

    assert response.status_code == 400
    assert response.json()["code"] == "VALIDATION_ERROR"
    assert [item["field"] for item in response.json()["fieldErrors"]] == fields
    assert all(item["message"] for item in response.json()["fieldErrors"])


def test_every_response_gets_its_own_request_id(client: TestClient) -> None:
    first, second = client.get("/health"), client.get("/health")

    assert len(first.headers["X-Request-ID"]) == 32
    assert first.headers["X-Request-ID"] != second.headers["X-Request-ID"]


def test_a_caller_cannot_choose_the_request_id(client: TestClient) -> None:
    response = client.get("/health", headers={"X-Request-ID": "chosen"})

    assert response.headers["X-Request-ID"] != "chosen"


def test_docs_describe_our_errors(client: TestClient) -> None:
    paths = client.get("/openapi.json").json()["paths"]

    for operation in (paths["/health"]["get"], paths["/ask"]["post"]):
        assert "422" not in operation["responses"]
        schema = operation["responses"]["default"]["content"]["application/json"]["schema"]
        assert schema == {"$ref": "#/components/schemas/ErrorResponse"}
