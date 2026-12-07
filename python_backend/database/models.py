"""Storage model. Every table keeps the record kind so metadata can never be
mistaken for decoded HTTP content."""

from __future__ import annotations

from datetime import datetime, timezone
from typing import Any

from sqlalchemy import JSON, DateTime, Float, ForeignKey, Index, Integer, String, Text
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column

RECORD_KINDS = ("PACKET_METADATA", "TLS_METADATA", "DECRYPTED_HTTP", "APP_DEBUG_LOG")
PLAINTEXT_SOURCES = ("authorized-debug-proxy", "own-app-instrumentation", "har-import")


def utcnow() -> datetime:
    return datetime.now(timezone.utc)


class Base(DeclarativeBase):
    pass


class CaptureSession(Base):
    __tablename__ = "sessions"

    id: Mapped[str] = mapped_column(String(64), primary_key=True)
    label: Mapped[str] = mapped_column(String(200), default="")
    target_package: Mapped[str] = mapped_column(String(200), default="")
    authorized_by: Mapped[str] = mapped_column(String(200), default="")
    authorization_note: Mapped[str] = mapped_column(Text, default="")
    status: Mapped[str] = mapped_column(String(20), default="active")
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow)
    closed_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)


class TrafficRecord(Base):
    __tablename__ = "traffic_records"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    session_id: Mapped[str] = mapped_column(ForeignKey("sessions.id"), index=True)
    kind: Mapped[str] = mapped_column(String(24), index=True)
    source: Mapped[str] = mapped_column(String(40))
    timestamp: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow)
    source_ip: Mapped[str | None] = mapped_column(String(64), nullable=True)
    destination_ip: Mapped[str | None] = mapped_column(String(64), nullable=True)
    port: Mapped[int | None] = mapped_column(Integer, nullable=True)
    protocol: Mapped[str | None] = mapped_column(String(16), nullable=True)
    domain: Mapped[str | None] = mapped_column(String(255), nullable=True)
    sni: Mapped[str | None] = mapped_column(String(255), nullable=True)
    alpn: Mapped[str | None] = mapped_column(String(64), nullable=True)
    tls_version: Mapped[str | None] = mapped_column(String(16), nullable=True)
    bytes_up: Mapped[int] = mapped_column(Integer, default=0)
    bytes_down: Mapped[int] = mapped_column(Integer, default=0)
    attribution_confidence: Mapped[str | None] = mapped_column(String(16), nullable=True)
    payload: Mapped[dict[str, Any] | None] = mapped_column(JSON, nullable=True)


class HttpExchange(Base):
    """One request with its optional response. Plaintext columns stay empty when no
    authorized plaintext source exists."""

    __tablename__ = "http_exchanges"

    exchange_id: Mapped[str] = mapped_column(String(64), primary_key=True)
    session_id: Mapped[str] = mapped_column(ForeignKey("sessions.id"), index=True)
    kind: Mapped[str] = mapped_column(String(24), default="DECRYPTED_HTTP")
    source: Mapped[str] = mapped_column(String(40))
    decryption_status: Mapped[str] = mapped_column(String(24), default="decrypted")
    method: Mapped[str] = mapped_column(String(12))
    url: Mapped[str] = mapped_column(Text)
    host: Mapped[str] = mapped_column(String(255), default="")
    path: Mapped[str] = mapped_column(Text, default="/")
    query: Mapped[dict[str, Any] | None] = mapped_column(JSON, nullable=True)
    request_headers: Mapped[dict[str, Any] | None] = mapped_column(JSON, nullable=True)
    request_body: Mapped[str | None] = mapped_column(Text, nullable=True)
    request_body_kind: Mapped[str] = mapped_column(String(16), default="empty")
    request_size: Mapped[int] = mapped_column(Integer, default=0)
    response_status: Mapped[int | None] = mapped_column(Integer, nullable=True, index=True)
    response_headers: Mapped[dict[str, Any] | None] = mapped_column(JSON, nullable=True)
    response_body: Mapped[str | None] = mapped_column(Text, nullable=True)
    response_body_kind: Mapped[str] = mapped_column(String(16), default="empty")
    response_size: Mapped[int] = mapped_column(Integer, default=0)
    content_type: Mapped[str] = mapped_column(String(160), default="")
    duration_ms: Mapped[float | None] = mapped_column(Float, nullable=True)
    connection_id: Mapped[str | None] = mapped_column(String(80), nullable=True)
    timestamp: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, index=True)
    redaction_warnings: Mapped[list[str] | None] = mapped_column(JSON, nullable=True)


class AnalysisResult(Base):
    __tablename__ = "analysis_results"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    session_id: Mapped[str] = mapped_column(ForeignKey("sessions.id"), index=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow)
    model: Mapped[str] = mapped_column(String(60))
    evidence_count: Mapped[int] = mapped_column(Integer, default=0)
    content: Mapped[dict[str, Any] | None] = mapped_column(JSON, nullable=True)


Index("ix_http_session_time", HttpExchange.session_id, HttpExchange.timestamp)
