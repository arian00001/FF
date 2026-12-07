#!/usr/bin/env python3
"""DNS analysis for dns_records.json. Standard library only.

    python analyze_dns.py dns_records.json
"""

from __future__ import annotations

import argparse
import json
import sys
from collections import Counter


def summarize(records: list[dict]) -> dict:
    domains: dict[str, dict] = {}
    for record in records:
        domain = record.get("domain") or "(unresolved)"
        entry = domains.setdefault(domain, {"domain": domain, "queries": 0, "ips": set(), "record_types": Counter()})
        entry["queries"] += 1
        if record.get("resolved_ip"):
            entry["ips"].add(record["resolved_ip"])
        if record.get("record_type"):
            entry["record_types"][record["record_type"]] += 1

    summary = []
    for entry in domains.values():
        summary.append(
            {
                "domain": entry["domain"],
                "queries": entry["queries"],
                "ips": sorted(entry["ips"]),
                "ip_count": len(entry["ips"]),
                "record_types": dict(entry["record_types"]),
            }
        )
    summary.sort(key=lambda row: row["queries"], reverse=True)

    return {
        "totals": {
            "records": len(records),
            "domains": len(summary),
            "unresolved": sum(1 for row in summary if not row["ips"]),
        },
        "domains": summary,
        "multi_ip_domains": [row["domain"] for row in summary if row["ip_count"] > 3],
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Analyse an exported dns_records.json")
    parser.add_argument("records")
    parser.add_argument("--out", help="write the JSON report here")
    args = parser.parse_args(argv)

    try:
        with open(args.records, "r", encoding="utf-8") as handle:
            data = json.load(handle)
    except (OSError, ValueError) as exc:
        print(f"cannot read {args.records}: {exc}", file=sys.stderr)
        return 2
    if not isinstance(data, list):
        print("expected a list of DNS records", file=sys.stderr)
        return 2

    report = summarize(data)
    if args.out:
        with open(args.out, "w", encoding="utf-8") as handle:
            json.dump(report, handle, indent=2)

    for row in report["domains"]:
        print(f"{row['queries']:>5}  {row['domain']:<40} {row['ip_count']} ip(s)")
    print(f"\n{report['totals']['domains']} domains, {report['totals']['records']} records")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
