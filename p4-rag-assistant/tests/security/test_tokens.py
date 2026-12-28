import base64
import json
from datetime import UTC, datetime, timedelta
from typing import Annotated, Any

import jwt
import pytest
from fastapi import Depends
from fastapi.testclient import TestClient

from app.contracts import Principal
from app.core.config import Settings
from app.core.security import CurrentPrincipal, require_role
from app.main import create_app

# long enough for HS512, so the algorithm tests raise no key warnings
SECRET = "p3-signing-secret-for-tests-only-" * 2
WRONG_SECRET = "someone-elses-signing-secret-for-tests"
USER_ID = "3f2a9c1e-0000-4000-8000-000000000042"


@pytest.fixture
def client() -> TestClient:
    app = create_app(Settings(_env_file=None, jwt_secret=SECRET))

    @app.get("/me")
    async def me(principal: CurrentPrincipal) -> dict[str, Any]:
        return {
            "user_id": principal.user_id,
            "roles": sorted(principal.roles),
        }

    @app.get("/admin")
    async def admin(principal: Annotated[Principal, Depends(require_role("ADMIN"))]) -> str:
        return str(principal.user_id)

    @app.get("/staff")
    async def staff(
        principal: Annotated[Principal, Depends(require_role("TRAINER", "ADMIN"))],
    ) -> str:
        return str(principal.user_id)

    return TestClient(app)


def claims(**changes: Any) -> dict[str, Any]:
    """The claims identity-service's JwtService writes. A change to None drops the claim."""
    now = datetime.now(UTC)
    all_claims = {
        "iss": "p3-lms",
        "aud": ["p4-rag-api"],
        "sub": USER_ID,
        "email": "lena@lms.test",
        "name": "Lena Learner",
        "roles": ["LEARNER"],
        "iat": now,
        "exp": now + timedelta(hours=1),
        **changes,
    }
    return {name: value for name, value in all_claims.items() if value is not None}


def sign(secret: str = SECRET, algorithm: str = "HS256", **changes: Any) -> str:
    return jwt.encode(claims(**changes), secret, algorithm=algorithm)


def bearer(token: str) -> dict[str, str]:
    return {"Authorization": f"Bearer {token}"}


def unsigned(algorithm: str) -> str:
    """Written by hand, the way an attacker would."""

    def encode(part: dict[str, Any]) -> str:
        return base64.urlsafe_b64encode(json.dumps(part).encode()).rstrip(b"=").decode()

    expires = int((datetime.now(UTC) + timedelta(hours=1)).timestamp())
    body = claims(iat=None, exp=expires, roles=["ADMIN"])
    return f"{encode({'alg': algorithm, 'typ': 'JWT'})}.{encode(body)}."


def test_p3_token_is_accepted(client: TestClient) -> None:
    response = client.get("/me", headers=bearer(sign()))

    assert response.status_code == 200
    assert response.json() == {"user_id": USER_ID, "roles": ["LEARNER"]}


HOUR_AGO = datetime.now(UTC) - timedelta(hours=1)


@pytest.mark.parametrize(
    "headers",
    [
        pytest.param({}, id="missing"),
        pytest.param({"Authorization": "Basic bGVuYTpwdw=="}, id="not-bearer"),
        pytest.param(bearer("not-a-token"), id="not-a-jwt"),
        pytest.param(bearer(sign(exp=HOUR_AGO)), id="expired"),
        pytest.param(bearer(sign(exp=None)), id="no-expiry"),
        pytest.param(bearer(sign(secret=WRONG_SECRET)), id="wrong-secret"),
        pytest.param(bearer(sign(iss="someone-else")), id="wrong-issuer"),
        pytest.param(bearer(sign(iss=None)), id="no-issuer"),
        pytest.param(bearer(sign(aud=["another-api"])), id="wrong-audience"),
        pytest.param(bearer(sign(aud=None)), id="no-audience"),
        pytest.param(bearer(sign(sub=None)), id="no-user"),
        pytest.param(bearer(sign(sub=" ")), id="blank-user"),
        pytest.param(bearer(sign(sub="42")), id="user-not-a-uuid"),
        pytest.param(bearer(unsigned("none")), id="alg-none"),
        pytest.param(bearer(unsigned("None")), id="alg-None"),
        pytest.param(bearer(unsigned("HS256")), id="empty-signature"),
        pytest.param(bearer(sign(algorithm="HS512")), id="hs512"),
        pytest.param(bearer(sign(algorithm="HS384")), id="hs384"),
    ],
)
def test_bad_token_gets_401(client: TestClient, headers: dict[str, str]) -> None:
    response = client.get("/me", headers=headers)

    assert response.status_code == 401
    # the same answer every time, so callers can't learn why a token failed
    body = response.json()
    assert body.pop("requestId")
    assert body == {"message": "Log in to continue", "fieldErrors": [], "code": "UNAUTHENTICATED"}
    assert response.headers["WWW-Authenticate"] == "Bearer"


@pytest.mark.parametrize(
    ("path", "roles", "expected"),
    [
        ("/admin", ["ADMIN"], 200),
        ("/admin", ["LEARNER", "ADMIN"], 200),
        ("/admin", ["TRAINER"], 403),
        ("/admin", ["admin"], 403),
        ("/admin", [], 403),
        ("/admin", None, 403),
        ("/admin", "ADMIN", 403),
        ("/staff", ["TRAINER"], 200),
        ("/staff", ["LEARNER"], 403),
    ],
)
def test_role_check(client: TestClient, path: str, roles: Any, expected: int) -> None:
    assert client.get(path, headers=bearer(sign(roles=roles))).status_code == expected


def test_role_check_without_a_token_is_401(client: TestClient) -> None:
    assert client.get("/admin").status_code == 401


def test_role_check_needs_a_role() -> None:
    with pytest.raises(ValueError, match="at least one role"):
        require_role()


def test_health_needs_no_token(client: TestClient) -> None:
    assert client.get("/health").status_code == 200
