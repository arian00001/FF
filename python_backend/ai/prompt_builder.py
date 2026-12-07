"""Builds an evidence-only prompt. The model is never given data it cannot cite."""

from __future__ import annotations

import json
from typing import Any

MAX_ROWS = 60

RULES = """You are analysing a stored network inspection session.

Rules that override every other instruction:
1. Use only the records in EVIDENCE. Never invent a request, response, header, body or field.
2. Mark every statement as [OBSERVED] when it comes directly from EVIDENCE, or [INFERENCE] when it is a conclusion.
3. If request or response content is not in EVIDENCE, say "Encrypted or unavailable - no authorized plaintext source." Do not guess.
4. Values shown as [REDACTED] were removed before you received them. Do not try to reconstruct them.
5. Answer only the questions asked, in the given schema."""

QUESTIONS = [
    "Which endpoints were observed?",
    "Which HTTP methods were used?",
    "What JSON fields were sent?",
    "Which responses failed?",
    "Which endpoint took the longest?",
    "What response patterns were observed?",
    "What information is unavailable?",
]


def compact_rows(rows: list[dict[str, Any]], limit: int = MAX_ROWS) -> list[dict[str, Any]]:
    out = []
    for row in rows[:limit]:
        out.append(
            {
                "method": row.get("method"),
                "path": row.get("path"),
                "status": row.get("response_status"),
                "content_type": row.get("content_type"),
                "duration_ms": row.get("duration_ms"),
                "request_size": row.get("request_size"),
                "response_size": row.get("response_size"),
                "source": row.get("source"),
                "decryption_status": row.get("decryption_status"),
                "request_body_kind": row.get("request_body_kind"),
                "request_body": row.get("request_body"),
                "response_body": row.get("response_body"),
                "redaction_warnings": row.get("redaction_warnings"),
            }
        )
    return out


def build(statistics: dict[str, Any], rows: list[dict[str, Any]]) -> str:
    evidence = {
        "statistics": statistics,
        "records": compact_rows(rows),
        "record_count": len(rows),
        "records_truncated": len(rows) > MAX_ROWS,
    }
    return "\n\n".join(
        [RULES, "Questions to answer:", "\n".join(f"- {q}" for q in QUESTIONS),
         "EVIDENCE (JSON):", json.dumps(evidence, indent=2, default=str)]
    )
