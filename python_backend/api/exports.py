from __future__ import annotations

import io
import zipfile

from fastapi import APIRouter, Depends, HTTPException
from fastapi.responses import StreamingResponse
from sqlalchemy.ext.asyncio import AsyncSession

from api import serializers
from api.deps import db_session, require_analyst
from database import repository
from export import termux_export

router = APIRouter(prefix="/sessions", tags=["export"])


def _traffic_view(row) -> dict:
    return {
        "kind": row.kind,
        "source": row.source,
        "timestamp": row.timestamp,
        "source_ip": row.source_ip,
        "destination_ip": row.destination_ip,
        "port": row.port,
        "protocol": row.protocol,
        "domain": row.domain,
        "sni": row.sni,
        "alpn": row.alpn,
        "tls_version": row.tls_version,
        "bytes_up": row.bytes_up,
        "bytes_down": row.bytes_down,
        "attribution_confidence": row.attribution_confidence,
        "payload": row.payload,
    }


@router.get("/{session_id}/export/termux", dependencies=[Depends(require_analyst)])
async def export_termux(session_id: str, db: AsyncSession = Depends(db_session)):
    """One zip with every Termux file for this session."""
    session = await repository.get_session(db, session_id)
    if session is None:
        raise HTTPException(status_code=404, detail="Session not found.")

    exchanges = await repository.list_exchanges(db, session_id, limit=5000)
    traffic = await repository.traffic_records(db, session_id, limit=5000)

    requests = []
    for row in exchanges:
        item = serializers.request_view(row)
        item["response"] = (
            {
                "status_code": row.response_status,
                "headers": row.response_headers or {},
                "body": row.response_body,
                "body_kind": row.response_body_kind,
                "size": row.response_size,
                "content_type": getattr(row, "response_content_type", None),
            }
            if row.response_status is not None
            else None
        )
        requests.append(item)

    files = termux_export.build_exports(
        session=serializers.session_view(session),
        requests=requests,
        traffic=[_traffic_view(row) for row in traffic],
    )

    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w", zipfile.ZIP_DEFLATED) as archive:
        for name, content in files.items():
            archive.writestr(name, content)
    buffer.seek(0)
    return StreamingResponse(
        buffer,
        media_type="application/zip",
        headers={"Content-Disposition": f'attachment; filename="termux-{session_id}.zip"'},
    )
