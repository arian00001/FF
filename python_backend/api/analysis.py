from __future__ import annotations

from fastapi import APIRouter, Depends, HTTPException
from sqlalchemy.ext.asyncio import AsyncSession

from ai import gemini_engine, prompt_builder
from analyzers import traffic_analyzer
from api import serializers
from api.deps import db_session, require_analyst
from database import repository

router = APIRouter(prefix="/sessions", tags=["analysis"])


@router.post("/{session_id}/analyze", dependencies=[Depends(require_analyst)])
async def analyze(session_id: str, db: AsyncSession = Depends(db_session)):
    if await repository.get_session(db, session_id) is None:
        raise HTTPException(status_code=404, detail="Session not found.")
    rows = await repository.list_exchanges(db, session_id, limit=5000)
    metadata = await repository.traffic_records(db, session_id, limit=5000)
    exchange_rows = [serializers.exchange_row(row) for row in rows]
    stats = traffic_analyzer.statistics(exchange_rows, [serializers.metadata_view(row) for row in metadata])
    if not exchange_rows:
        raise HTTPException(
            status_code=409,
            detail="No stored plaintext records to analyse. Packet metadata alone cannot be analysed as HTTP.",
        )
    prompt = prompt_builder.build(stats, exchange_rows)
    try:
        result = gemini_engine.analyse(prompt)
    except gemini_engine.GeminiUnavailable as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
    row = await repository.add_analysis(
        db,
        session_id=session_id,
        model=result["model"],
        evidence_count=len(exchange_rows),
        content=result["content"],
    )
    return serializers.analysis_view(row)


@router.get("/{session_id}/analyses", dependencies=[Depends(require_analyst)])
async def list_analyses(session_id: str, db: AsyncSession = Depends(db_session)):
    rows = await repository.list_analyses(db, session_id)
    return {"analyses": [serializers.analysis_view(row) for row in rows]}
