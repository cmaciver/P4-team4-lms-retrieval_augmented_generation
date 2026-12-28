import os

import pytest

# app.main builds the app on import, and the app needs a secret
os.environ["JWT_SECRET"] = "test-secret-that-is-at-least-32-bytes"


@pytest.fixture
def anyio_backend() -> str:
    return "asyncio"
