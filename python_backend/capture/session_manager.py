"""Session lifecycle with the authorization gate in front of it."""

from __future__ import annotations

import uuid

from sqlalchemy.ext.asyncio import AsyncSession

from database import repository
from security.authorization import assert_confirmed


async def open_session(
    db: AsyncSession, *, label: str, target_package: str, authorized_by: str,
    authorization_note: str, confirmed: bool
):
    assert_confirmed(confirmed, target_package, authorized_by)
    return await repository.create_session(
        db,
        id=f"sess_{uuid.uuid4().hex[:16]}",
        label=label or target_package,
        target_package=target_package,
        authorized_by=authorized_by,
        authorization_note=authorization_note,
    )
