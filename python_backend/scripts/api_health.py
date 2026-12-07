#!/usr/bin/env python3
"""API health tester.

Probes only endpoints you explicitly declare as yours: every host has to be
allow-listed before a single packet is sent. The probe is DNS, TCP, TLS and one
GET - it never replays a captured request body, cookie or token.

    python api_health.py api_inventory.json --allow-host api.myapp.dev
    python api_health.py --url https://api.myapp.dev/health --allow-host api.myapp.dev
    python api_health.py --file endpoints.json --timeout 10 --retries 2 --out report.json
"""

from __future__ import annotations

import argparse
import csv
import json
import socket
import ssl
import sys
import time
import urllib.error
import urllib.request
from urllib.parse import urlsplit

OK = "OK"
REFUSED = "REFUSED"
INVALID = "INVALID"

SENSITIVE_KEYS = ("token", "key", "secret", "pass", "auth", "sig", "session", "code", "cookie")


def scrub(url: str) -> str:
    parts = urlsplit(url)
    if not parts.query:
        return url
    kept = []
    for chunk in parts.query.split("&"):
        name = chunk.partition("=")[0]
        if any(marker in name.lower() for marker in SENSITIVE_KEYS):
            kept.append(f"{name}=[REDACTED]")
        else:
            kept.append(chunk)
    return parts._replace(query="&".join(kept)).geturl()


def _target(url: str) -> tuple[str, str, int]:
    parts = urlsplit(url)
    if parts.scheme not in ("http", "https") or not parts.hostname:
        raise ValueError(f"not an http(s) URL: {url}")
    port = parts.port or (443 if parts.scheme == "https" else 80)
    return parts.scheme, parts.hostname, port


def _dns(host: str, port: int, timeout: float) -> dict:
    started = time.perf_counter()
    try:
        infos = socket.getaddrinfo(host, port, proto=socket.IPPROTO_TCP)
        addresses = sorted({info[4][0] for info in infos})
        return {"ok": True, "addresses": addresses, "ms": round((time.perf_counter() - started) * 1000, 1)}
    except OSError as exc:
        return {"ok": False, "error": str(exc), "ms": round((time.perf_counter() - started) * 1000, 1)}


def _tcp(host: str, port: int, timeout: float) -> dict:
    started = time.perf_counter()
    try:
        with socket.create_connection((host, port), timeout=timeout):
            return {"ok": True, "ms": round((time.perf_counter() - started) * 1000, 1)}
    except OSError as exc:
        return {"ok": False, "error": str(exc), "ms": round((time.perf_counter() - started) * 1000, 1)}


def _tls(host: str, port: int, timeout: float, insecure: bool) -> dict:
    context = ssl.create_default_context()
    if insecure:
        context.check_hostname = False
        context.verify_mode = ssl.CERT_NONE
    try:
        with socket.create_connection((host, port), timeout=timeout) as raw:
            with context.wrap_socket(raw, server_hostname=host) as secured:
                cert = secured.getpeercert() or {}
                issuer = dict(item[0] for item in cert.get("issuer", [])) if cert else {}
                return {
                    "ok": True,
                    "version": secured.version(),
                    "not_after": cert.get("notAfter"),
                    "issuer": issuer.get("organizationName"),
                    "validated": not insecure,
                }
    except ssl.SSLCertVerificationError as exc:
        return {"ok": False, "error": f"certificate validation failed: {exc.verify_message}", "validated": False}
    except OSError as exc:
        return {"ok": False, "error": str(exc), "validated": False}


def _http(url: str, timeout: float) -> dict:
    request = urllib.request.Request(
        url, method="GET", headers={"User-Agent": "ff-analyzer-health/1.0", "Accept": "*/*"}
    )
    started = time.perf_counter()
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            body = response.read(65536)
            return {
                "ok": True,
                "status": response.status,
                "ms": round((time.perf_counter() - started) * 1000, 1),
                "bytes": len(body),
                "content_type": response.headers.get("Content-Type"),
                "body": body,
            }
    except urllib.error.HTTPError as exc:
        body = exc.read(65536) if exc.fp else b""
        return {
            "ok": False,
            "status": exc.code,
            "ms": round((time.perf_counter() - started) * 1000, 1),
            "bytes": len(body),
            "content_type": exc.headers.get("Content-Type") if exc.headers else None,
            "body": body,
            "error": f"HTTP {exc.code}",
        }
    except (urllib.error.URLError, OSError) as exc:
        return {"ok": False, "error": str(exc), "ms": round((time.perf_counter() - started) * 1000, 1)}


def _json_state(body: bytes | None, content_type: str | None) -> bool | None:
    if not body:
        return None
    looks_json = "json" in (content_type or "").lower() or body[:1] in (b"{", b"[")
    if not looks_json:
        return None
    try:
        json.loads(body.decode("utf-8"))
        return True
    except (UnicodeDecodeError, ValueError):
        return False


