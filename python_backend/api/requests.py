from __future__ import annotations

import json
from datetime import datetime
from typing import Literal
from urllib.parse import parse_qs, urlsplit

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, ConfigDict, Field
from sqlalchemy.ext.asyncio import AsyncSession

from api import serializers
from api.deps import db_session, require_analyst
from database import repository
from database.models import utcnow
from parsers import json_parser
from security.redaction import redact_body, redact_headers, redact_query, redact_url

router = APIRouter(tags=["requests"])


class RequestIn(BaseModel):
    model_config = ConfigDict(extra="forbid")

    session_id: str
    exchange_id: str | None = None
    source: Literal["authorized-debug-proxy", "own-app-instrumentation"]
    decryption_status: Literal["decrypted", "plaintext"]
    method: str = Field(min_length=1, max_length=12)
    url: str = Field(min_length=1)
    headers: dict[str, str] = Field(default_factory=dict)
    body: str | None = None
    content_type: str | None = None
    timestamp: datetime | None = None
    duration_ms: float | None = None
    connection_id: str | None = None


def _prepare(payload: RequestIn) -> dict:
    url, warnings = redact_url(payload.url)
    headers, header_warnings = redact_headers(payload.headers)
    warnings += header_warnings
    parts = urlsplit(payload.url)
    query, query_warnings = redact_query({k: v for k, v in parse_qs(parts.query).items()})
    warnings += query_warnings

    content_type = payload.content_type or headers.get("Content-Type", "") or headers.get("content-type", "")
    raw = payload.body.encode("utf-8") if payload.body is not None else None
    kind = json_parser.classify(raw, content_type)
    stored_body = None
    if kind == "json":
        ok, parsed = json_parser.try_parse_json(raw)
        if ok:
            redacted, body_warnings = redact_body(parsed)
            warnings += body_warnings
            stored_body = json.dumps(redacted)
        else:
            stored_body = json_parser.decode_text(raw)
    elif kind in ("text", "form"):
        stored_body = json_parser.decode_text(raw)
    elif kind == "multipart":
        warnings.append("multipart part bodies are not stored; only metadata was kept")
    elif kind == "binary":
        warnings.append("binary request body was not stored as text")

    return {
        "exchange_id": payload.exchange_id or f"ex_{abs(hash(payload.url + payload.method)):016x}",
        "session_id": payload.session_id,
        "kind": "DECRYPTED_HTTP",
        "source": payload.source,
        "decryption_status": payload.decryption_status,
        "method": payload.method.upper(),
        "url": url,
        "host": parts.netloc,
        "path": parts.path or "/",
        "query": query,
        "request_headers": headers,
        "request_body": stored_body,
        "request_body_kind": kind,
        "request_size": len(raw or b""),
        "content_type": content_type,
        "duration_ms": payload.duration_ms,
        "connection_id": payload.connection_id,
        "timestamp": payload.timestamp or utcnow(),
        "redaction_warnings": warnings,
    }


@router.post("/requests", status_code=201, dependencies=[Depends(require_analyst)])
async def create_request(payload: RequestIn, db: AsyncSession = Depends(db_session)):
    if await repository.get_session(db, payload.session_id) is None:
        raise HTTPException(status_code=404, detail="Session not found.")
    row = await repository.upsert_request(db, _prepare(payload))
    return serializers.request_view(row)


@router.get("/sessions/{session_id}/requests", dependencies=[Depends(require_analyst)])
async def list_requests(session_id: str, limit: int = 200, offset: int = 0, db: AsyncSession = Depends(db_session)):
    rows = await repository.list_exchanges(db, session_id, limit=limit, offset=offset)
    return {"total": await repository.count_exchanges(db, session_id),
            "requests": [serializers.request_view(row) for row in rows]}
