from __future__ import annotations

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field
from sqlalchemy.ext.asyncio import AsyncSession

from api import serializers
from api.deps import db_session, require_analyst
from capture import session_manager
from database import repository
from security.authorization import AuthorizationError

router = APIRouter(prefix="/sessions", tags=["sessions"])


class SessionCreate(BaseModel):
    label: str = ""
    target_package: str = Field(min_length=1, max_length=200)
    authorized_by: str = Field(min_length=1, max_length=200)
    authorization_note: str = ""
    authorization_confirmed: bool


@router.post("", status_code=201, dependencies=[Depends(require_analyst)])
async def create_session(payload: SessionCreate, db: AsyncSession = Depends(db_session)):
    try:
        row = await session_manager.open_session(
            db,
            label=payload.label,
            target_package=payload.target_package,
            authorized_by=payload.authorized_by,
            authorization_note=payload.authorization_note,
            confirmed=payload.authorization_confirmed,
        )
    except AuthorizationError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    return serializers.session_view(row)


@router.get("", dependencies=[Depends(require_analyst)])
async def list_sessions(db: AsyncSession = Depends(db_session)):
    rows = await repository.list_sessions(db)
    return {"sessions": [serializers.session_view(row) for row in rows]}


@router.get("/{session_id}", dependencies=[Depends(require_analyst)])
async def get_session(session_id: str, db: AsyncSession = Depends(db_session)):
    row = await repository.get_session(db, session_id)
    if row is None:
        raise HTTPException(status_code=404, detail="Session not found.")
    return serializers.session_view(row)


@router.post("/{session_id}/close", dependencies=[Depends(require_analyst)])
async def close_session(session_id: str, db: AsyncSession = Depends(db_session)):
    row = await repository.close_session(db, session_id)
    if row is None:
        raise HTTPException(status_code=404, detail="Session not found.")
    return serializers.session_view(row)
