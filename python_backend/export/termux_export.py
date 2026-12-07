"""Termux export bundle.

Turns one stored session into the flat files the Termux scripts read. Only data
that is actually in the database is written: a field that was never captured
stays absent, an encrypted payload stays marked encrypted, and nothing is
synthesised to fill a gap.
"""

from __future__ import annotations

import io
import json
import re
import zipfile
from collections import Counter
from datetime import datetime, timezone
from typing import Any, Iterable

_ID_SEGMENT = re.compile(r"^(?:\d+|[0-9a-fA-F]{8}-[0-9a-fA-F-]{20,}|[0-9a-fA-F]{16,})$")


def iso(value: Any) -> str | None:
    if value is None:
        return None
    if isinstance(value, str):
        return value
    if value.tzinfo is None:
        value = value.replace(tzinfo=timezone.utc)
    return value.astimezone(timezone.utc).isoformat().replace("+00:00", "Z")


def path_template(path: str | None) -> str:
    segments = (path or "/").split("/")
    return "/".join("{id}" if _ID_SEGMENT.match(part) else part for part in segments) or "/"


def endpoint_key(method: str | None, path: str | None) -> str:
    return f"{(method or 'GET').upper()} {path_template(path)}"


def _percentile(values: list[float], fraction: float) -> float | None:
    if not values:
        return None
    ordered = sorted(values)
    index = min(len(ordered) - 1, max(0, int(round(fraction * (len(ordered) - 1)))))
    return round(ordered[index], 1)


def build_inventory(requests: Iterable[dict[str, Any]]) -> list[dict[str, Any]]:
    groups: dict[str, dict[str, Any]] = {}
    for row in requests:
        key = endpoint_key(row.get("method"), row.get("path"))
        group = groups.setdefault(
            key,
            {
                "method": (row.get("method") or "GET").upper(),
                "path_template": path_template(row.get("path")),
                "hosts": set(),
                "count": 0,
                "statuses": Counter(),
                "durations": [],
                "content_types": Counter(),
                "sources": Counter(),
                "with_request_body": 0,
                "with_response": 0,
                "sample_url": row.get("url"),
            },
        )
        group["count"] += 1
        if row.get("host"):
            group["hosts"].add(row["host"])
        if row.get("body"):
            group["with_request_body"] += 1
        if row.get("content_type"):
            group["content_types"][row["content_type"]] += 1
        if row.get("source"):
            group["sources"][row["source"]] += 1
        if isinstance(row.get("duration_ms"), (int, float)):
            group["durations"].append(float(row["duration_ms"]))
        response = row.get("response") or {}
        status = response.get("status_code")
        if status:
            group["with_response"] += 1
            group["statuses"][str(status)] += 1

    inventory = []
    for key, group in groups.items():
        durations = group.pop("durations")
        statuses = group.pop("statuses")
        errors = sum(count for code, count in statuses.items() if code.startswith(("4", "5")))
        inventory.append(
            {
                "endpoint": key,
                "method": group["method"],
                "path_template": group["path_template"],
                "hosts": sorted(group["hosts"]),
                "requests": group["count"],
                "with_response": group["with_response"],
                "with_request_body": group["with_request_body"],
                "status_counts": dict(statuses),
                "error_rate": round(errors / group["with_response"], 3) if group["with_response"] else None,
                "latency_ms": {
                    "p50": _percentile(durations, 0.5),
                    "p95": _percentile(durations, 0.95),
                    "samples": len(durations),
                },
                "content_types": dict(group["content_types"]),
                "sources": dict(group["sources"]),
                "sample_url": group["sample_url"],
            }
        )
    inventory.sort(key=lambda item: item["requests"], reverse=True)
    return inventory


def build_dns(traffic: Iterable[dict[str, Any]]) -> list[dict[str, Any]]:
    records = []
    for row in traffic:
        if row.get("kind") != "dns":
            continue
        payload = row.get("payload") or {}
        records.append(
            {
                "timestamp": iso(row.get("timestamp")),
                "domain": row.get("domain"),
                "resolved_ip": row.get("destination_ip"),
                "source_ip": row.get("source_ip"),
                "record_type": payload.get("qtype") if isinstance(payload, dict) else None,
                "answers": payload.get("answers") if isinstance(payload, dict) else None,
                "source": row.get("source"),
                "attribution_confidence": row.get("attribution_confidence"),
            }
        )
    return records


def build_connections(traffic: Iterable[dict[str, Any]]) -> list[dict[str, Any]]:
    connections = []
    for row in traffic:
        if row.get("kind") == "dns":
            continue
        connections.append(
            {
                "timestamp": iso(row.get("timestamp")),
                "kind": row.get("kind"),
                "protocol": row.get("protocol"),
                "source_ip": row.get("source_ip"),
                "destination_ip": row.get("destination_ip"),
                "port": row.get("port"),
                "domain": row.get("domain"),
                "sni": row.get("sni"),
                "alpn": row.get("alpn"),
                "tls_version": row.get("tls_version"),
                "bytes_up": row.get("bytes_up") or 0,
                "bytes_down": row.get("bytes_down") or 0,
                "attribution_confidence": row.get("attribution_confidence"),
                "source": row.get("source"),
            }
        )
    return connections


