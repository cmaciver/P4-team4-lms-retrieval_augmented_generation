"""Checks P3 login tokens and roles."""

from collections.abc import Awaitable, Callable
from typing import Annotated

import jwt
from fastapi import Depends, HTTPException, Request, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer

from app.contracts import InvalidTokenError, Principal, Role, TokenVerifier

# lets P3's clock differ a little from ours
CLOCK_SKEW_SECONDS = 30

bearer = HTTPBearer(auto_error=False, description="Access token from the P3 login")


class P3TokenVerifier:
    """Accepts HS256 tokens that P3 signed for this API."""

    def __init__(self, secret: str, issuer: str, audience: str, tenant_id: str) -> None:
        self._secret = secret
        self._issuer = issuer
        self._audience = audience
        self._tenant_id = tenant_id

    async def verify(self, token: str) -> Principal:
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
        except jwt.InvalidTokenError as error:
            raise InvalidTokenError("Token rejected") from error

        user_id = claims["sub"].strip()
        if not user_id:
            raise InvalidTokenError("Token has no user")
        return Principal(
            user_id=user_id,
            tenant_id=self._tenant_id,
            roles=_known_roles(claims.get("roles")),
            access_token=token,
        )


def _known_roles(claim: object) -> frozenset[Role]:
    """Roles we don't know give no access."""
    names = claim if isinstance(claim, list) else []
    return frozenset(role for role in Role if role.value in names)


async def get_current_principal(
    request: Request,
    credentials: Annotated[HTTPAuthorizationCredentials | None, Depends(bearer)],
) -> Principal:
    if credentials is None:
        raise _unauthenticated()
    verifier: TokenVerifier = request.app.state.token_verifier
    try:
        return await verifier.verify(credentials.credentials)
    except InvalidTokenError as error:
        raise _unauthenticated() from error


CurrentPrincipal = Annotated[Principal, Depends(get_current_principal)]


def require_role(*allowed: Role) -> Callable[[Principal], Awaitable[Principal]]:
    """Dependency that lets in callers with at least one of these roles."""
    if not allowed:
        raise ValueError("Name at least one role")

    async def check(principal: CurrentPrincipal) -> Principal:
        if principal.roles.isdisjoint(allowed):
            raise HTTPException(status.HTTP_403_FORBIDDEN, "You don't have access to this")
        return principal

    return check


def _unauthenticated() -> HTTPException:
    # the same answer every time, so callers can't learn why a token failed
    return HTTPException(
        status.HTTP_401_UNAUTHORIZED,
        "Authentication required",
        headers={"WWW-Authenticate": "Bearer"},
    )
