from __future__ import annotations

import json
from datetime import datetime

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, ConfigDict, Field
from sqlalchemy.ext.asyncio import AsyncSession

from api import serializers
from api.deps import db_session, require_analyst
from database import repository
from parsers import json_parser
from security.redaction import redact_body, redact_headers

router = APIRouter(tags=["responses"])


class ResponseIn(BaseModel):
    model_config = ConfigDict(extra="forbid")

    exchange_id: str
    status_code: int = Field(ge=100, le=599)
    headers: dict[str, str] = Field(default_factory=dict)
    body: str | None = None
    content_type: str | None = None
    duration_ms: float | None = None
    timestamp: datetime | None = None


@router.post("/responses", dependencies=[Depends(require_analyst)])
async def attach_response(payload: ResponseIn, db: AsyncSession = Depends(db_session)):
    headers, warnings = redact_headers(payload.headers)
    content_type = payload.content_type or headers.get("Content-Type", "") or headers.get("content-type", "")
    raw = payload.body.encode("utf-8") if payload.body is not None else None
    kind = json_parser.classify(raw, content_type)
    stored = None
    if kind == "json":
        ok, parsed = json_parser.try_parse_json(raw)
        if ok:
            redacted, body_warnings = redact_body(parsed)
            warnings += body_warnings
            stored = json.dumps(redacted)
        else:
            stored = json_parser.decode_text(raw)
    elif kind in ("text", "form"):
        stored = json_parser.decode_text(raw)
    elif kind == "binary":
        warnings.append("binary response body was not stored as text")

    row = await repository.attach_response(
        db,
        payload.exchange_id,
        {
            "response_status": payload.status_code,
            "response_headers": headers,
            "response_body": stored,
            "response_body_kind": kind,
            "response_size": len(raw or b""),
            "content_type": content_type,
            "duration_ms": payload.duration_ms,
            "redaction_warnings": warnings,
        },
    )
    if row is None:
        raise HTTPException(status_code=404, detail="No request with that exchange_id in this store.")
    return serializers.response_view(row)


@router.get("/sessions/{session_id}/responses", dependencies=[Depends(require_analyst)])
async def list_responses(session_id: str, limit: int = 200, db: AsyncSession = Depends(db_session)):
    rows = await repository.list_exchanges(db, session_id, with_response=True, limit=limit)
    return {"responses": [serializers.response_view(row) for row in rows]}
