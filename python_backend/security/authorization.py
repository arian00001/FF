"""Explicit authorization gate for inspection."""

from __future__ import annotations

import hmac
import os


class AuthorizationError(Exception):
    pass


def assert_confirmed(confirmed: bool, target_package: str, authorized_by: str) -> None:
    if not confirmed:
        raise AuthorizationError(
            "Inspection requires explicit confirmation that you own or are authorized to inspect the target."
        )
    if not target_package.strip():
        raise AuthorizationError("A target package or host is required so the scope is recorded.")
    if not authorized_by.strip():
        raise AuthorizationError("The authorizing person must be recorded.")


def token_matches(supplied: str | None) -> bool:
    expected = os.environ.get("ANALYZER_API_TOKEN", "").strip()
    if not expected:
        return False
    if not supplied:
        return False
    return hmac.compare_digest(supplied, expected)


def is_loopback(host: str | None) -> bool:
    return host in {"127.0.0.1", "::1", "localhost"}


def allow_request(client_host: str | None, supplied_token: str | None) -> bool:
    """Local workstation use is allowed; anything else needs the shared token."""
    if is_loopback(client_host):
        return True
    return token_matches(supplied_token)
