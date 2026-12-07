# Termux guide

Everything here runs on the phone, offline, with the standard library only.

## 1. Get the export bundle

Start the backend once (on the phone or on a laptop in the same network), then:

    SID=<your session id>
    curl -o termux.zip "http://127.0.0.1:8000/api/v1/sessions/$SID/export/termux"

The zip contains:

| File | Contents |
| --- | --- |
| `api_inventory.json` | one row per endpoint (method + path template), hosts, counts, status mix, p50/p95 latency, error rate |
| `dns_records.json` | every DNS record with domain, resolved IP, record type |
| `connections.json` | TCP/UDP metadata: IPs, port, protocol, SNI, ALPN, TLS version, byte counters |
| `events.json` | only records the capture side actually labelled as events; empty when nothing was labelled |
| `authorized_requests.har` | HAR 1.2, only exchanges that genuinely have a response |
| `capture_summary.json` | totals, top hosts, payload-visibility mix, redaction count and an explicit limitations list |

Nothing is invented: a field that was never captured is absent, and the summary states
which limits applied to that session.

## 2. Install

    pkg update && pkg install python
    mkdir -p ~/ffcap && cd ~/ffcap
    unzip termux.zip

## 3. Analyse

    python analyze_inventory.py api_inventory.json
    python analyze_inventory.py api_inventory.json --csv endpoints.csv --out inventory_report.json
    python analyze_dns.py dns_records.json --out dns_report.json

`analyze_inventory.py` flags endpoints with an error rate above 10%, a p95 above 1000 ms,
or no captured response.

## 4. Health-check your own endpoints

    python api_health.py api_inventory.json --allow-host api.yourdomain.dev

`--allow-host` is mandatory. Without it the tool exits before sending anything.
See `docs/API_HEALTH_TESTING.md`.

## 5. What the bundle cannot contain

- HTTPS/QUIC payloads are never decrypted. A row shows metadata and `ENCRYPTED` visibility.
- Multipart part bodies are not stored; only their metadata.
- Binary bodies keep their size but not their bytes.
- Credentials, cookies and tokens are replaced with `[REDACTED]` before storage, so the
  bundle never carries them.
