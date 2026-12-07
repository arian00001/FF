from __future__ import annotations

from fastapi import APIRouter, Depends, HTTPException
from sqlalchemy.ext.asyncio import AsyncSession

from analyzers import endpoint_analyzer, traffic_analyzer
from api import serializers
from api.deps import db_session, require_analyst
from database import repository

router = APIRouter(prefix="/sessions", tags=["analysis"])


@router.get("/{session_id}/endpoints", dependencies=[Depends(require_analyst)])
async def list_endpoints(session_id: str, db: AsyncSession = Depends(db_session)):
    rows = await repository.list_exchanges(db, session_id, limit=5000)
    return {"endpoints": endpoint_analyzer.group_endpoints([serializers.exchange_row(row) for row in rows])}


@router.get("/{session_id}/statistics", dependencies=[Depends(require_analyst)])
async def statistics(session_id: str, db: AsyncSession = Depends(db_session)):
    if await repository.get_session(db, session_id) is None:
        raise HTTPException(status_code=404, detail="Session not found.")
    rows = await repository.list_exchanges(db, session_id, limit=5000)
    metadata = await repository.traffic_records(db, session_id, limit=5000)
    return traffic_analyzer.statistics(
        [serializers.exchange_row(row) for row in rows],
        [serializers.metadata_view(row) for row in metadata],
    )
