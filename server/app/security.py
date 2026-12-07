"""Qurilma tokenlari. Serverda faqat SHA-256 xeshi saqlanadi, tokenning o'zi emas."""
import hashlib
import secrets

from sqlalchemy import select
from sqlalchemy.orm import Session

from app.db import AuditLog, Device


def hash_token(token: str) -> str:
    return hashlib.sha256(token.encode()).hexdigest()


def create_device(db: Session, name: str) -> str:
    token = "mj_" + secrets.token_urlsafe(32)
    device = Device(name=name, token_hash=hash_token(token))
    db.add(device)
    db.flush()
    db.add(AuditLog(device_id=device.id, action="device.create", detail=name))
    db.commit()
    return token


def find_device(db: Session, token: str) -> Device | None:
    device = db.scalar(select(Device).where(Device.token_hash == hash_token(token)))
    if device is None or device.revoked:
        return None
    return device
