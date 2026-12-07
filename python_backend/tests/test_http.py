from parsers import http1_parser

REQUEST = (
    b"POST /api/login HTTP/1.1\r\n"
    b"Host: example.test\r\n"
    b"Content-Type: application/json\r\n"
    b"Content-Length: 7\r\n"
    b"\r\n"
    b'{"a":1}'
)

RESPONSE = (
    b"HTTP/1.1 200 OK\r\n"
    b"Content-Type: application/json\r\n"
    b"Content-Length: 7\r\n"
    b"\r\n"
    b'{"a":1}'
)


def test_parses_request_head_and_body():
    parsed = http1_parser.parse_request(REQUEST)
    assert parsed["method"] == "POST"
    assert parsed["target"] == "/api/login"
    assert parsed["headers"]["host"] == "example.test"
    assert parsed["body"] == b'{"a":1}'


def test_parses_response_status_and_body():
    parsed = http1_parser.parse_response(RESPONSE)
    assert parsed["status_code"] == 200
    assert parsed["body"] == b'{"a":1}'


def test_split_url_uses_host_header():
    parsed = http1_parser.parse_request(REQUEST)
    split = http1_parser.split_url(parsed["target"], parsed["headers"])
    assert split["host"] == "example.test"
    assert split["path"] == "/api/login"


def test_rejects_non_http_payload():
    try:
        http1_parser.parse_request(b"not-http")
    except ValueError as exc:
        assert "HTTP/1.1" in str(exc)
    else:
        raise AssertionError("expected ValueError")
