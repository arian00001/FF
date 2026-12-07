"""mitmproxy addon for the authorized debug proxy.

Run it as:
    mitmdump -s python_backend/capture/proxy_manager.py --mode wireguard \
        --set analyzer_api=http://127.0.0.1:8000 --set analyzer_session=sess_xxx

The addon only forwards flows the operator explicitly routed into the proxy. It
does not modify certificates, bypass pinning or touch applications that were not
configured to trust the debugging CA.
"""

from __future__ import annotations

import json
import os
import uuid
from typing import Any

import httpx

API = os.environ.get("ANALYZER_API", "http://127.0.0.1:8000")
SESSION = os.environ.get("ANALYZER_SESSION", "")
TOKEN = os.environ.get("ANALYZER_API_TOKEN", "")


def _headers(flow_headers) -> dict[str, str]:
    return {key: value for key, value in flow_headers.items()}


def _exchange_id(flow) -> str:
    return f"ex_{uuid.uuid4().hex[:16]}"


class AnalyzerAddon:
    def __init__(self, session_id: str | None = None) -> None:
        self.session_id = session_id or SESSION
        self.client = httpx.Client(timeout=10.0, headers=({"X-Analyzer-Token": TOKEN} if TOKEN else {}))

    def _post(self, path: str, payload: dict[str, Any]) -> None:
        if not self.session_id:
            print("[analyzer] ANALYZER_SESSION is not set; flow ignored")
            return
        payload["session_id"] = self.session_id
        try:
            response = self.client.post(f"{API}{path}", json=payload)
            if response.status_code >= 400:
                print(f"[analyzer] {path} rejected: {response.status_code} {response.text[:200]}")
        except httpx.HTTPError as exc:
            print(f"[analyzer] backend unreachable: {exc}")

    def request(self, flow) -> None:
        exchange_id = _exchange_id(flow)
        flow.metadata["analyzer_exchange_id"] = exchange_id
        body = flow.request.get_text(strict=False) if flow.request.content else None
        self._post(
            "/api/v1/requests",
            {
                "exchange_id": exchange_id,
                "source": "authorized-debug-proxy",
                "decryption_status": "decrypted",
                "method": flow.request.method,
                "url": flow.request.pretty_url,
                "headers": _headers(flow.request.headers),
                "body": body,
                "connection_id": str(getattr(flow, "client_conn", "") and flow.client_conn.id),
            },
        )

    def response(self, flow) -> None:
        exchange_id = flow.metadata.get("analyzer_exchange_id")
        if not exchange_id:
            return
        body = flow.response.get_text(strict=False) if flow.response.content else None
        self._post(
            "/api/v1/responses",
            {
                "exchange_id": exchange_id,
                "status_code": flow.response.status_code,
                "headers": _headers(flow.response.headers),
                "body": body,
                "duration_ms": round((flow.response.timestamp_end - flow.request.timestamp_start) * 1000, 2),
            },
        )

    def done(self) -> None:
        self.client.close()


addons = [AnalyzerAddon()]


if __name__ == "__main__":  # pragma: no cover
    print(json.dumps({"hint": "run through mitmdump -s capture/proxy_manager.py"}))
