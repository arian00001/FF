from parsers import json_parser


def test_classifies_json_only_when_declared_or_parsable():
    assert json_parser.classify(b'{"a":1}', "application/json") == "json"
    assert json_parser.classify(b"hello", "text/plain") == "text"
    assert json_parser.classify(b"\x89PNG\r\n\x1a\n", "image/png") == "binary"


def test_binary_payload_is_never_treated_as_json():
    assert json_parser.classify(b"\x00\x01\x02\x03", "application/octet-stream") == "binary"
    ok, _ = json_parser.try_parse_json(b"\x00\x01")
    assert ok is False


def test_form_body_is_parsed_into_keys():
    parsed = json_parser.parse_form(b"user=alice&role=qa&role=dev")
    assert parsed["user"] == ["alice"]
    assert parsed["role"] == ["qa", "dev"]


def test_multipart_metadata_reports_names_and_sizes_only():
    boundary = "X"
    body = (
        b"--X\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.txt\"\r\n"
        b"Content-Type: text/plain\r\n\r\nhello\r\n--X--"
    )
    parts = json_parser.parse_multipart_metadata("multipart/form-data; boundary=X", body)
    assert parts[0]["name"] == "file"
    assert parts[0]["content_type"] == "text/plain"
    assert parts[0]["size"] == 5
