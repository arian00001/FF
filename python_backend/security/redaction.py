"""Redaction runs before anything is stored or sent to the model."""

from __future__ import annotations

import re
from typing import Any
from urllib.parse import parse_qsl, urlencode, urlsplit, urlunsplit

REDACTED = "[REDACTED]"

SENSITIVE_HEADERS = {
    "authorization",
    "proxy-authorization",
    "cookie",
    "set-cookie",
    "x-api-key",
    "x-auth-token",
    "x-csrf-token",
    "x-session-id",
}

SENSITIVE_KEY = re.compile(
    r"(pass(word|wd)?|secret|token|api[-_]?key|auth|credential|session|otp|pin|signature|bearer)",
    re.IGNORECASE,
)


def redact_headers(headers: dict[str, Any] | None) -> tuple[dict[str, str], list[str]]:
    out: dict[str, str] = {}
    warnings: list[str] = []
    for key, value in (headers or {}).items():
        name = str(key)
        if name.lower() in SENSITIVE_HEADERS or SENSITIVE_KEY.search(name):
            out[name] = REDACTED
            warnings.append(f"header redacted: {name}")
        else:
            out[name] = str(value)
    return out, warnings


def redact_body(value: Any, path: str = "$") -> tuple[Any, list[str]]:
    warnings: list[str] = []
    if isinstance(value, dict):
        out: dict[str, Any] = {}
        for key, item in value.items():
            child = f"{path}.{key}"
            if SENSITIVE_KEY.search(str(key)):
                out[key] = REDACTED
                warnings.append(f"field redacted: {child}")
            else:
                redacted, nested = redact_body(item, child)
                out[key] = redacted
                warnings.extend(nested)
        return out, warnings
    if isinstance(value, list):
        items = []
        for index, item in enumerate(value):
            redacted, nested = redact_body(item, f"{path}[{index}]")
            items.append(redacted)
            warnings.extend(nested)
        return items, warnings
    return value, warnings


def redact_query(query: dict[str, Any] | None) -> tuple[dict[str, Any], list[str]]:
    warnings: list[str] = []
    out: dict[str, Any] = {}
    for key, value in (query or {}).items():
        if SENSITIVE_KEY.search(str(key)):
            out[key] = REDACTED
            warnings.append(f"query parameter redacted: {key}")
        else:
            out[key] = value
    return out, warnings


def redact_url(url: str) -> tuple[str, list[str]]:
    parts = urlsplit(url)
    if not parts.query:
        return url, []
    pairs = parse_qsl(parts.query, keep_blank_values=True)
    warnings: list[str] = []
    safe: list[tuple[str, str]] = []
    for key, value in pairs:
        if SENSITIVE_KEY.search(key):
            safe.append((key, REDACTED))
            warnings.append(f"query parameter redacted: {key}")
        else:
            safe.append((key, value))
    rebuilt = urlunsplit((parts.scheme, parts.netloc, parts.path, urlencode(safe), parts.fragment))
    return rebuilt, warnings
