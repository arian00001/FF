from __future__ import annotations

from datetime import datetime
from typing import Literal

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, ConfigDict, Field
from sqlalchemy.ext.asyncio import AsyncSession

from api import exchange_builder, serializers
from api.deps import db_session, require_analyst
from database import repository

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
    return exchange_builder.build_request(
        session_id=payload.session_id,
        exchange_id=payload.exchange_id,
        source=payload.source,
        decryption_status=payload.decryption_status,
        method=payload.method,
        url=payload.url,
        headers=payload.headers,
        body=payload.body,
        content_type=payload.content_type,
        timestamp=payload.timestamp,
        duration_ms=payload.duration_ms,
        connection_id=payload.connection_id,
    )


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
