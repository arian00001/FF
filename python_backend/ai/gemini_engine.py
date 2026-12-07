"""Gemini analysis through the official google-genai SDK."""

from __future__ import annotations

import os
from typing import Any

from security.secret_manager import gemini_api_key

DEFAULT_MODEL = os.environ.get("GEMINI_MODEL", "gemini-2.5-flash")

RESPONSE_SCHEMA = {
    "type": "object",
    "properties": {
        "summary": {"type": "string"},
        "endpoints": {"type": "array", "items": {"type": "string"}},
        "methods": {"type": "array", "items": {"type": "string"}},
        "json_fields": {"type": "array", "items": {"type": "string"}},
        "failed_requests": {"type": "array", "items": {"type": "string"}},
        "slowest_endpoint": {"type": "string"},
        "patterns": {"type": "array", "items": {"type": "string"}},
        "unavailable": {"type": "array", "items": {"type": "string"}},
        "observations": {"type": "array", "items": {"type": "string"}},
        "inferences": {"type": "array", "items": {"type": "string"}},
    },
    "required": ["summary", "observations", "inferences", "unavailable"],
}


class GeminiUnavailable(Exception):
    """Raised when analysis cannot run. Never replaced with invented output."""


def is_configured() -> bool:
    return gemini_api_key() is not None


def analyse(prompt: str, model: str | None = None) -> dict[str, Any]:
    key = gemini_api_key()
    if key is None:
        raise GeminiUnavailable("GEMINI_API_KEY is not set. Add it to the backend environment to enable analysis.")
    try:
        from google import genai
    except ImportError as exc:  # pragma: no cover - dependency is declared
        raise GeminiUnavailable("google-genai is not installed.") from exc

    client = genai.Client(api_key=key)
    chosen = model or DEFAULT_MODEL
    schema = {"type": "text", "mime_type": "application/json", "schema": RESPONSE_SCHEMA}
    try:
        if hasattr(client, "interactions"):
            result = client.interactions.create(model=chosen, input=prompt, response_format=schema)
            text = result.output_text
        else:  # older SDK shape
            result = client.models.generate_content(
                model=chosen,
                contents=prompt,
                config={"response_mime_type": "application/json", "response_schema": RESPONSE_SCHEMA},
            )
            text = result.text
    except Exception as exc:
        raise GeminiUnavailable(f"Gemini request failed: {exc}") from exc

    import json

    try:
        payload = json.loads(text)
    except (TypeError, ValueError) as exc:
        raise GeminiUnavailable("Gemini returned a response that was not valid JSON.") from exc
    return {"model": chosen, "content": payload}
