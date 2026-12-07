from __future__ import annotations

from datetime import datetime
from typing import Any, Literal

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, ConfigDict, Field
from sqlalchemy.ext.asyncio import AsyncSession

from api.deps import db_session, require_analyst
from capture.packet_ingestion import IngestionError, normalise
from database import repository
from database.models import utcnow

router = APIRouter(prefix="/traffic", tags=["traffic"])


class MetadataRecord(BaseModel):
    model_config = ConfigDict(extra="forbid")

    kind: Literal["PACKET_METADATA", "TLS_METADATA", "APP_DEBUG_LOG"]
    source: str = "android-vpn"
    timestamp: datetime | None = None
    source_ip: str | None = None
    destination_ip: str | None = None
    port: int | None = None
    protocol: str | None = None
    domain: str | None = None
    sni: str | None = None
    alpn: str | None = None
    tls_version: str | None = None
    bytes_up: int = 0
    bytes_down: int = 0
    attribution_confidence: str | None = None
    payload: dict[str, Any] = Field(default_factory=dict)


class MetadataBatch(BaseModel):
    model_config = ConfigDict(extra="forbid")

    session_id: str
    records: list[MetadataRecord] = Field(min_length=1, max_length=500)


@router.post("/metadata", status_code=201, dependencies=[Depends(require_analyst)])
async def ingest_metadata(payload: MetadataBatch, db: AsyncSession = Depends(db_session)):
    if await repository.get_session(db, payload.session_id) is None:
        raise HTTPException(status_code=404, detail="Session not found.")
    prepared = []
    for record in payload.records:
        raw = record.model_dump()
        try:
            clean = normalise(raw)
        except IngestionError as exc:
            raise HTTPException(status_code=422, detail=str(exc)) from exc
        clean["timestamp"] = clean["timestamp"] or utcnow()
        prepared.append(clean)
    stored = await repository.add_traffic_records(db, payload.session_id, prepared)
    return {"stored": stored, "kind_scope": "metadata only"}


@router.get("/metadata/{session_id}", dependencies=[Depends(require_analyst)])
async def list_metadata(session_id: str, db: AsyncSession = Depends(db_session)):
    rows = await repository.traffic_records(db, session_id)
    return {"records": [serializers_metadata(row) for row in rows]}


def serializers_metadata(row):
    from api.serializers import metadata_view

    return metadata_view(row)
