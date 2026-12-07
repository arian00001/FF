"""FF Network Analyzer — authorized API traffic analyzer backend.

Run:  uvicorn main:app --host 127.0.0.1 --port 8000
"""

from __future__ import annotations

import os
from contextlib import asynccontextmanager

from fastapi import FastAPI

from ai import gemini_engine
from api import analysis, endpoints, exports, imports, requests, responses, sessions, traffic
from database.database import DEFAULT_URL, dispose, init_db

VERSION = "1.0.0"


def create_app(db_url: str | None = None) -> FastAPI:
    url = db_url or DEFAULT_URL

    @asynccontextmanager
    async def lifespan(_: FastAPI):
        await init_db(url)
        yield
        await dispose()

    app = FastAPI(
        title="FF Network Analyzer API",
        version=VERSION,
        description="Authorized raw API traffic analysis. Metadata is never presented as decoded HTTP.",
        lifespan=lifespan,
    )

    @app.get("/api/v1/health")
    async def health():
        return {
            "status": "ok",
            "version": VERSION,
            "database": "configured" if url else "missing",
            "gemini_configured": gemini_engine.is_configured(),
            "analyst_token_configured": bool(os.environ.get("ANALYZER_API_TOKEN", "").strip()),
        }

    for module in (sessions, traffic, requests, responses, imports, exports, endpoints, analysis):
        app.include_router(module.router, prefix="/api/v1")

    return app


app = create_app()
