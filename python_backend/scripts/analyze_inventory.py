#!/usr/bin/env python3
"""Inventory analysis: grouping, latency and error rate. Standard library only.

    python analyze_inventory.py api_inventory.json
    python analyze_inventory.py api_inventory.json --csv report.csv --out report.json
"""

from __future__ import annotations

import argparse
import csv
import json
import sys

ERROR_RATE_LIMIT = 0.1
P95_LIMIT_MS = 1000.0


def summarize(inventory: list[dict]) -> dict:
    endpoints = []
    for item in inventory:
        endpoints.append(
            {
                "endpoint": item.get("endpoint") or f"{item.get('method', 'GET')} {item.get('path_template', '/')}",
                "hosts": item.get("hosts") or [],
                "requests": item.get("requests") or 0,
                "error_rate": item.get("error_rate"),
                "p50_ms": (item.get("latency_ms") or {}).get("p50"),
                "p95_ms": (item.get("latency_ms") or {}).get("p95"),
                "with_response": item.get("with_response") or 0,
                "with_request_body": item.get("with_request_body") or 0,
            }
        )

    flagged = []
    for row in endpoints:
        reasons = []
        if row["error_rate"] is not None and row["error_rate"] > ERROR_RATE_LIMIT:
            reasons.append(f"error rate {row['error_rate'] * 100:.0f}%")
        if row["p95_ms"] is not None and row["p95_ms"] > P95_LIMIT_MS:
            reasons.append(f"p95 {row['p95_ms']:.0f} ms")
        if row["with_response"] == 0:
            reasons.append("no response captured")
        if reasons:
            flagged.append({"endpoint": row["endpoint"], "reasons": reasons})

    endpoints.sort(key=lambda row: row["requests"], reverse=True)
    return {
        "totals": {
            "endpoints": len(endpoints),
            "requests": sum(row["requests"] for row in endpoints),
            "flagged": len(flagged),
        },
        "endpoints": endpoints,
        "flagged": flagged,
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Analyse an exported api_inventory.json")
    parser.add_argument("inventory")
    parser.add_argument("--out", help="write the JSON report here")
    parser.add_argument("--csv", dest="csv_path", help="write a CSV table here")
    args = parser.parse_args(argv)

    try:
        with open(args.inventory, "r", encoding="utf-8") as handle:
            data = json.load(handle)
    except (OSError, ValueError) as exc:
        print(f"cannot read {args.inventory}: {exc}", file=sys.stderr)
        return 2
    if not isinstance(data, list):
        print("expected a list of endpoints (api_inventory.json)", file=sys.stderr)
        return 2

    report = summarize(data)
    if args.out:
        with open(args.out, "w", encoding="utf-8") as handle:
            json.dump(report, handle, indent=2)
    if args.csv_path:
        with open(args.csv_path, "w", encoding="utf-8", newline="") as handle:
            writer = csv.DictWriter(
                handle,
                fieldnames=["endpoint", "requests", "with_response", "error_rate", "p50_ms", "p95_ms"],
            )
            writer.writeheader()
            for row in report["endpoints"]:
                writer.writerow({key: row[key] for key in writer.fieldnames})

    for row in report["endpoints"]:
        print(f"{row['requests']:>5}  {row['endpoint']}")
    print(f"\n{report['totals']['endpoints']} endpoints, {report['totals']['requests']} requests")
    for row in report["flagged"]:
        print(f"  flagged: {row['endpoint']} - {', '.join(row['reasons'])}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
