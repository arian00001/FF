"""HTTP/2 framing with h2. Headers arrive HPACK-encoded, so only a complete
connection byte stream can be decoded."""

from __future__ import annotations

import h2.config
import h2.connection
import h2.events


def parse_frames(raw: bytes, *, client_side: bool = False) -> list[dict]:
    config = h2.config.H2Configuration(client_side=client_side, header_encoding="utf-8")
    conn = h2.connection.H2Connection(config=config)
    if client_side:
        conn.initiate_connection()
    events = conn.receive_data(raw)
    out: list[dict] = []
    for event in events:
        if isinstance(event, h2.events.RequestReceived):
            out.append({"type": "request", "stream_id": event.stream_id, "headers": dict(event.headers)})
        elif isinstance(event, h2.events.ResponseReceived):
            out.append({"type": "response", "stream_id": event.stream_id, "headers": dict(event.headers)})
        elif isinstance(event, h2.events.TrailersReceived):
            out.append({"type": "trailers", "stream_id": event.stream_id, "headers": dict(event.headers)})
        elif isinstance(event, h2.events.DataReceived):
            out.append({"type": "data", "stream_id": event.stream_id, "length": len(event.data)})
        elif isinstance(event, h2.events.StreamReset):
            out.append({"type": "reset", "stream_id": event.stream_id, "error_code": event.error_code})
    return out


def correlate(events: list[dict]) -> dict[int, dict]:
    """Group events by stream id. Order is never used as the correlation key."""
    streams: dict[int, dict] = {}
    for event in events:
        entry = streams.setdefault(event["stream_id"], {"request": None, "response": None, "data_bytes": 0})
        if event["type"] in ("request", "response"):
            entry[event["type"]] = event["headers"]
        elif event["type"] == "data":
            entry["data_bytes"] += event["length"]
    return streams
