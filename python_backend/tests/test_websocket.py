from parsers import websocket_parser


def test_detects_websocket_handshake():
    parsed = websocket_parser.parse_handshake(
        {
            "Upgrade": "websocket",
            "Connection": "Upgrade",
            "Sec-WebSocket-Key": "dGhlIHNhbXBsZSBub25jZQ==",
            "Sec-WebSocket-Version": "13",
            "Sec-WebSocket-Protocol": "chat, superchat",
        }
    )
    assert parsed["is_websocket"] is True
    assert parsed["version"] == "13"
    assert parsed["protocols"] == ["chat", "superchat"]


def test_plain_http_is_not_a_websocket():
    assert websocket_parser.parse_handshake({"Content-Type": "application/json"})["is_websocket"] is False


def test_reads_frame_header_without_payload():
    frame = websocket_parser.parse_frame_header(b"\x81\x05hello")
    assert frame["opcode"] == "text"
    assert frame["fin"] is True
    assert frame["payload_length"] == 5
    assert frame["masked"] is False


def test_reads_extended_length_frame():
    frame = websocket_parser.parse_frame_header(b"\x82\x7e\x00\x64")
    assert frame["opcode"] == "binary"
    assert frame["payload_length"] == 100
