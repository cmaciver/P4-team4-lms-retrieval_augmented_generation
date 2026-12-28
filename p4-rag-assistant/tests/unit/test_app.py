from fastapi.testclient import TestClient

from app.core.config import Settings
from app.main import create_app


def client(settings: Settings) -> TestClient:
    return TestClient(create_app(settings))


def test_health_returns_ok() -> None:
    response = client(Settings(_env_file=None, app_env="local")).get("/health")

    assert response.status_code == 200
    assert response.json() == {"status": "ok"}


def test_docs_open_outside_production() -> None:
    local = client(Settings(_env_file=None, app_env="local"))

    assert local.get("/docs").status_code == 200
    assert "/health" in local.get("/openapi.json").json()["paths"]


def test_docs_are_off_in_production() -> None:
    production = client(Settings(_env_file=None, app_env="production"))

    assert production.get("/health").status_code == 200
    assert production.get("/docs").status_code == 404
    assert production.get("/openapi.json").status_code == 404
