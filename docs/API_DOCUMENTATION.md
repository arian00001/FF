# API_DOCUMENTATION

Base URL: http://127.0.0.1:8000  ·  All routes under /api/v1  ·  JSON in, JSON out.

## Authentication and authorization

Two independent gates.

1. Transport gate. Loopback callers are allowed. Any other caller must send the shared analyst token:

       X-Analyzer-Token: <ANALYZER_API_TOKEN>

   If ANALYZER_API_TOKEN is unset, only loopback callers can reach the API. Missing or wrong token on a non-local call returns 401.

2. Inspection gate. A session cannot be created without authorization_confirmed = true, a target_package and an authorized_by. Without it the API returns 400 and nothing is stored.

## Record kinds

| Kind | Endpoint | Meaning |
| --- | --- | --- |
| PACKET_METADATA | POST /traffic/metadata | Android VPN facts: IPs, ports, protocol, domain, byte counts, attribution confidence |
| TLS_METADATA | POST /traffic/metadata | ClientHello facts: SNI, ALPN, TLS version |
| APP_DEBUG_LOG | POST /traffic/metadata | Marker records from an owned debug build |
| DECRYPTED_HTTP | POST /requests, POST /responses | Real plaintext, only from an authorized plaintext source |

Metadata endpoints reject any record carrying method, url, headers, request_body or response_body with 422. Packet metadata can therefore never be stored as if it were a decoded API request.

## POST /api/v1/sessions

    {
      "label": "free fire session",
      "target_package": "com.example.ownedapp",
      "authorized_by": "operator name",
      "authorization_note": "own debug build, emulator",
      "authorization_confirmed": true
    }

201 returns session_id, status, created_at. 400 when authorization is incomplete.

## GET /api/v1/sessions

Lists recent sessions. GET /api/v1/sessions/{session_id} returns one. POST /api/v1/sessions/{session_id}/close marks it closed.

## POST /api/v1/traffic/metadata

    {
      "session_id": "sess_...",
      "records": [
        {"kind": "PACKET_METADATA", "source": "android-vpn", "domain": "example.test",
         "protocol": "TLS", "destination_ip": "203.0.113.10", "port": 443,
         "bytes_up": 512, "bytes_down": 4096, "attribution_confidence": "HIGH"},
        {"kind": "TLS_METADATA", "sni": "example.test", "alpn": "h2", "tls_version": "TLS1.3"}
      ]
    }

201 returns {"stored": n, "kind_scope": "metadata only"}. Max 500 records per call. Unknown fields are rejected (422).

## POST /api/v1/requests

    {
      "session_id": "sess_...",
      "exchange_id": "optional client id",
      "source": "authorized-debug-proxy",
      "decryption_status": "decrypted",
      "method": "POST",
      "url": "https://example.test/api/login",
      "headers": {"Content-Type": "application/json"},
      "body": "{\"user\":\"alice\"}",
      "connection_id": "c1"
    }

source is one of authorized-debug-proxy or own-app-instrumentation; anything else is 422. The response returns the stored record with redacted headers, redacted body, classified body_kind (json, form, text, multipart, binary, empty) and the redaction_warnings list.

## POST /api/v1/responses

    {
      "exchange_id": "ex_...",
      "status_code": 200,
      "headers": {"Content-Type": "application/json"},
      "body": "{\"ok\":true}",
      "duration_ms": 120
    }

Attaches the response to the stored request. 404 when the exchange id is unknown.

## GET /api/v1/sessions/{session_id}/requests

Returns total plus a page of requests, each with has_response, sizes, timing, source and decryption_status.

## GET /api/v1/sessions/{session_id}/responses

Returns only exchanges that have a response.

## GET /api/v1/sessions/{session_id}/endpoints

Groups exchanges by method and normalised path template (numeric segments, UUIDs and long hex become {id}, {uuid}, {hex}). Returns requests, errors, error_rate, avg_duration_ms, max_duration_ms, response_bytes and a sample URL per template.

## GET /api/v1/sessions/{session_id}/statistics

Returns totals, record_kinds, protocols, top_domains, attribution_confidence, request summary (methods, content types, JSON top-level fields per endpoint), response summary (status counts, failures, slowest), endpoint list, and an unavailable_plaintext_note.

## POST /api/v1/sessions/{session_id}/analyze

Builds the evidence prompt from stored records, sends it to Gemini and stores the result.

- 409 when the session holds no plaintext HTTP records: packet metadata alone is not analysable as HTTP.
- 503 when GEMINI_API_KEY is missing or the model call fails. The API never substitutes invented analysis.

The stored content follows a fixed schema: summary, endpoints, methods, json_fields, failed_requests, slowest_endpoint, patterns, unavailable, observations, inferences.

## GET /api/v1/sessions/{session_id}/analyses

Returns previous analyses, newest first.

## GET /api/v1/health

    {"status": "ok", "version": "1.0.0", "database": "configured",
     "gemini_configured": false, "analyst_token_configured": true}

## Error format

FastAPI's standard body: {"detail": "..."} with 400 (authorization), 401 (token), 404 (unknown session or exchange), 409 (nothing analysable), 422 (schema or record-kind violation), 503 (Gemini unavailable).

## What the API will never do

- Present packet or TLS metadata as a decoded API request.
- Return an empty body as if a body had been read: unreadable content is reported as unavailable with the note "Encrypted or unavailable — no authorized plaintext source."
- Store Authorization, Cookie, password, token, api-key or similar values: they are replaced with [REDACTED] and listed in redaction_warnings.


## POST /api/v1/sessions/{session_id}/import/har

Imports a HAR 1.2 capture produced by a tool you already run (browser devtools, Burp, mitmproxy, Charles). The HAR file is the request body:

    curl --data-binary @capture.har \
      -H "Content-Type: application/json" \
      http://127.0.0.1:8000/api/v1/sessions/$SID/import/har

Returns {"imported": n, "with_response": n, "skipped": n}.

- Entries are stored with source = har-import and decryption_status = plaintext, because the capturing tool already held plaintext; this backend decrypted nothing.
- Request and response headers, bodies, timing and sizes are kept, with redaction applied exactly as on /requests.
- A base64 response body that is not valid UTF-8 is treated as binary: the size is kept, the bytes are not stored as text.
- Entries without a method or URL are skipped and counted.
- 422 when the body is not JSON, is not a HAR document, or contains no usable entries.
