from __future__ import annotations

from fastapi import Depends, Header, HTTPException, Request
from sqlalchemy.ext.asyncio import AsyncSession

from database.database import get_session
from security.authorization import allow_request


async def db_session() -> AsyncSession:
    async for session in get_session():
        yield session


async def require_analyst(
    request: Request, x_analyzer_token: str | None = Header(default=None)
) -> None:
    host = request.client.host if request.client else None
    if not allow_request(host, x_analyzer_token):
        raise HTTPException(status_code=401, detail="Analyst token required for non-local access.")
