"""Checks P3 login tokens and roles."""

from collections.abc import Callable
from typing import Annotated, Literal, get_args
from uuid import UUID

import jwt
from fastapi import Depends, Request
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer

from app.contracts import Principal
from app.core.errors import AccessDeniedError, InvalidTokenError

# lets P3's clock differ a little from ours
CLOCK_SKEW_SECONDS = 30

Role = Literal["ADMIN", "TRAINER", "LEARNER"]

bearer = HTTPBearer(auto_error=False, description="Access token from the P3 login")


class P3TokenVerifier:
    """Accepts HS256 tokens that P3 signed for this API."""

    def __init__(self, secret: str, issuer: str, audience: str) -> None:
        self._secret = secret
        self._issuer = issuer
        self._audience = audience

    def verify(self, token: str) -> Principal:
        try:
            claims = jwt.decode(
                token,
                self._secret,
                # fixed here, so the token's own header can't choose
                algorithms=["HS256"],
                issuer=self._issuer,
                audience=self._audience,
                leeway=CLOCK_SKEW_SECONDS,
                options={"require": ["exp", "iss", "aud", "sub"]},
            )
            user_id = UUID(claims["sub"])
        except (jwt.InvalidTokenError, ValueError) as error:
            raise InvalidTokenError("Token rejected") from error
        return Principal(user_id, _known_roles(claims.get("roles")), token)


def _known_roles(claim: object) -> frozenset[str]:
    """Roles we don't know give no access."""
    names = claim if isinstance(claim, list) else []
    return frozenset(role for role in get_args(Role) if role in names)


def get_current_principal(
    request: Request,
    credentials: Annotated[HTTPAuthorizationCredentials | None, Depends(bearer)],
) -> Principal:
    if credentials is None:
        raise InvalidTokenError("No bearer token")
    verifier: P3TokenVerifier = request.app.state.token_verifier
    return verifier.verify(credentials.credentials)


CurrentPrincipal = Annotated[Principal, Depends(get_current_principal)]


def require_role(*allowed: Role) -> Callable[[Principal], Principal]:
    """Dependency that lets in callers with at least one of these roles."""
    if not allowed:
        raise ValueError("Name at least one role")

    def check(principal: CurrentPrincipal) -> Principal:
        if principal.roles.isdisjoint(allowed):
            raise AccessDeniedError("Role not allowed")
        return principal

    return check
