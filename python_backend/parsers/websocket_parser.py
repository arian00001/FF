"""WebSocket handshake and frame headers. Payload text is not interpreted."""

from __future__ import annotations

OPCODES = {0x0: "continuation", 0x1: "text", 0x2: "binary", 0x8: "close", 0x9: "ping", 0xA: "pong"}


def parse_handshake(headers: dict[str, str]) -> dict:
    lowered = {key.lower(): value for key, value in headers.items()}
    upgrade = lowered.get("upgrade", "").lower()
    return {
        "is_websocket": upgrade == "websocket" and "upgrade" in lowered.get("connection", "").lower(),
        "key": lowered.get("sec-websocket-key"),
        "version": lowered.get("sec-websocket-version"),
        "protocols": [p.strip() for p in lowered.get("sec-websocket-protocol", "").split(",") if p.strip()],
        "extensions": [e.strip() for e in lowered.get("sec-websocket-extensions", "").split(",") if e.strip()],
    }


def parse_frame_header(data: bytes) -> dict | None:
    """Reads the first frame header only: opcode, mask flag and payload length."""
    if len(data) < 2:
        return None
    first, second = data[0], data[1]
    length = second & 0x7F
    offset = 2
    if length == 126:
        if len(data) < 4:
            return None
        length = int.from_bytes(data[2:4], "big")
        offset = 4
    elif length == 127:
        if len(data) < 10:
            return None
        length = int.from_bytes(data[2:10], "big")
        offset = 10
    return {
        "fin": bool(first & 0x80),
        "opcode": OPCODES.get(first & 0x0F, "reserved"),
        "masked": bool(second & 0x80),
        "payload_length": length,
        "header_length": offset,
    }
