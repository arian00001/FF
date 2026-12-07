import os

import pytest

os.environ.setdefault("ANALYZER_API_TOKEN", "test-token")
os.environ.pop("GEMINI_API_KEY", None)

TOKEN_HEADERS = {"X-Analyzer-Token": "test-token"}


@pytest.fixture()
def client(tmp_path):
    from fastapi.testclient import TestClient

    from main import create_app

    app = create_app(f"sqlite+aiosqlite:///{tmp_path / 'test.db'}")
    with TestClient(app, headers=TOKEN_HEADERS) as test_client:
        yield test_client


@pytest.fixture()
def session_id(client):
    response = client.post(
        "/api/v1/sessions",
        json={
            "label": "unit test",
            "target_package": "com.example.ownedapp",
            "authorized_by": "qa",
            "authorization_note": "owned test application",
            "authorization_confirmed": True,
        },
    )
    assert response.status_code == 201
    return response.json()["session_id"]
