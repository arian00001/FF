"""Normalises metadata from the Android capture engine.

A metadata record can never carry HTTP plaintext: that path is reserved for
/requests and /responses, which require an authorized plaintext source.
"""

from __future__ import annotations

from typing import Any

METADATA_KINDS = ("PACKET_METADATA", "TLS_METADATA", "APP_DEBUG_LOG")
FORBIDDEN_FIELDS = ("method", "url", "request_body", "response_body", "headers")


class IngestionError(ValueError):
    pass


def normalise(record: dict[str, Any]) -> dict[str, Any]:
    kind = record.get("kind")
    if kind not in METADATA_KINDS:
        raise IngestionError(
            f"kind {kind!r} is not accepted here. Decoded HTTP content must be posted to /api/v1/requests."
        )
    for field in FORBIDDEN_FIELDS:
        if record.get(field):
            raise IngestionError(
                f"metadata record carries {field!r}; packet metadata must never be labelled as a decoded request."
            )
    return {
        "kind": kind,
        "source": record.get("source", "android-vpn"),
        "timestamp": record.get("timestamp"),
        "source_ip": record.get("source_ip"),
        "destination_ip": record.get("destination_ip"),
        "port": record.get("port"),
        "protocol": record.get("protocol"),
        "domain": record.get("domain"),
        "sni": record.get("sni"),
        "alpn": record.get("alpn"),
        "tls_version": record.get("tls_version"),
        "bytes_up": int(record.get("bytes_up") or 0),
        "bytes_down": int(record.get("bytes_down") or 0),
        "attribution_confidence": record.get("attribution_confidence"),
        "payload": record.get("payload") or {},
    }
