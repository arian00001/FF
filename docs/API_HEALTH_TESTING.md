# API health testing guide

`python_backend/scripts/api_health.py` is an availability probe for endpoints **you own or
are explicitly authorised to test**.

## Safety model

- **Allow-list required.** Every probed host must be named with `--allow-host` or listed
  under `"authorized_hosts"` in the input file. With no allow-list the tool exits with
  code 2 and sends nothing.
- **No replay.** It sends one `GET` with a fixed user agent. Captured request bodies,
  cookies, authorization headers and tokens are never reused, so an auth, payment,
  account-creation or matchmaking request can never be re-fired by accident.
- **Secrets stay out of reports.** Query parameters whose name looks sensitive
  (token, key, secret, pass, auth, sig, session, code, cookie) are written as
  `[REDACTED]` in every report.

## Usage

    python api_health.py api_inventory.json --allow-host api.yourdomain.dev
    python api_health.py --url https://api.yourdomain.dev/health --allow-host api.yourdomain.dev
    python api_health.py --file endpoints.json --timeout 10 --retries 2 --out report.json --csv report.csv

`endpoints.json` can be a bare list of URLs, a list of `{"url": ...}` objects, or

    {"authorized_hosts": ["api.yourdomain.dev"], "endpoints": ["https://api.yourdomain.dev/health"]}

`api_inventory.json` from the Termux export works directly: it supplies the URLs through
each row's `sample_url`.

## What each probe checks

| Check | Result |
| --- | --- |
| DNS | resolved addresses, or the resolver error |
| TCP | connect success and handshake time to the port |
| TLS | negotiated version, certificate `notAfter`, issuer; a failed chain gives `TLS_FAILED` |
| HTTP | status code, response time, byte count, content type |
| JSON | `true`/`false` when the response looks like JSON, `null` otherwise |

Statuses: `OK`, `REFUSED` (not allow-listed), `INVALID` (not http/https), `DNS_FAILED`,
`TCP_FAILED`, `TLS_FAILED`, `HTTP_ERROR`.

`--insecure` skips certificate validation for a local test server; it is reported as
`validated: false` and should never be used against a real endpoint.

Exit code is 0 only when every probed endpoint returned `OK`.

## Reports

`--out report.json` writes the full structure including every check. `--csv report.csv`
writes the flat table (`url, status, http_status, response_ms, json_valid, attempts, error`).
