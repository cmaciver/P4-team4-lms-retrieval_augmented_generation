"""One error shape for every failure, and the middleware that adds request ids."""

import logging
import time
import uuid
from http import HTTPStatus
from typing import ClassVar

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import BaseModel
from starlette.datastructures import MutableHeaders
from starlette.exceptions import HTTPException
from starlette.types import ASGIApp, Message, Receive, Scope, Send

from app.core.logging import request_id

logger = logging.getLogger(__name__)

REQUEST_ID_HEADER = "X-Request-ID"


class RagError(Exception):
    """Base for expected failures. Raise one of these and the handler picks the status."""

    code: ClassVar[str] = "INTERNAL_ERROR"


class InvalidTokenError(RagError):
    code = "UNAUTHENTICATED"


class AccessDeniedError(RagError):
    code = "FORBIDDEN"


class NotFoundError(RagError):
    code = "NOT_FOUND"


class FileTooLargeError(RagError):
    code = "FILE_TOO_LARGE"


class UnsupportedFileError(RagError):
    code = "UNSUPPORTED_FILE"


class ProviderUnavailableError(RagError):
    code = "PROVIDER_UNAVAILABLE"


STATUS_BY_ERROR: dict[type[Exception], int] = {
    InvalidTokenError: 401,
    AccessDeniedError: 403,
    NotFoundError: 404,
    FileTooLargeError: 413,
    UnsupportedFileError: 415,
    ProviderUnavailableError: 503,
}

# status -> code and the message people see
DEFAULTS = {
    400: ("BAD_REQUEST", "The request isn't valid"),
    401: (InvalidTokenError.code, "Log in to continue"),
    403: (AccessDeniedError.code, "You don't have access to this"),
    404: (NotFoundError.code, "Not found"),
    405: ("METHOD_NOT_ALLOWED", "This action isn't supported here"),
    413: (FileTooLargeError.code, "The file is too big"),
    415: (UnsupportedFileError.code, "This file type isn't supported"),
    429: ("RATE_LIMITED", "Too many requests, try again in a minute"),
    500: (RagError.code, "Something went wrong"),
    503: (ProviderUnavailableError.code, "The assistant isn't available right now, try again soon"),
}


class FieldError(BaseModel):
    field: str
    message: str


class ErrorResponse(BaseModel):
    message: str
    fieldErrors: list[FieldError] = []
    code: str
    requestId: str | None


def error_response(
    status: int,
    *,
    code: str | None = None,
    message: str | None = None,
    field_errors: list[FieldError] | None = None,
    headers: dict[str, str] | None = None,
) -> JSONResponse:
    default_code, default_message = DEFAULTS.get(status) or DEFAULTS[500 if status >= 500 else 400]
    body = ErrorResponse(
        message=message or default_message,
        fieldErrors=field_errors or [],
        code=code or default_code,
        requestId=request_id.get(),
    )
    all_headers = {"WWW-Authenticate": "Bearer"} if status == 401 else {}
    return JSONResponse(body.model_dump(), status, all_headers | (headers or {}))


async def handle_error(request: Request, error: Exception) -> JSONResponse:
    if isinstance(error, RequestValidationError):
        return error_response(
            400,
            code="VALIDATION_ERROR",
            message="Check the fields and try again",
            field_errors=_field_errors(error),
        )

    if isinstance(error, HTTPException):
        # Our own 4xx texts are written for users. Framework defaults like "Not Found" and any 5xx
        # text are swapped for ours.
        is_default = error.detail == HTTPStatus(error.status_code).phrase
        use_detail = error.status_code < 500 and not is_default
        response = error_response(
            error.status_code,
            message=str(error.detail) if use_detail else None,
            headers=dict(error.headers or {}),
        )
    else:
        # the text of a RagError is for developers, so it isn't sent
        response = error_response(STATUS_BY_ERROR.get(type(error), 500))

    if response.status_code >= 500:
        logger.error("Request failed", exc_info=error, extra={"status": response.status_code})
    return response


def _field_errors(error: RequestValidationError) -> list[FieldError]:
    result = []
    for item in error.errors():
        # loc is like ("body", "question"). For broken JSON it is a position instead of a name.
        path = [] if item["type"] == "json_invalid" else item["loc"][1:]
        result.append(
            FieldError(
                field=".".join(str(part) for part in path) or str(item["loc"][0]),
                message=item["msg"].removeprefix("Value error, "),
            )
        )
    return result


class RequestMiddleware:
    """Gives each request an id, logs one line for it, and turns a crash into a plain 500."""

    def __init__(self, app: ASGIApp) -> None:
        self.app = app

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["type"] != "http":
            await self.app(scope, receive, send)
            return

        # always our own, because a caller's value would end up in the logs
        current_id = uuid.uuid4().hex
        reset = request_id.set(current_id)
        started = time.perf_counter()
        status: int | None = None

        async def send_with_id(message: Message) -> None:
            nonlocal status
            if message["type"] == "http.response.start":
                status = message["status"]
                MutableHeaders(scope=message)[REQUEST_ID_HEADER] = current_id
            await send(message)

        try:
            await self.app(scope, receive, send_with_id)
        except Exception as error:
            logger.error("Request crashed", exc_info=error)
            if status is not None:
                # part of the reply is already sent, so all we can do is drop the connection
                raise
            await error_response(500)(scope, receive, send_with_id)
        finally:
            logger.info(
                "Request finished",
                extra={
                    "method": scope["method"],
                    # the route's pattern, because a raw path or query can hold anything
                    "route": getattr(scope.get("route"), "path", "unmatched"),
                    "status": status,
                    "durationMs": round((time.perf_counter() - started) * 1000),
                },
            )
            request_id.reset(reset)


def add_error_handling(app: FastAPI) -> None:
    for kind in (RagError, HTTPException, RequestValidationError):
        app.add_exception_handler(kind, handle_error)
    app.add_middleware(RequestMiddleware)
