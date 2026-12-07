# BACKEND DEPLOYMENT GUIDE

## 1. Local run

    cd python_backend
    python -m venv .venv && . .venv/bin/activate
    pip install -r requirements.txt
    export ANALYZER_API_TOKEN="$(python -c 'import secrets;print(secrets.token_urlsafe(32))')"
    export GEMINI_API_KEY="..."          # optional, only for AI analysis
    uvicorn main:app --host 127.0.0.1 --port 8000

Health check: curl -s http://127.0.0.1:8000/api/v1/health

SQLite file: ./analyzer.db by default. Override with ANALYZER_DB_URL, for example
sqlite+aiosqlite:////var/lib/analyzer/analyzer.db

## 2. Environment variables

| Name | Required | Purpose |
| --- | --- | --- |
| ANALYZER_API_TOKEN | for non-local access | Shared analyst token; loopback is allowed without it |
| GEMINI_API_KEY | for /analyze only | Google AI Studio key |
| GEMINI_MODEL | no | Overrides the default model |
| ANALYZER_DB_URL | no | SQLAlchemy async URL |
| ANALYZER_API / ANALYZER_SESSION | proxy only | Where the mitmproxy addon posts flows |

## 3. Authorized debug proxy

    mitmdump -s capture/proxy_manager.py --mode wireguard \
      --set analyzer_api=http://127.0.0.1:8000 --set analyzer_session=sess_xxx

- WireGuard mode is the documented way to route a single Android application into the proxy without touching the application.
- The inspected application must trust the debugging CA. Install it from mitm.it, or bundle it in a debug build you own.
- Do not bypass certificate pinning of third-party applications. Applications that pin will fail, and that failure is reported, not worked around.

## 4. Session key based decryption

    export SSLKEYLOGFILE=/tmp/keys.log

Only a client that explicitly writes the NSS key log can be decrypted. Validate lines with parsers.tls_metadata_parser.parse_keylog, which keeps a fingerprint and never the secret. For offline inspection in Wireshark set Preferences -> Protocols -> TLS -> (Pre)-Master-Secret log filename. TLS 1.3 cannot be decrypted from a private key alone.

## 5. Production notes

- Run behind a reverse proxy with TLS if the API is reachable from another machine, and keep ANALYZER_API_TOKEN set.
- SQLite suits one operator. For several concurrent operators switch ANALYZER_DB_URL to PostgreSQL with the asyncpg driver.
- Data is only as sensitive as the traffic inspected: restrict file permissions on analyzer.db and the key log.

## 6. Android side

The existing VPN capture remains the metadata source and needs no change to keep working. Phase 5 of the PRD (posting PACKET_METADATA and TLS_METADATA from the app) is a separate change to the Android uploader and is not part of this backend commit.

## 7. CI

The repository's GitHub token used to build this backend has only read:user and repo scopes, so a workflow file cannot be added by the assistant. To enable automated tests, add .github/workflows/python-backend.yml with a job that installs python_backend/requirements-test.txt and runs python -m pytest in that directory.


## 8. HAR import (no proxy needed)

If you already capture with a tool you are authorized to use, you do not need the proxy at all:

    SID=$(curl -s -X POST http://127.0.0.1:8000/api/v1/sessions \
      -H "Content-Type: application/json" \
      -d '{"label":"bb","target_package":"in-scope host","authorized_by":"me",
           "authorization_note":"program scope","authorization_confirmed":true}' \
      | python -c 'import sys,json;print(json.load(sys.stdin)["session_id"])')

    curl --data-binary @capture.har -H "Content-Type: application/json" \
      http://127.0.0.1:8000/api/v1/sessions/$SID/import/har

Then read it back:

    curl -s http://127.0.0.1:8000/api/v1/sessions/$SID/requests
    curl -s http://127.0.0.1:8000/api/v1/sessions/$SID/endpoints
    curl -s http://127.0.0.1:8000/api/v1/sessions/$SID/statistics
