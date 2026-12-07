import json

import pytest

from api import exchange_builder
from parsers import har_parser

HAR = {
    "log": {
        "version": "1.2",
        "entries": [
            {
                "startedDateTime": "2026-12-07T10:00:00.000Z",
                "time": 120.5,
                "request": {
                    "method": "POST",
                    "url": "https://api.example.test/v1/login?token=abc123",
                    "headers": [
                        {"name": "Content-Type", "value": "application/json"},
                        {"name": "Authorization", "value": "Bearer xyz"},
                    ],
                    "postData": {"text": '{"user":"alice","password":"hunter2"}'},
                },
                "response": {
                    "status": 200,
                    "headers": [{"name": "Content-Type", "value": "application/json"}],
                    "content": {"mimeType": "application/json", "text": '{"ok":true}', "size": 11},
                },
            },
            {
                "startedDateTime": "2026-12-07T10:00:01.000Z",
                "request": {"method": "GET", "url": "https://api.example.test/v1/icon.png", "headers": []},
                "response": {
                    "status": 200,
                    "headers": [],
                    "content": {"mimeType": "image/png", "encoding": "base64", "text": "iVBORw0KGgo="},
                },
            },
            {"request": {"method": "GET"}},
        ],
    }
}


def test_har_entries_are_parsed():
    entries, counts = har_parser.parse(HAR)
    assert counts == {"skipped": 1, "total": 2}
    assert entries[0]["method"] == "POST"
    assert entries[0]["url"].endswith("/v1/login?token=abc123")
    assert entries[0]["headers"]["Content-Type"] == "application/json"
    assert entries[0]["body"] == '{"user":"alice","password":"hunter2"}'
    assert entries[0]["response"]["status_code"] == 200
    assert entries[0]["response"]["body"] == '{"ok":true}'
    assert entries[0]["duration_ms"] == 120.5


def test_binary_response_is_not_stored_as_text():
    entries, _ = har_parser.parse(HAR)
    assert entries[1]["response"]["body"] is None
    assert entries[1]["response"]["content_type"] == "image/png"


def test_rejects_documents_that_are_not_har():
    with pytest.raises(har_parser.HarError):
        har_parser.parse({"log": {}})
    with pytest.raises(har_parser.HarError):
        har_parser.parse("nope")


def test_built_exchange_redacts_before_storage():
    entries, _ = har_parser.parse(HAR)
    row = exchange_builder.build_request(
        session_id="sess_test",
        source="har-import",
        decryption_status="plaintext",
        method=entries[0]["method"],
        url=entries[0]["url"],
        headers=entries[0]["headers"],
        body=entries[0]["body"],
        timestamp=entries[0]["timestamp"],
        duration_ms=entries[0]["duration_ms"],
    )
    assert row["method"] == "POST"
    assert row["host"] == "api.example.test"
    assert row["request_headers"]["Authorization"] == "[REDACTED]"
    assert "hunter2" not in row["request_body"]
    assert row["request_body_kind"] == "json"
    assert any("token" in warning for warning in row["redaction_warnings"])


def test_built_response_is_classified():
    fields = exchange_builder.build_response(
        headers={"Content-Type": "application/json"}, body='{"ok":true}'
    )
    assert fields["response_body_kind"] == "json"
    assert fields["response_size"] == len('{"ok":true}')