def build_events(traffic: Iterable[dict[str, Any]]) -> list[dict[str, Any]]:
    """Only records the capture side actually labelled as events are exported.

    Event classification happens in the Android app; the backend never guesses an
    event from a connection, so an unlabelled session exports an empty list.
    """
    events = []
    for row in traffic:
        if row.get("kind") != "event":
            continue
        payload = row.get("payload") if isinstance(row.get("payload"), dict) else {}
        events.append(
            {
                "timestamp": iso(row.get("timestamp")),
                "event": payload.get("event") or "UNKNOWN",
                "domain": row.get("domain"),
                "destination_ip": row.get("destination_ip"),
                "port": row.get("port"),
                "protocol": row.get("protocol"),
                "confidence": payload.get("confidence"),
                "evidence": payload.get("evidence"),
                "payload_visibility": payload.get("payload_visibility") or "NOT AVAILABLE",
            }
        )
    return events


def _headers_list(headers: dict[str, Any] | None) -> list[dict[str, str]]:
    return [{"name": str(name), "value": str(value)} for name, value in (headers or {}).items()]


def build_har(requests: Iterable[dict[str, Any]]) -> dict[str, Any]:
    entries = []
    for row in requests:
        response = row.get("response") or {}
        if not response.get("status_code"):
            continue
        entry: dict[str, Any] = {
            "startedDateTime": iso(row.get("timestamp")) or "",
            "time": float(row.get("duration_ms") or 0),
            "request": {
                "method": (row.get("method") or "GET").upper(),
                "url": row.get("url") or "",
                "httpVersion": "HTTP/1.1",
                "headers": _headers_list(row.get("headers")),
                "queryString": [{"name": str(k), "value": str(v)} for k, v in (row.get("query") or {}).items()],
                "cookies": [],
                "headersSize": -1,
                "bodySize": int(row.get("request_size") or 0),
            },
            "response": {
                "status": int(response["status_code"]),
                "statusText": "",
                "httpVersion": "HTTP/1.1",
                "headers": _headers_list(response.get("headers")),
                "cookies": [],
                "content": {
                    "size": int(response.get("size") or 0),
                    "mimeType": response.get("content_type") or row.get("content_type") or "",
                },
                "redirectURL": "",
                "headersSize": -1,
                "bodySize": int(response.get("size") or 0),
            },
            "cache": {},
            "timings": {"send": 0, "wait": float(row.get("duration_ms") or 0), "receive": 0},
        }
        if row.get("body"):
            entry["request"]["postData"] = {
                "mimeType": row.get("content_type") or "",
                "text": row["body"],
            }
        if response.get("body") is not None:
            entry["response"]["content"]["text"] = response["body"]
        entries.append(entry)
    return {
        "log": {
            "version": "1.2",
            "creator": {"name": "FF Network Analyzer", "version": "1.2.0"},
            "entries": entries,
        }
    }


def build_summary(
    session: dict[str, Any],
    requests: list[dict[str, Any]],
    traffic: list[dict[str, Any]],
    *,
    generated_at: datetime | None = None,
) -> dict[str, Any]:
    hosts = Counter(row.get("host") for row in requests if row.get("host"))
    sources = Counter(row.get("source") for row in requests if row.get("source"))
    visibility = Counter(row.get("decryption_status") for row in requests if row.get("decryption_status"))
    with_response = sum(1 for row in requests if (row.get("response") or {}).get("status_code"))
    redactions = sum(len(row.get("redaction_warnings") or []) for row in requests)
    bytes_up = sum(row.get("bytes_up") or 0 for row in traffic)
    bytes_down = sum(row.get("bytes_down") or 0 for row in traffic)

    limitations = []
    if not requests:
        limitations.append("no plaintext HTTP exchanges were captured in this session")
    if any(row.get("decryption_status") != "plaintext" for row in requests):
        limitations.append("some exchanges came from a source that did not provide plaintext")
    limitations.append("TLS/QUIC payloads are never decrypted; only metadata is recorded")
    if not any(row.get("kind") == "event" for row in traffic):
        limitations.append("no event-labelled records: classification runs in the Android app")

    return {
        "generated_at": iso(generated_at or datetime.now(timezone.utc)),
        "session": session,
        "counts": {
            "requests": len(requests),
            "responses": with_response,
            "dns_records": sum(1 for row in traffic if row.get("kind") == "dns"),
            "connections": sum(1 for row in traffic if row.get("kind") != "dns"),
            "events": sum(1 for row in traffic if row.get("kind") == "event"),
            "redacted_fields": redactions,
        },
        "bytes": {"up": bytes_up, "down": bytes_down},
        "top_hosts": [{"host": host, "requests": count} for host, count in hosts.most_common(20)],
        "sources": dict(sources),
        "payload_visibility": dict(visibility),
        "limitations": limitations,
    }


def build_exports(
    *,
    session: dict[str, Any],
    requests: list[dict[str, Any]],
    traffic: list[dict[str, Any]],
    generated_at: datetime | None = None,
) -> dict[str, str]:
    files = {
        "api_inventory.json": build_inventory(requests),
        "dns_records.json": build_dns(traffic),
        "connections.json": build_connections(traffic),
        "events.json": build_events(traffic),
        "authorized_requests.har": build_har(requests),
        "capture_summary.json": build_summary(session, requests, traffic, generated_at=generated_at),
    }
    return {name: json.dumps(payload, indent=2, default=str) for name, payload in files.items()}


def build_zip(files: dict[str, str]) -> bytes:
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w", zipfile.ZIP_DEFLATED) as archive:
        for name, content in files.items():
            archive.writestr(name, content)
    return buffer.getvalue()
