import json

from scripts import analyze_dns, analyze_inventory

INVENTORY = [
    {
        "endpoint": "GET /v1/users/{id}",
        "method": "GET",
        "path_template": "/v1/users/{id}",
        "hosts": ["api.test"],
        "requests": 10,
        "with_response": 10,
        "with_request_body": 0,
        "status_counts": {"200": 9, "500": 1},
        "error_rate": 0.1,
        "latency_ms": {"p50": 40.0, "p95": 1200.0, "samples": 10},
        "sample_url": "https://api.test/v1/users/1",
    },
    {
        "endpoint": "GET /health",
        "method": "GET",
        "path_template": "/health",
        "hosts": ["api.test"],
        "requests": 3,
        "with_response": 3,
        "with_request_body": 0,
        "status_counts": {"200": 3},
        "error_rate": 0.0,
        "latency_ms": {"p50": 12.0, "p95": 20.0, "samples": 3},
        "sample_url": "https://api.test/health",
    },
]

DNS = [
    {"domain": "api.test", "resolved_ip": "1.2.3.4", "record_type": "A"},
    {"domain": "api.test", "resolved_ip": "1.2.3.5", "record_type": "A"},
    {"domain": "cdn.test", "resolved_ip": None, "record_type": "A"},
]


def test_inventory_summary_totals_and_flags():
    report = analyze_inventory.summarize(INVENTORY)
    assert report["totals"] == {"endpoints": 2, "requests": 13, "flagged": 1}
    assert report["flagged"][0]["endpoint"] == "GET /v1/users/{id}"
    assert any("p95" in reason for reason in report["flagged"][0]["reasons"])


def test_inventory_cli_writes_reports(tmp_path):
    source = tmp_path / "api_inventory.json"
    source.write_text(json.dumps(INVENTORY))
    out = tmp_path / "report.json"
    assert analyze_inventory.main([str(source), "--out", str(out)]) == 0
    assert json.loads(out.read_text())["totals"]["endpoints"] == 2


def test_dns_summary_groups_domains():
    report = analyze_dns.summarize(DNS)
    assert report["totals"] == {"records": 3, "domains": 2, "unresolved": 1}
    assert report["domains"][0]["domain"] == "api.test"
    assert report["domains"][0]["ip_count"] == 2


def test_dns_cli_rejects_non_list(tmp_path):
    source = tmp_path / "dns.json"
    source.write_text(json.dumps({"nope": True}))
    assert analyze_dns.main([str(source)]) == 2
