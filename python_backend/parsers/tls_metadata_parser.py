"""TLS ClientHello and key log parsing. No key derivation is implemented."""

from __future__ import annotations

import struct

from security.secret_manager import describe_secret_line

TLS_VERSIONS = {
    0x0301: "TLS1.0",
    0x0302: "TLS1.1",
    0x0303: "TLS1.2",
    0x0304: "TLS1.3",
}

EXT_SERVER_NAME = 0x0000
EXT_ALPN = 0x0010
EXT_SUPPORTED_VERSIONS = 0x002B


def _read_extensions(data: bytes, index: int, end: int) -> dict:
    sni = None
    alpn: list[str] = []
    versions: list[int] = []
    while index + 4 <= end:
        ext_type, ext_len = struct.unpack("!HH", data[index : index + 4])
        index += 4
        body = data[index : index + ext_len]
        index += ext_len
        if ext_type == EXT_SERVER_NAME and len(body) > 5:
            name_len = struct.unpack("!H", body[3:5])[0]
            raw_name = body[5 : 5 + name_len]
            try:
                sni = raw_name.decode("idna")
            except UnicodeError:
                # the idna codec rejects some real-world names; keep the bytes readable
                sni = raw_name.decode("latin-1", errors="replace")
        elif ext_type == EXT_ALPN and len(body) > 2:
            cursor = 2
            while cursor < len(body):
                size = body[cursor]
                alpn.append(body[cursor + 1 : cursor + 1 + size].decode("latin-1"))
                cursor += 1 + size
        elif ext_type == EXT_SUPPORTED_VERSIONS and len(body) > 1:
            count = body[0] // 2
            for i in range(count):
                versions.append(struct.unpack("!H", body[1 + i * 2 : 3 + i * 2])[0])
    return {"sni": sni, "alpn": alpn, "supported_versions": versions}


def parse_client_hello(data: bytes) -> dict | None:
    """Accepts a full TLS record or a bare handshake message."""
    try:
        index = 0
        if data[0] == 0x16:
            index = 5
        if data[index] != 0x01:
            return None
        index += 4
        legacy_version = struct.unpack("!H", data[index : index + 2])[0]
        index += 2 + 32
        session_len = data[index]
        index += 1 + session_len
        cipher_len = struct.unpack("!H", data[index : index + 2])[0]
        index += 2
        cipher_count = cipher_len // 2
        index += cipher_len
        comp_len = data[index]
        index += 1 + comp_len
        extensions: dict = {"sni": None, "alpn": [], "supported_versions": []}
        if index + 2 <= len(data):
            ext_total = struct.unpack("!H", data[index : index + 2])[0]
            index += 2
            extensions = _read_extensions(data, index, min(index + ext_total, len(data)))
        chosen = max(extensions["supported_versions"]) if extensions["supported_versions"] else legacy_version
        return {
            "tls_version": TLS_VERSIONS.get(chosen, hex(chosen)),
            "legacy_version": TLS_VERSIONS.get(legacy_version, hex(legacy_version)),
            "sni": extensions["sni"],
            "alpn": extensions["alpn"],
            "cipher_suite_count": cipher_count,
            "offered_versions": [TLS_VERSIONS.get(v, hex(v)) for v in extensions["supported_versions"]],
        }
    except (IndexError, struct.error):
        return None


def parse_keylog(text: str) -> list[dict]:
    """Validates key log lines and keeps only fingerprints, never the secrets."""
    out: list[dict] = []
    for line in text.splitlines():
        described = describe_secret_line(line)
        if described:
            out.append(described)
    return out
