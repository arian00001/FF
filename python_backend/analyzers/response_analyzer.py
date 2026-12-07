"""Response-side evidence."""

from __future__ import annotations

from collections import Counter
from typing import Any


def summarise(rows: list[dict[str, Any]]) -> dict[str, Any]:
    statuses = Counter(str(row.get("response_status")) for row in rows if row.get("response_status") is not None)
    content_types = Counter(
        (row.get("content_type") or "unknown").split(";")[0].strip().lower() for row in rows
    )
    failures = [
        {
            "method": row["method"],
            "path": row.get("path", "/"),
            "status": row.get("response_status"),
            "url": row.get("url", ""),
        }
        for row in rows
        if (row.get("response_status") or 0) >= 400
    ]
    pending = [row for row in rows if row.get("response_status") is None]
    slowest = sorted(
        (row for row in rows if row.get("duration_ms") is not None),
        key=lambda row: float(row["duration_ms"]),
        reverse=True,
    )[:5]
    return {
        "status_counts": dict(statuses),
        "content_types": dict(content_types),
        "failures": failures[:25],
        "failure_count": len(failures),
        "awaiting_response": len(pending),
        "slowest": [
            {"method": row["method"], "path": row.get("path", "/"), "duration_ms": row.get("duration_ms")}
            for row in slowest
        ],
        "total_response_bytes": sum(int(row.get("response_size") or 0) for row in rows),
    }
