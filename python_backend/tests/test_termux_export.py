import io
import json
import zipfile

from export import termux_export as tx

SESSION = {"session_id": "s1", "label": "bb", "target_package": "com.example", "status": "closed"}
REQUESTS = [
    {
        "exchange_id": "ex1",
        "method": "POST",
        "url": "https://api.test/v1/users/42/login",
        "host": "api.test",
        "path": "/v1/users/42/login",
        "query": {},
        "headers": {"Authorization": "[REDACTED]"},
        "body": '{"user":"a"}',
        "body_kind": "json",
        "request_size": 12,
        "content_type": "application/json",
        "duration_ms": 120.0,
        "timestamp": "2026-12-07T10:00:00Z",
        "source": "har-import",
        "decryption_status": "plaintext",
        "redaction_warnings": ["Authorization"],
        "response": {
            "status_code": 200,
            "headers": {"Content-Type": "application/json"},
            "body": '{"ok":true}',
            "size": 11,
            "content_type": "application/json",
        },
    },
    {
        "exchange_id": "ex2",
        "method": "GET",
        "url": "https://api.test/v1/users/43/profile",
        "host": "api.test",
        "path": "/v1/users/43/profile",
        "query": {"token": "[REDACTED]"},
        "headers": {},
        "body": None,
        "body_kind": "text",
        "request_size": 0,
        "content_type": "",
        "duration_ms": 30.0,
        "timestamp": "2026-12-07T10:00:01Z",
        "source": "har-import",
        "decryption_status": "plaintext",
        "redaction_warnings": [],
        "response": None,
    },
]

TRAFFIC = [
    {
        "kind": "dns",
        "domain": "api.test",
        "destination_ip": "1.2.3.4",
        "source_ip": "10.0.0.2",
        "payload": {"qtype": "A"},
        "timestamp": "2026-12-07T09:59:00Z",
        "source": "vpn",
        "attribution_confidence": "HIGH",
        "bytes_up": 0,
        "bytes_down": 0,
    },
    {
        "kind": "tcp",
        "protocol": "TCP",
        "domain": "api.test",
        "destination_ip": "1.2.3.4",
        "port": 443,
        "bytes_up": 100,
        "bytes_down": 200,
        "timestamp": "2026-12-07T09:59:01Z",
        "source": "vpn",
    },
]


def build():
    return tx.build_exports(session=SESSION, requests=REQUESTS, traffic=TRAFFIC)


def test_all_six_files_are_written():
    files = build()
    assert set(files) == {
        "api_inventory.json",
        "dns_records.json",
        "connections.json",
        "events.json",
        "authorized_requests.har",
        "capture_summary.json",
    }
    for content in files.values():
        json.loads(content)


def test_inventory_groups_by_path_template():
    inventory = json.loads(build()["api_inventory.json"])
    endpoints = {row["endpoint"] for row in inventory}
    assert endpoints == {"POST /v1/users/{id}/login", "GET /v1/users/{id}/profile"}
    login = next(row for row in inventory if row["endpoint"].startswith("POST"))
    assert login["requests"] == 1
    assert login["error_rate"] == 0.0
    assert login["latency_ms"]["p50"] == 120.0


def test_har_contains_only_exchanges_with_a_response():
    har = json.loads(build()["authorized_requests.har"])
    assert har["log"]["version"] == "1.2"
    assert len(har["log"]["entries"]) == 1
    entry = har["log"]["entries"][0]
    assert entry["request"]["method"] == "POST"
    assert entry["response"]["status"] == 200
    assert entry["response"]["content"]["text"] == '{"ok":true}'
    assert entry["request"]["postData"]["text"] == '{"user":"a"}'


def test_dns_and_connections_are_separated():
    files = build()
    dns = json.loads(files["dns_records.json"])
    connections = json.loads(files["connections.json"])
    assert len(dns) == 1 and dns[0]["domain"] == "api.test"
    assert len(connections) == 1 and connections[0]["port"] == 443


def test_events_are_empty_when_nothing_was_labelled():
    summary = json.loads(build()["capture_summary.json"])
    assert json.loads(build()["events.json"]) == []
    assert summary["counts"]["events"] == 0
    assert any("event-labelled" in line for line in summary["limitations"])


def test_summary_counts_and_redactions():
    summary = json.loads(build()["capture_summary.json"])
    assert summary["counts"]["requests"] == 2
    assert summary["counts"]["responses"] == 1
    assert summary["counts"]["dns_records"] == 1
    assert summary["counts"]["redacted_fields"] == 1
    assert summary["bytes"] == {"up": 100, "down": 200}
    assert summary["top_hosts"] == [{"host": "api.test", "requests": 2}]


def test_zip_roundtrip():
    files = build()
    with zipfile.ZipFile(io.BytesIO(tx.build_zip(files))) as archive:
        assert set(archive.namelist()) == set(files)
