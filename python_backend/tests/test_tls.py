import struct

from parsers import tls_metadata_parser


def build_client_hello(sni: str = "example.test") -> bytes:
    def extension(kind: int, body: bytes) -> bytes:
        return struct.pack("!HH", kind, len(body)) + body

    sni_body = struct.pack("!H", len(sni) + 3) + b"\x00" + struct.pack("!H", len(sni)) + sni.encode()
    protocols = [b"h2", b"http/1.1"]
    alpn_list = b"".join(bytes([len(p)]) + p for p in protocols)
    alpn_body = struct.pack("!H", len(alpn_list)) + alpn_list
    versions = [0x0304, 0x0303]
    version_body = bytes([len(versions) * 2]) + b"".join(struct.pack("!H", v) for v in versions)

    extensions = extension(0x0000, sni_body) + extension(0x0010, alpn_body) + extension(0x002B, version_body)
    body = (
        struct.pack("!H", 0x0303)
        + b"\x00" * 32
        + b"\x00"
        + struct.pack("!H", 2)
        + struct.pack("!H", 0x1301)
        + b"\x01\x00"
        + struct.pack("!H", len(extensions))
        + extensions
    )
    handshake = b"\x01" + struct.pack("!I", len(body))[1:] + body
    return b"\x16\x03\x01" + struct.pack("!H", len(handshake)) + handshake


def test_client_hello_yields_sni_alpn_and_version():
    parsed = tls_metadata_parser.parse_client_hello(build_client_hello())
    assert parsed is not None
    assert parsed["sni"] == "example.test"
    assert parsed["alpn"] == ["h2", "http/1.1"]
    assert parsed["tls_version"] == "TLS1.3"
    assert parsed["legacy_version"] == "TLS1.2"
    assert parsed["cipher_suite_count"] == 1


def test_returns_none_for_non_handshake_bytes():
    assert tls_metadata_parser.parse_client_hello(b"\x17\x03\x03\x00\x01\x00") is None


def test_keylog_is_fingerprinted_never_stored():
    secret = "ab" * 32
    text = f"CLIENT_RANDOM {'cd' * 32} {secret}\nSERVER_TRAFFIC_SECRET_0 {'ef' * 32} {secret}\nbroken line\n"
    parsed = tls_metadata_parser.parse_keylog(text)
    assert len(parsed) == 2
    assert parsed[0]["label"] == "CLIENT_RANDOM"
    assert parsed[0]["length"] == "32"
    assert secret not in str(parsed)
