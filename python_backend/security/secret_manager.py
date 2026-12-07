"""Secret access and secret-safe persistence helpers."""

from __future__ import annotations

import hashlib
import os

KEYLOG_LABELS = {
    "CLIENT_RANDOM",
    "CLIENT_HANDSHAKE_TRAFFIC_SECRET",
    "SERVER_HANDSHAKE_TRAFFIC_SECRET",
    "CLIENT_TRAFFIC_SECRET_0",
    "SERVER_TRAFFIC_SECRET_0",
    "EXPORTER_SECRET",
}


def gemini_api_key() -> str | None:
    value = os.environ.get("GEMINI_API_KEY", "").strip()
    return value or None


def api_token() -> str | None:
    value = os.environ.get("ANALYZER_API_TOKEN", "").strip()
    return value or None


def fingerprint(secret: str) -> str:
    """Stable short fingerprint. The full secret is never stored."""
    digest = hashlib.sha256(secret.encode("utf-8")).hexdigest()
    return digest[:16]


def describe_secret_line(line: str) -> dict[str, str] | None:
    parts = line.strip().split()
    if len(parts) < 3:
        return None
    label = parts[0]
    if label not in KEYLOG_LABELS:
        return None
    secret = parts[-1]
    if len(secret) < 32 or any(c not in "0123456789abcdefABCDEF" for c in secret):
        return None
    return {"label": label, "length": str(len(secret) // 2), "fingerprint": fingerprint(secret)}
