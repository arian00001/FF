"""Builds a storable exchange from plaintext that already exists.

Shared by the live /requests endpoint and by HAR import so redaction and body
classification can never diverge between the two paths.
"""

from __future__ import annotations

import json
import uuid
from datetime import datetime
from typing import Any
from urllib.parse import parse_qs, urlsplit

from database.models import utcnow
from parsers import json_parser
from security.redaction import redact_body, redact_headers, redact_query, redact_url


def _classify_and_redact(body: str | None, content_type: str, warnings: list[str]) -> tuple[str | None, str]:
    raw = body.encode("utf-8") if body is not None else None
    kind = json_parser.classify(raw, content_type)
    stored: str | None = None
    if kind == "json":
        ok, parsed = json_parser.try_parse_json(raw)
        if ok:
            redacted, body_warnings = redact_body(parsed)
            warnings.extend(body_warnings)
            stored = json.dumps(redacted)
        else:
            stored = json_parser.decode_text(raw)
    elif kind in ("text", "form"):
        stored = json_parser.decode_text(raw)
    elif kind == "multipart":
        warnings.append("multipart part bodies are not stored; only metadata was kept")
    elif kind == "binary":
        warnings.append("binary body was not stored as text")
    return stored, kind


def build_request(
    *,
    session_id: str,
    source: str,
    decryption_status: str,
    method: str,
    url: str,
    headers: dict[str, str] | None = None,
    body: str | None = None,
    content_type: str | None = None,
    timestamp: datetime | None = None,
    duration_ms: float | None = None,
    connection_id: str | None = None,
    exchange_id: str | None = None,
) -> dict[str, Any]:
    safe_url, warnings = redact_url(url)
    safe_headers, header_warnings = redact_headers(headers)
    warnings.extend(header_warnings)
    parts = urlsplit(url)
    query, query_warnings = redact_query(dict(parse_qs(parts.query)))
    warnings.extend(query_warnings)

    resolved_type = content_type or safe_headers.get("Content-Type", "") or safe_headers.get("content-type", "")
    stored_body, kind = _classify_and_redact(body, resolved_type, warnings)

    return {
        "exchange_id": exchange_id or f"ex_{uuid.uuid4().hex[:16]}",
        "session_id": session_id,
        "kind": "DECRYPTED_HTTP",
        "source": source,
        "decryption_status": decryption_status,
        "method": method.upper(),
        "url": safe_url,
        "host": parts.netloc,
        "path": parts.path or "/",
        "query": query,
        "request_headers": safe_headers,
        "request_body": stored_body,
        "request_body_kind": kind,
        "request_size": len(body.encode("utf-8")) if body else 0,
        "content_type": resolved_type,
        "duration_ms": duration_ms,
        "connection_id": connection_id,
        "timestamp": timestamp or utcnow(),
        "redaction_warnings": warnings,
    }


def build_response(
    *, headers: dict[str, str] | None, body: str | None, content_type: str | None = None
) -> dict[str, Any]:
    warnings: list[str] = []
    safe_headers, header_warnings = redact_headers(headers)
    warnings.extend(header_warnings)
    resolved_type = content_type or safe_headers.get("Content-Type", "") or safe_headers.get("content-type", "")
    stored_body, kind = _classify_and_redact(body, resolved_type, warnings)
    return {
        "response_headers": safe_headers,
        "response_body": stored_body,
        "response_body_kind": kind,
        "response_size": len(body.encode("utf-8")) if body else 0,
        "content_type": resolved_type,
        "redaction_warnings": warnings,
    }
