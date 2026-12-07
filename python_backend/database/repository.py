"""All persistence goes through here so the routers stay thin."""

from __future__ import annotations

from typing import Any

from sqlalchemy import delete, func, select
from sqlalchemy.ext.asyncio import AsyncSession

from database.models import AnalysisResult, CaptureSession, HttpExchange, TrafficRecord, utcnow


async def create_session(db: AsyncSession, **fields: Any) -> CaptureSession:
    row = CaptureSession(**fields)
    db.add(row)
    await db.commit()
    await db.refresh(row)
    return row


async def get_session(db: AsyncSession, session_id: str) -> CaptureSession | None:
    return await db.get(CaptureSession, session_id)


async def list_sessions(db: AsyncSession, limit: int = 50) -> list[CaptureSession]:
    rows = await db.execute(select(CaptureSession).order_by(CaptureSession.created_at.desc()).limit(limit))
    return list(rows.scalars())


async def close_session(db: AsyncSession, session_id: str) -> CaptureSession | None:
    row = await db.get(CaptureSession, session_id)
    if row is None:
        return None
    row.status = "closed"
    row.closed_at = utcnow()
    await db.commit()
    await db.refresh(row)
    return row


async def add_traffic_records(db: AsyncSession, session_id: str, records: list[dict[str, Any]]) -> int:
    for record in records:
        db.add(TrafficRecord(session_id=session_id, **record))
    await db.commit()
    return len(records)


async def traffic_records(
    db: AsyncSession, session_id: str, kind: str | None = None, limit: int = 500
) -> list[TrafficRecord]:
    stmt = select(TrafficRecord).where(TrafficRecord.session_id == session_id)
    if kind:
        stmt = stmt.where(TrafficRecord.kind == kind)
    rows = await db.execute(stmt.order_by(TrafficRecord.timestamp.desc()).limit(limit))
    return list(rows.scalars())


async def upsert_request(db: AsyncSession, payload: dict[str, Any]) -> HttpExchange:
    existing = await db.get(HttpExchange, payload["exchange_id"])
    if existing is None:
        existing = HttpExchange(**payload)
        db.add(existing)
    else:
        for key, value in payload.items():
            setattr(existing, key, value)
    await db.commit()
    await db.refresh(existing)
    return existing


async def attach_response(db: AsyncSession, exchange_id: str, payload: dict[str, Any]) -> HttpExchange | None:
    row = await db.get(HttpExchange, exchange_id)
    if row is None:
        return None
    for key, value in payload.items():
        setattr(row, key, value)
    await db.commit()
    await db.refresh(row)
    return row


async def list_exchanges(
    db: AsyncSession, session_id: str, *, with_response: bool | None = None, limit: int = 500, offset: int = 0
) -> list[HttpExchange]:
    stmt = select(HttpExchange).where(HttpExchange.session_id == session_id)
    if with_response is True:
        stmt = stmt.where(HttpExchange.response_status.is_not(None))
    elif with_response is False:
        stmt = stmt.where(HttpExchange.response_status.is_(None))
    rows = await db.execute(stmt.order_by(HttpExchange.timestamp.asc()).limit(limit).offset(offset))
    return list(rows.scalars())


async def count_exchanges(db: AsyncSession, session_id: str) -> int:
    rows = await db.execute(
        select(func.count()).select_from(HttpExchange).where(HttpExchange.session_id == session_id)
    )
    return int(rows.scalar_one())


async def add_analysis(db: AsyncSession, **fields: Any) -> AnalysisResult:
    row = AnalysisResult(**fields)
    db.add(row)
    await db.commit()
    await db.refresh(row)
    return row


async def list_analyses(db: AsyncSession, session_id: str, limit: int = 20) -> list[AnalysisResult]:
    rows = await db.execute(
        select(AnalysisResult)
        .where(AnalysisResult.session_id == session_id)
        .order_by(AnalysisResult.created_at.desc())
        .limit(limit)
    )
    return list(rows.scalars())


async def purge_session(db: AsyncSession, session_id: str) -> None:
    await db.execute(delete(TrafficRecord).where(TrafficRecord.session_id == session_id))
    await db.execute(delete(HttpExchange).where(HttpExchange.session_id == session_id))
    await db.execute(delete(AnalysisResult).where(AnalysisResult.session_id == session_id))
    await db.commit()