def check_endpoint(
    url: str,
    *,
    allow_hosts: set[str],
    timeout: float = 10.0,
    retries: int = 1,
    insecure: bool = False,
) -> dict:
    result = {
        "url": scrub(url),
        "status": INVALID,
        "http_status": None,
        "response_ms": None,
        "json_valid": None,
        "checks": {},
        "attempts": 0,
        "error": None,
    }
    try:
        scheme, host, port = _target(url)
    except ValueError as exc:
        result["error"] = str(exc)
        return result

    if host.lower() not in {allowed.lower() for allowed in allow_hosts}:
        result["status"] = REFUSED
        result["error"] = f"host not authorised: rerun with --allow-host {host}"
        return result

    dns = _dns(host, port, timeout)
    result["checks"]["dns"] = dns
    if not dns["ok"]:
        result["status"] = "DNS_FAILED"
        result["error"] = dns["error"]
        return result

    tcp = _tcp(host, port, timeout)
    result["checks"]["tcp"] = tcp
    if not tcp["ok"]:
        result["status"] = "TCP_FAILED"
        result["error"] = tcp["error"]
        return result

    if scheme == "https":
        tls = _tls(host, port, timeout, insecure)
        result["checks"]["tls"] = tls
        if not tls["ok"]:
            result["status"] = "TLS_FAILED"
            result["error"] = tls["error"]
            return result

    for attempt in range(1, max(1, retries) + 2):
        result["attempts"] = attempt
        http = _http(url, timeout)
        result["checks"]["http"] = {key: value for key, value in http.items() if key != "body"}
        result["http_status"] = http.get("status")
        result["response_ms"] = http.get("ms")
        if http["ok"]:
            result["status"] = OK
            result["json_valid"] = _json_state(http.get("body"), http.get("content_type"))
            result["error"] = None
            break
        result["status"] = "HTTP_ERROR"
        result["error"] = http.get("error")
        if http.get("status"):
            break
    return result


def load_endpoints(path: str) -> tuple[list[str], set[str]]:
    with open(path, "r", encoding="utf-8") as handle:
        data = json.load(handle)
    allowed: set[str] = set()
    items = data
    if isinstance(data, dict):
        allowed = {str(host) for host in data.get("authorized_hosts", [])}
        items = data.get("endpoints") or data.get("inventory") or []
    urls: list[str] = []
    for item in items or []:
        if isinstance(item, str):
            urls.append(item)
        elif isinstance(item, dict):
            url = item.get("url") or item.get("sample_url")
            if url:
                urls.append(str(url))
    return urls, allowed


def _write_reports(results: list[dict], out: str | None, csv_path: str | None) -> None:
    if out:
        with open(out, "w", encoding="utf-8") as handle:
            json.dump(results, handle, indent=2)
    if csv_path:
        with open(csv_path, "w", encoding="utf-8", newline="") as handle:
            writer = csv.DictWriter(
                handle,
                fieldnames=["url", "status", "http_status", "response_ms", "json_valid", "attempts", "error"],
            )
            writer.writeheader()
            for row in results:
                writer.writerow({key: row.get(key) for key in writer.fieldnames})


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Probe endpoints you own or are authorised to test.")
    parser.add_argument("inventory", nargs="?", help="api_inventory.json or endpoints.json")
    parser.add_argument("--url", action="append", default=[], help="single endpoint to probe")
    parser.add_argument("--file", dest="file_path", help="file listing endpoints")
    parser.add_argument("--allow-host", action="append", default=[], help="host you own (repeatable)")
    parser.add_argument("--timeout", type=float, default=10.0)
    parser.add_argument("--retries", type=int, default=1)
    parser.add_argument("--insecure", action="store_true", help="skip certificate validation (local test server)")
    parser.add_argument("--out", help="write the JSON report here")
    parser.add_argument("--csv", dest="csv_path", help="write the CSV report here")
    args = parser.parse_args(argv)

    urls = list(args.url)
    allowed = {host.lower() for host in args.allow_host}
    source = args.file_path or args.inventory
    if source:
        try:
            file_urls, file_hosts = load_endpoints(source)
        except (OSError, ValueError) as exc:
            print(f"cannot read {source}: {exc}", file=sys.stderr)
            return 2
        urls.extend(file_urls)
        allowed |= {host.lower() for host in file_hosts}

    if not urls:
        print("nothing to probe: pass --url, --file or an inventory json", file=sys.stderr)
        return 2
    if not allowed:
        print(
            'refusing to run: no authorised host. Pass --allow-host <your host> or add "authorized_hosts" to the file.',
            file=sys.stderr,
        )
        return 2

    results = [
        check_endpoint(
            url, allow_hosts=allowed, timeout=args.timeout, retries=args.retries, insecure=args.insecure
        )
        for url in urls
    ]
    _write_reports(results, args.out, args.csv_path)

    width = max((len(row["url"]) for row in results), default=4)
    for row in results:
        status = row["http_status"] if row["http_status"] is not None else "-"
        print(f"{row['url']:<{width}}  {row['status']:<11} {status:<4} {row['response_ms'] or '-'} ms")
        if row["error"]:
            print(f"{'':<{width}}  {row['error']}")

    failed = [row for row in results if row["status"] != OK]
    print(f"\n{len(results) - len(failed)}/{len(results)} OK")
    return 0 if not failed else 1


if __name__ == "__main__":
    raise SystemExit(main())
