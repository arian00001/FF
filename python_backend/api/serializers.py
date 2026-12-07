from __future__ import annotations

from typing import Any

from database.models import AnalysisResult, CaptureSession, HttpExchange, TrafficRecord


def session_view(row: CaptureSession) -> dict[str, Any]:
    return {
        "session_id": row.id,
        "label": row.label,
        "target_package": row.target_package,
        "authorized_by": row.authorized_by,
        "authorization_note": row.authorization_note,
        "status": row.status,
        "created_at": row.created_at,
        "closed_at": row.closed_at,
    }


def request_view(row: HttpExchange) -> dict[str, Any]:
    return {
        "exchange_id": row.exchange_id,
        "session_id": row.session_id,
        "kind": row.kind,
        "source": row.source,
        "decryption_status": row.decryption_status,
        "method": row.method,
        "url": row.url,
        "host": row.host,
        "path": row.path,
        "query": row.query or {},
        "headers": row.request_headers or {},
        "body": row.request_body,
        "body_kind": row.request_body_kind,
        "request_size": row.request_size,
        "content_type": row.content_type,
        "duration_ms": row.duration_ms,
        "connection_id": row.connection_id,
        "timestamp": row.timestamp,
        "has_response": row.response_status is not None,
        "redaction_warnings": row.redaction_warnings or [],
    }


def response_view(row: HttpExchange) -> dict[str, Any]:
    return {
        "exchange_id": row.exchange_id,
        "session_id": row.session_id,
        "method": row.method,
        "url": row.url,
        "path": row.path,
        "status_code": row.response_status,
        "headers": row.response_headers or {},
        "body": row.response_body,
        "body_kind": row.response_body_kind,
        "response_size": row.response_size,
        "content_type": row.content_type,
        "duration_ms": row.duration_ms,
        "timestamp": row.timestamp,
        "source": row.source,
        "decryption_status": row.decryption_status,
    }


def exchange_row(row: HttpExchange) -> dict[str, Any]:
    return {
        "exchange_id": row.exchange_id,
        "method": row.method,
        "url": row.url,
        "path": row.path,
        "host": row.host,
        "content_type": row.content_type,
        "duration_ms": row.duration_ms,
        "request_size": row.request_size,
        "response_size": row.response_size,
        "response_status": row.response_status,
        "source": row.source,
        "decryption_status": row.decryption_status,
        "request_body_kind": row.request_body_kind,
        "request_body": row.request_body,
        "response_body": row.response_body,
        "redaction_warnings": row.redaction_warnings or [],
        "timestamp": row.timestamp,
    }


def metadata_view(row: TrafficRecord) -> dict[str, Any]:
    return {
        "kind": row.kind,
        "source": row.source,
        "protocol": row.protocol,
        "domain": row.domain,
        "sni": row.sni,
        "alpn": row.alpn,
        "tls_version": row.tls_version,
        "bytes_up": row.bytes_up,
        "bytes_down": row.bytes_down,
        "attribution_confidence": row.attribution_confidence,
        "timestamp": row.timestamp,
    }


def analysis_view(row: AnalysisResult) -> dict[str, Any]:
    return {
        "id": row.id,
        "session_id": row.session_id,
        "created_at": row.created_at,
        "model": row.model,
        "evidence_count": row.evidence_count,
        "content": row.content,
    }
