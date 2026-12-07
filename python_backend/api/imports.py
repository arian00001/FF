from __future__ import annotations

import json

from fastapi import APIRouter, Depends, HTTPException, Request
from sqlalchemy.ext.asyncio import AsyncSession

from api import exchange_builder
from api.deps import db_session, require_analyst
from database import repository
from parsers import har_parser

router = APIRouter(prefix="/sessions", tags=["import"])


@router.post("/{session_id}/import/har", dependencies=[Depends(require_analyst)])
async def import_har(session_id: str, request: Request, db: AsyncSession = Depends(db_session)):
    """Accepts a raw HAR file as the request body.

        curl --data-binary @capture.har -H "Content-Type: application/json" \
             http://127.0.0.1:8000/api/v1/sessions/$SID/import/har
    """
    if await repository.get_session(db, session_id) is None:
        raise HTTPException(status_code=404, detail="Session not found.")
    raw = await request.body()
    if not raw:
        raise HTTPException(status_code=400, detail="Empty body: send the HAR file as the request body.")
    try:
        document = json.loads(raw)
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=f"Body is not valid JSON: {exc}") from exc
    try:
        entries, counts = har_parser.parse(document)
    except har_parser.HarError as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc
    if not entries:
        raise HTTPException(status_code=422, detail="No usable entries found in the HAR.")

    with_response = 0
    for entry in entries:
        row = exchange_builder.build_request(
            session_id=session_id,
            source="har-import",
            decryption_status="plaintext",
            method=entry["method"],
            url=entry["url"],
            headers=entry["headers"],
            body=entry["body"],
            timestamp=entry["timestamp"],
            duration_ms=entry["duration_ms"],
        )
        await repository.upsert_request(db, row)
        response = entry["response"]
        if response:
            fields = exchange_builder.build_response(
                headers=response["headers"], body=response["body"], content_type=response["content_type"]
            )
            fields["response_status"] = response["status_code"]
            if entry["duration_ms"] is not None:
                fields["duration_ms"] = entry["duration_ms"]
            await repository.attach_response(db, row["exchange_id"], fields)
            with_response += 1

    return {"imported": len(entries), "with_response": with_response, "skipped": counts["skipped"]}
