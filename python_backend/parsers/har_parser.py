"""HAR 1.2 import.

Accepts a capture produced by a tool the operator already runs and is authorized
to use (browser devtools, Burp, mitmproxy, Charles). Nothing is decrypted here:
the HAR already contains plaintext, so it is stored as an authorized plaintext
source and marked accordingly.
"""

from __future__ import annotations

import base64
from datetime import datetime
from typing import Any


class HarError(ValueError):
    pass


def _headers(items: Any) -> dict[str, str]:
    out: dict[str, str] = {}
    for item in items or []:
        if isinstance(item, dict) and "name" in item:
            out[str(item["name"])] = str(item.get("value", ""))
    return out


def _timestamp(value: Any) -> datetime | None:
    if not isinstance(value, str):
        return None
    try:
        return datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        return None


def _response_body(content: dict[str, Any]) -> str | None:
    text = content.get("text")
    if not isinstance(text, str):
        return None
    if content.get("encoding") != "base64":
        return text
    try:
        decoded = base64.b64decode(text, validate=True)
    except ValueError:
        return None
    try:
        return decoded.decode("utf-8")
    except UnicodeDecodeError:
        # genuine binary payload: keep the size, not the bytes
        return None


def parse(document: dict[str, Any]) -> tuple[list[dict[str, Any]], dict[str, int]]:
    if not isinstance(document, dict):
        raise HarError("HAR root must be a JSON object")
    log = document.get("log")
    if not isinstance(log, dict) or not isinstance(log.get("entries"), list):
        raise HarError("not a HAR document: log.entries is missing")
    entries: list[dict[str, Any]] = []
    skipped = 0
    for entry in log["entries"]:
        if not isinstance(entry, dict):
            skipped += 1
            continue
        request = entry.get("request") or {}
        url = request.get("url")
        method = request.get("method")
        if not url or not method:
            skipped += 1
            continue
        post = request.get("postData") or {}
        response = entry.get("response") or {}
        content = response.get("content") or {}
        entries.append(
            {
                "method": str(method),
                "url": str(url),
                "headers": _headers(request.get("headers")),
                "body": post.get("text") if isinstance(post.get("text"), str) else None,
                "timestamp": _timestamp(entry.get("startedDateTime")),
                "duration_ms": entry.get("time") if isinstance(entry.get("time"), (int, float)) else None,
                "response": (
                    {
                        "status_code": int(response.get("status") or 0),
                        "headers": _headers(response.get("headers")),
                        "body": _response_body(content),
                        "content_type": content.get("mimeType"),
                        "size": content.get("size"),
                    }
                    if response.get("status")
                    else None
                ),
            }
        )
    return entries, {"skipped": skipped, "total": len(entries)}
