"""Endpoint grouping by a normalised path template."""

from __future__ import annotations

import re
from collections import defaultdict
from statistics import mean
from typing import Any

UUID = re.compile(r"[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
LONG_HEX = re.compile(r"\b[0-9a-fA-F]{16,}\b")
DIGITS = re.compile(r"\b\d+\b")


def normalise_path(path: str) -> str:
    if not path:
        return "/"
    clean = path.split("?")[0]
    clean = UUID.sub("{uuid}", clean)
    clean = LONG_HEX.sub("{hex}", clean)
    clean = DIGITS.sub("{id}", clean)
    return clean or "/"


def group_endpoints(rows: list[dict[str, Any]]) -> list[dict[str, Any]]:
    buckets: dict[tuple[str, str], dict[str, Any]] = defaultdict(
        lambda: {"count": 0, "durations": [], "errors": 0, "bytes": 0, "sample": ""}
    )
    for row in rows:
        key = (row["method"], normalise_path(row.get("path", "/")))
        bucket = buckets[key]
        bucket["count"] += 1
        if row.get("duration_ms") is not None:
            bucket["durations"].append(float(row["duration_ms"]))
        status = row.get("response_status")
        if status is not None and status >= 400:
            bucket["errors"] += 1
        bucket["bytes"] += int(row.get("response_size") or 0)
        if not bucket["sample"]:
            bucket["sample"] = row.get("url", "")

    out: list[dict[str, Any]] = []
    for (method, template), bucket in buckets.items():
        durations = bucket["durations"]
        out.append(
            {
                "method": method,
                "path_template": template,
                "requests": bucket["count"],
                "errors": bucket["errors"],
                "error_rate": round(bucket["errors"] / bucket["count"], 4) if bucket["count"] else 0.0,
                "avg_duration_ms": round(mean(durations), 2) if durations else None,
                "max_duration_ms": round(max(durations), 2) if durations else None,
                "response_bytes": bucket["bytes"],
                "sample_url": bucket["sample"],
            }
        )
    out.sort(key=lambda item: item["requests"], reverse=True)
    return out
