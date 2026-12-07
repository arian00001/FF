"""Body classification. Binary content is never assumed to be JSON."""

from __future__ import annotations

import json
import re
from typing import Any

TEXT_CONTENT_TYPES = (
    "application/json",
    "application/ld+json",
    "application/x-www-form-urlencoded",
    "application/xml",
    "text/",
    "application/javascript",
    "application/graphql",
)

MULTIPART_NAME = re.compile(r'name="([^"]*)"', re.IGNORECASE)


def decode_text(data: bytes | None) -> str | None:
    if not data:
        return None
    try:
        return data.decode("utf-8")
    except UnicodeDecodeError:
        return None


def classify(data: bytes | None, content_type: str = "") -> str:
    if not data:
        return "empty"
    base = (content_type or "").split(";")[0].strip().lower()
    if base == "application/json" or base.endswith("+json"):
        return "json" if try_parse_json(data)[0] else "text"
    if base == "application/x-www-form-urlencoded":
        return "form"
    if base.startswith("multipart/"):
        return "multipart"
    if base.startswith("text/") or any(base.startswith(t) for t in TEXT_CONTENT_TYPES):
        return "text"
    if decode_text(data) is not None and try_parse_json(data)[0]:
        return "json"
    return "binary"


def try_parse_json(data: bytes | str | None) -> tuple[bool, Any]:
    if data is None:
        return False, None
    try:
        text = data.decode("utf-8") if isinstance(data, bytes) else data
        return True, json.loads(text)
    except (UnicodeDecodeError, ValueError):
        return False, None


def parse_form(data: bytes | None) -> dict[str, list[str]]:
    from urllib.parse import parse_qs

    text = decode_text(data) or ""
    return {key: values for key, values in parse_qs(text, keep_blank_values=True).items()}


def parse_multipart_metadata(content_type: str, data: bytes | None) -> list[dict]:
    """Part names, declared content types and sizes only. Part bodies are not stored."""
    boundary = ""
    for piece in (content_type or "").split(";"):
        piece = piece.strip()
        if piece.lower().startswith("boundary="):
            boundary = piece.split("=", 1)[1].strip('"')
    if not boundary or not data:
        return []
    parts = data.split(b"--" + boundary.encode())
    out: list[dict] = []
    for part in parts:
        if not part or part in (b"--\r\n", b"--"):
            continue
        head, _, body = part.partition(b"\r\n\r\n")
        header_text = head.decode("latin-1", errors="replace")
        name = MULTIPART_NAME.search(header_text)
        declared = ""
        for line in header_text.splitlines():
            if line.lower().startswith("content-type:"):
                declared = line.split(":", 1)[1].strip()
        out.append(
            {
                "name": name.group(1) if name else "",
                "content_type": declared,
                "size": max(len(body.rstrip(b"\r\n")), 0),
            }
        )
    return out
