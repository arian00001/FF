from security.redaction import REDACTED, redact_body, redact_headers, redact_url


def test_sensitive_headers_are_redacted():
    headers, warnings = redact_headers(
        {"Authorization": "Bearer abc", "Cookie": "sid=1", "Accept": "application/json"}
    )
    assert headers["Authorization"] == REDACTED
    assert headers["Cookie"] == REDACTED
    assert headers["Accept"] == "application/json"
    assert len(warnings) == 2


def test_nested_body_fields_are_redacted():
    body, warnings = redact_body(
        {"user": "alice", "password": "hunter2", "nested": {"refresh_token": "abc", "ok": 1}}
    )
    assert body["password"] == REDACTED
    assert body["nested"]["refresh_token"] == REDACTED
    assert body["nested"]["ok"] == 1
    assert body["user"] == "alice"
    assert len(warnings) == 2


def test_sensitive_query_parameters_are_redacted():
    url, warnings = redact_url("https://example.test/api?token=secret&page=2")
    assert "token=%5BREDACTED%5D" in url or "token=[REDACTED]" in url
    assert "page=2" in url
    assert warnings
