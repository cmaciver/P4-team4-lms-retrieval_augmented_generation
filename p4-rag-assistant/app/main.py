from fastapi import FastAPI

from app.api.v1 import health
from app.core.config import Settings, get_settings
from app.core.errors import ErrorResponse, add_error_handling
from app.core.logging import configure_logging
from app.core.security import P3TokenVerifier


def create_app(settings: Settings | None = None) -> FastAPI:
    settings = settings or get_settings()
    configure_logging(settings.log_level, settings.app_env)
    show_docs = settings.app_env != "production"

    app = FastAPI(
        title="LMS Knowledge Assistant",
        version="0.1.0",
        docs_url="/docs" if show_docs else None,
        redoc_url=None,
        openapi_url="/openapi.json" if show_docs else None,
        # documents our error shape in place of FastAPI's 422
        responses={"default": {"model": ErrorResponse, "description": "Error"}},
    )
    app.state.settings = settings
    app.state.token_verifier = P3TokenVerifier(
        secret=settings.jwt_secret.get_secret_value(),
        issuer=settings.p3_issuer,
        audience=settings.p3_audience,
    )
    add_error_handling(app)
    app.include_router(health.router)
    return app


app = create_app()
