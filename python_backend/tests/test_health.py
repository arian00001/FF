import json
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import pytest

from scripts import api_health


class JsonHandler(BaseHTTPRequestHandler):
    def do_GET(self):
        body = json.dumps({"ok": True}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *args):
        pass


@pytest.fixture
def local_endpoint():
    server = ThreadingHTTPServer(("127.0.0.1", 0), JsonHandler)
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    try:
        yield f"http://127.0.0.1:{server.server_address[1]}/health"
    finally:
        server.shutdown()
        server.server_close()


def test_probe_reports_every_check(local_endpoint):
    result = api_health.check_endpoint(local_endpoint, allow_hosts={"127.0.0.1"})
    assert result["status"] == api_health.OK
    assert result["http_status"] == 200
    assert result["json_valid"] is True
    assert result["checks"]["dns"]["ok"] is True
    assert result["checks"]["tcp"]["ok"] is True
    assert "tls" not in result["checks"]


def test_host_outside_the_allowlist_is_never_contacted(local_endpoint):
    result = api_health.check_endpoint(local_endpoint, allow_hosts={"example.com"})
    assert result["status"] == api_health.REFUSED
    assert result["checks"] == {}


def test_refuses_to_run_without_an_authorised_host(local_endpoint, tmp_path, capsys):
    inventory = tmp_path / "inventory.json"
    inventory.write_text(json.dumps({"endpoints": [{"url": local_endpoint}]}))
    assert api_health.main([str(inventory)]) == 2
    assert "refusing to run" in capsys.readouterr().err.lower()


def test_inventory_supplies_urls_and_allowlist(local_endpoint, tmp_path):
    inventory = tmp_path / "inventory.json"
    inventory.write_text(
        json.dumps({"authorized_hosts": ["127.0.0.1"], "endpoints": [{"url": local_endpoint}]})
    )
    report = tmp_path / "report.json"
    table = tmp_path / "report.csv"
    assert api_health.main([str(inventory), "--out", str(report), "--csv", str(table)]) == 0
    assert json.loads(report.read_text())[0]["status"] == "OK"
    assert "http_status" in table.read_text()


def test_inventory_sample_url_is_used(tmp_path):
    inventory = tmp_path / "api_inventory.json"
    inventory.write_text(
        json.dumps(
            {
                "authorized_hosts": ["api.test"],
                "endpoints": [{"endpoint": "GET /health", "sample_url": "https://api.test/health"}],
            }
        )
    )
    urls, allowed = api_health.load_endpoints(str(inventory))
    assert urls == ["https://api.test/health"]
    assert allowed == {"api.test"}


def test_scrub_hides_secrets_in_query():
    scrubbed = api_health.scrub("https://api.test/a?token=abc&q=1")
    assert "abc" not in scrubbed
    assert "token=[REDACTED]" in scrubbed
    assert "q=1" in scrubbed


def test_invalid_url_is_reported_not_probed():
    result = api_health.check_endpoint("ftp://api.test/x", allow_hosts={"api.test"})
    assert result["status"] == api_health.INVALID
