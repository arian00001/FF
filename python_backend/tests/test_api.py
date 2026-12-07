import pytest


def test_session_requires_explicit_authorization(client):
    response = client.post(
        "/api/v1/sessions",
        json={
            "label": "x",
            "target_package": "com.example.ownedapp",
            "authorized_by": "qa",
            "authorization_confirmed": False,
        },
    )
    assert response.status_code == 400


def test_full_capture_flow(client, session_id):
    created = client.post(
        "/api/v1/requests",
        json={
            "session_id": session_id,
            "source": "authorized-debug-proxy",
            "decryption_status": "decrypted",
            "method": "POST",
            "url": "https://example.test/api/login?token=abc123",
            "headers": {"Content-Type": "application/json", "Authorization": "Bearer secret"},
            "body": '{"user":"alice","password":"hunter2"}',
        },
    )
    assert created.status_code == 201
    exchange_id = created.json()["exchange_id"]
    assert created.json()["headers"]["Authorization"] == "[REDACTED]"
    assert "hunter2" not in created.json()["body"]

    answered = client.post(
        "/api/v1/responses",
        json={
            "exchange_id": exchange_id,
            "status_code": 200,
            "headers": {"Content-Type": "application/json"},
            "body": '{"ok":true}',
            "duration_ms": 120,
        },
    )
    assert answered.status_code == 200
    assert answered.json()["status_code"] == 200

    requests = client.get(f"/api/v1/sessions/{session_id}/requests").json()
    assert requests["total"] == 1
    assert requests["requests"][0]["has_response"] is True

    responses = client.get(f"/api/v1/sessions/{session_id}/responses").json()
    assert len(responses["responses"]) == 1

    endpoints = client.get(f"/api/v1/sessions/{session_id}/endpoints").json()["endpoints"]
    assert endpoints[0]["requests"] == 1
    assert endpoints[0]["method"] == "POST"

    stats = client.get(f"/api/v1/sessions/{session_id}/statistics").json()
    assert stats["totals"]["http_exchanges"] == 1
    assert stats["responses"]["status_counts"]["200"] == 1


def test_metadata_ingestion_is_metadata_only(client, session_id):
    ok = client.post(
        "/api/v1/traffic/metadata",
        json={
            "session_id": session_id,
            "records": [
                {"kind": "PACKET_METADATA", "domain": "example.test", "protocol": "TLS", "bytes_up": 10},
                {"kind": "TLS_METADATA", "sni": "example.test", "tls_version": "TLS1.3"},
            ],
        },
    )
    assert ok.status_code == 201
    assert ok.json()["stored"] == 2

    labelled_as_request = client.post(
        "/api/v1/traffic/metadata",
        json={"session_id": session_id, "records": [{"kind": "PACKET_METADATA", "url": "https://example.test/x"}]},
    )
    assert labelled_as_request.status_code == 422

    wrong_kind = client.post(
        "/api/v1/traffic/metadata",
        json={"session_id": session_id, "records": [{"kind": "DECRYPTED_HTTP"}]},
    )
    assert wrong_kind.status_code == 422


def test_analysis_without_gemini_key_is_refused_not_faked(client, session_id):
    client.post(
        "/api/v1/requests",
        json={
            "session_id": session_id,
            "source": "own-app-instrumentation",
            "decryption_status": "plaintext",
            "method": "GET",
            "url": "https://example.test/api/ping",
        },
    )
    response = client.post(f"/api/v1/sessions/{session_id}/analyze")
    assert response.status_code == 503
    assert "GEMINI_API_KEY" in response.json()["detail"]


def test_analysis_refuses_session_with_no_plaintext(client, session_id):
    response = client.post(f"/api/v1/sessions/{session_id}/analyze")
    assert response.status_code == 409


def test_non_local_callers_need_the_analyst_token(tmp_path):
    from fastapi.testclient import TestClient

    from main import create_app

    app = create_app(f"sqlite+aiosqlite:///{tmp_path / 'auth.db'}")
    with TestClient(app) as anonymous:
        assert anonymous.get("/api/v1/sessions").status_code == 401


def test_health_reports_configuration(client):
    body = client.get("/api/v1/health").json()
    assert body["status"] == "ok"
    assert body["gemini_configured"] is False


def test_har_import_stores_raw_exchanges(client, session_id):
    import json as jsonlib

    har = {
        "log": {
            "version": "1.2",
            "entries": [
                {
                    "startedDateTime": "2026-12-07T10:00:00.000Z",
                    "time": 88.0,
                    "request": {
                        "method": "GET",
                        "url": "https://api.example.test/v1/profile?token=abc",
                        "headers": [{"name": "Authorization", "value": "Bearer xyz"}],
                    },
                    "response": {
                        "status": 200,
                        "headers": [{"name": "Content-Type", "value": "application/json"}],
                        "content": {"mimeType": "application/json", "text": '{"name":"alice"}'},
                    },
                }
            ],
        }
    }
    imported = client.post(
        f"/api/v1/sessions/{session_id}/import/har",
        content=jsonlib.dumps(har),
        headers={"Content-Type": "application/json"},
    )
    assert imported.status_code == 200
    assert imported.json() == {"imported": 1, "with_response": 1, "skipped": 0}

    listed = client.get(f"/api/v1/sessions/{session_id}/requests").json()
    assert listed["total"] == 1
    record = listed["requests"][0]
    assert record["source"] == "har-import"
    assert record["headers"]["Authorization"] == "[REDACTED]"
    assert record["has_response"] is True


def test_har_import_rejects_junk(client, session_id):
    response = client.post(
        f"/api/v1/sessions/{session_id}/import/har",
        content=b"not json",
        headers={"Content-Type": "application/json"},
    )
    assert response.status_code == 422


def test_termux_export_bundles_the_session(client, session_id):
    import io
    import json as jsonlib
    import zipfile

    har = {
        "log": {
            "version": "1.2",
            "entries": [
                {
                    "startedDateTime": "2026-12-07T10:00:00.000Z",
                    "time": 64.0,
                    "request": {
                        "method": "GET",
                        "url": "https://api.example.test/v1/profile/7",
                        "headers": [{"name": "Accept", "value": "application/json"}],
                    },
                    "response": {
                        "status": 200,
                        "headers": [{"name": "Content-Type", "value": "application/json"}],
                        "content": {"mimeType": "application/json", "text": '{"name":"alice"}'},
                    },
                }
            ],
        }
    }
    assert (
        client.post(
            f"/api/v1/sessions/{session_id}/import/har",
            content=jsonlib.dumps(har),
            headers={"Content-Type": "application/json"},
        ).status_code
        == 200
    )

    response = client.get(f"/api/v1/sessions/{session_id}/export/termux")
    assert response.status_code == 200
    assert response.headers["content-type"] == "application/zip"

    with zipfile.ZipFile(io.BytesIO(response.content)) as archive:
        names = set(archive.namelist())
        assert names == {
            "api_inventory.json",
            "dns_records.json",
            "connections.json",
            "events.json",
            "authorized_requests.har",
            "capture_summary.json",
        }
        inventory = jsonlib.loads(archive.read("api_inventory.json"))
        summary = jsonlib.loads(archive.read("capture_summary.json"))
        har_out = jsonlib.loads(archive.read("authorized_requests.har"))

    assert inventory[0]["endpoint"] == "GET /v1/profile/{id}"
    assert summary["counts"]["requests"] == 1
    assert len(har_out["log"]["entries"]) == 1


def test_termux_export_404_for_unknown_session(client):
    assert client.get("/api/v1/sessions/sess_missing/export/termux").status_code == 404
