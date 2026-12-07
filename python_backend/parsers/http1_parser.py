"""HTTP/1.1 parsing with h11, from real bytes only."""

from __future__ import annotations

import h11


def _read_headers(raw_headers) -> dict[str, str]:
    return {key.decode("latin-1").lower(): value.decode("latin-1") for key, value in raw_headers}


def _read_body(conn: h11.Connection) -> bytes:
    chunks: list[bytes] = []
    while True:
        event = conn.next_event()
        if isinstance(event, h11.Data):
            chunks.append(bytes(event.data))
        elif isinstance(event, h11.EndOfMessage):
            break
        elif event in (h11.NEED_DATA, h11.PAUSED):
            break
    return b"".join(chunks)


def parse_request(raw: bytes) -> dict:
    conn = h11.Connection(h11.SERVER)
    conn.receive_data(raw)
    event = conn.next_event()
    if not isinstance(event, h11.Request):
        raise ValueError("payload does not start with an HTTP/1.1 request head")
    body = _read_body(conn)
    return {
        "method": event.method.decode("latin-1"),
        "target": event.target.decode("latin-1"),
        "http_version": "1.1" if event.http_version == b"1.1" else event.http_version.decode("latin-1"),
        "headers": _read_headers(event.headers),
        "body": body,
    }


def parse_response(raw: bytes) -> dict:
    conn = h11.Connection(h11.CLIENT)
    conn.receive_data(raw)
    event = conn.next_event()
    if not isinstance(event, h11.Response):
        raise ValueError("payload does not start with an HTTP/1.1 response head")
    body = _read_body(conn)
    return {
        "status_code": event.status_code,
        "http_version": "1.1" if event.http_version == b"1.1" else event.http_version.decode("latin-1"),
        "headers": _read_headers(event.headers),
        "body": body,
    }


def split_url(target: str, headers: dict[str, str]) -> dict:
    host = headers.get("host", "")
    scheme = "https" if headers.get("x-forwarded-proto") == "https" else "http"
    if target.startswith(("http://", "https://")):
        from urllib.parse import urlsplit

        parts = urlsplit(target)
        return {"url": target, "host": parts.netloc, "path": parts.path or "/", "scheme": parts.scheme}
    return {"url": f"{scheme}://{host}{target}", "host": host, "path": target.split("?")[0] or "/", "scheme": scheme}
