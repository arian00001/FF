# PYTHON_API_RESEARCH

Research performed before implementation. Every claim below comes from the listed official documentation or from the Android platform documentation already cited in docs/GOOGLE_RESEARCH.md.

## 1. Sources

| Source | What was taken from it |
| --- | --- |
| https://docs.mitmproxy.org/stable/concepts/modes/ | Proxy modes, certificate installation through mitm.it, the warning that Android apps often bypass the system HTTP proxy, WireGuard mode for per-device or per-app capture |
| https://wiki.wireshark.org/TLS | TLS decryption paths: RSA private key only works for non-forward-secret suites, TLS 1.3 has none; (Pre)-Master-Secret log file is the supported route |
| https://docs.python.org/3/library/ssl.html | ssl.SSLContext, keylog_filename for writing TLS secrets in NSS key log format |
| https://cryptography.io/en/latest/ | Used only for certificate inspection helpers; no key derivation is implemented |
| https://developer.android.com/develop/connectivity/vpn | VpnService limits, one active VPN, userspace forwarding (see GOOGLE_RESEARCH.md) |
| https://ai.google.dev/gemini-api/docs/quickstart | google-genai SDK, API key from AI Studio, structured output through response_format with a Pydantic schema |

## 2. Supported protocols

| Layer | Supported in this backend | How |
| --- | --- | --- |
| HTTP/1.1 | Yes, full request and response | h11 state machine over raw bytes |
| HTTP/2 | Yes, headers and data framing | h2 connection state machine |
| HTTP/3 over QUIC | No plaintext | QUIC is encrypted end to end; only packet metadata is available |
| WebSocket | Metadata only | Handshake headers and frame headers; no payload interpretation |
| DNS | Metadata only | Queries and answers arrive as metadata from the Android side |
| TLS | Metadata only, plus plaintext only when a key log or a proxy provides it | TLS parser reads ClientHello and key log lines |
| Protobuf | Wire format only without a schema | Field numbers, wire types and lengths; no invented field names |

## 3. TLS versions and what each allows

- TLS 1.2: decryption from a session key log, or from an RSA private key only when the connection used RSA key exchange. Modern servers negotiate ECDHE, so the private key alone is not enough.
- TLS 1.3: every handshake after ServerHello is encrypted, and RSA key exchange does not exist. Decryption requires the (Pre)-Master-Secret log produced by the client. There is no other supported route.
- SSLv3 and TLS 1.0/1.1: parsed for metadata only; not supported for decryption.

## 4. Certificate trust requirements

- A debugging proxy terminates TLS, so the inspected application must trust the proxy CA. On Android this means installing the CA as a user certificate for ordinary apps, and as a system certificate only on a device the tester controls (for example an emulator with a writable system partition).
- Applications that pin certificates will reject the proxy. Bypassing pinning of a third-party application is out of scope and is not implemented.
- Android 7 and later do not trust user certificates for application traffic by default unless the application opts in through its network security configuration. Applications we own can opt in for debug builds only.

## 5. Session key requirements

- A key log in NSS format is the only accepted secret input. Each line is LABEL, a space, the client random or an empty field, and the secret in hex.
- The backend validates that a line is well formed and stores only a fingerprint (label, length, first 8 hex characters), never the full secret.
- No guessing, brute force or key derivation is implemented.

## 6. HTTP/2 limitations

- HPACK header blocks arrive compressed. Without the full connection byte stream the block cannot be decoded, so a partial capture yields a framing error rather than invented headers.
- Streams interleave, so a request and its response must be correlated by stream id, not by order.
- Server push exists in the protocol but is not modelled here.

## 7. QUIC limitations

- QUIC combines transport and TLS 1.3, and its headers are encrypted beyond the Initial packet. Only version, connection id length and packet type are readable.
- HTTP/3 request content cannot be obtained without the QUIC keys, so the dashboard reports it as unavailable rather than empty.

## 8. Android compatibility

- The existing VpnService capture stays the metadata source. It cannot provide plaintext for HTTPS.
- Plaintext for an app we own comes from an OkHttp interceptor in a debug build, or from a debugging proxy that the app trusts.
- The WireGuard mode of mitmproxy is the practical way to route a single Android application into the proxy without changing the app.

## 9. Legal and authorization boundaries

- Only applications and test servers that the operator owns or is explicitly authorized to inspect.
- Every session record stores who authorized it and the target package, and a session cannot be created without an explicit confirmation flag.
- No third-party pinning bypass, no modification of third-party applications, no decryption without a provided secret.
- Redaction runs before storage, so secrets do not reach the database or the AI prompt.

## 10. Decisions taken from the research

1. Keep the Android VPN engine untouched and accept its records as PACKET_METADATA.
2. Store plaintext only when the record declares an authorized plaintext source, and reject plaintext records that do not.
3. Use the key log as the only TLS secret input.
4. Report encrypted or missing content as unavailable, never as an empty body.
5. Use google-genai with a Pydantic response schema so the model answers in a fixed shape, and pass it only redacted stored records.
