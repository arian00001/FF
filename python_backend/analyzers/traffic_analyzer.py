"""Statistics bundle used by the dashboard and by the AI prompt."""

from __future__ import annotations

from collections import Counter
from typing import Any

from analyzers import endpoint_analyzer, request_analyzer, response_analyzer


def statistics(rows: list[dict[str, Any]], metadata: list[dict[str, Any]]) -> dict[str, Any]:
    kinds = Counter(record.get("kind", "unknown") for record in metadata)
    protocols = Counter((record.get("protocol") or "unknown") for record in metadata)
    domains = Counter(record.get("domain") for record in metadata if record.get("domain"))
    confidence = Counter((record.get("attribution_confidence") or "unknown") for record in metadata)
    return {
        "totals": {
            "http_exchanges": len(rows),
            "metadata_records": len(metadata),
            "requests_with_plaintext_body": sum(1 for row in rows if row.get("request_body")),
            "responses_with_plaintext_body": sum(1 for row in rows if row.get("response_body")),
            "exchanges_without_response": sum(1 for row in rows if row.get("response_status") is None),
        },
        "record_kinds": dict(kinds),
        "protocols": dict(protocols),
        "top_domains": dict(domains.most_common(10)),
        "attribution_confidence": dict(confidence),
        "requests": request_analyzer.summarise(rows),
        "responses": response_analyzer.summarise(rows),
        "endpoints": endpoint_analyzer.group_endpoints(rows)[:20],
        "unavailable_plaintext_note": (
            "Encrypted or unavailable — no authorized plaintext source."
            if any(row.get("response_status") is None for row in rows) or not rows
            else ""
        ),
    }
