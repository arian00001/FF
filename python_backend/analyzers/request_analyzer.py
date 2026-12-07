"""Request-side evidence. Only values present in stored rows are reported."""

from __future__ import annotations

from collections import Counter
from typing import Any


def summarise(rows: list[dict[str, Any]]) -> dict[str, Any]:
    methods = Counter(row["method"] for row in rows)
    content_types = Counter(
        (row.get("content_type") or "unknown").split(";")[0].strip().lower() for row in rows
    )
    body_kinds = Counter(row.get("request_body_kind") or "empty" for row in rows)
    hosts = Counter(row.get("host") or "unknown" for row in rows)
    json_fields: dict[str, set[str]] = {}
    for row in rows:
        body = row.get("request_body")
        if row.get("request_body_kind") == "json" and body:
            import json

            try:
                parsed = json.loads(body)
            except ValueError:
                continue
            if isinstance(parsed, dict):
                key = f"{row['method']} {row.get('path', '/')}"
                json_fields.setdefault(key, set()).update(parsed.keys())
    return {
        "methods": dict(methods),
        "content_types": dict(content_types),
        "request_body_kinds": dict(body_kinds),
        "hosts": dict(hosts),
        "json_top_level_fields": {key: sorted(value) for key, value in json_fields.items()},
        "with_request_body": sum(1 for row in rows if row.get("request_body")),
    }
