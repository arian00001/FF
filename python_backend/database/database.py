"""Async engine and session factory."""

from __future__ import annotations

import os

from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker, create_async_engine

from database.models import Base

DEFAULT_URL = os.environ.get("ANALYZER_DB_URL", "sqlite+aiosqlite:///./analyzer.db")

_engine = None
_factory: async_sessionmaker[AsyncSession] | None = None


def configure(url: str = DEFAULT_URL) -> async_sessionmaker[AsyncSession]:
    global _engine, _factory
    _engine = create_async_engine(url, future=True)
    _factory = async_sessionmaker(_engine, expire_on_commit=False)
    return _factory


async def init_db(url: str = DEFAULT_URL) -> None:
    factory = configure(url)
    engine = _engine
    async with engine.begin() as conn:
        await conn.run_sync(Base.metadata.create_all)
    return None


def get_factory() -> async_sessionmaker[AsyncSession]:
    if _factory is None:
        configure()
    return _factory


async def get_session() -> AsyncSession:
    async with get_factory()() as session:
        yield session


async def dispose() -> None:
    if _engine is not None:
        await _engine.dispose()
