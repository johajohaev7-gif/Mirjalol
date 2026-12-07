"""Qurilma tokenlari. Serverda faqat SHA-256 xeshi saqlanadi, tokenning o'zi emas."""
import hashlib
import secrets

from sqlalchemy import select
from sqlalchemy.orm import Session

from datetime import timedelta, timezone

from app.db import AuditLog, Device, PairingCode, utcnow

PAIRING_TTL = timedelta(minutes=10)
PAIRING_MAX_ATTEMPTS = 5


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


def _aware(dt):
    return dt if dt.tzinfo else dt.replace(tzinfo=timezone.utc)


def create_pairing_code(db: Session) -> str:
    """Yangi 6 xonali ulanish kodi. Oldingi ishlatilmagan kodlar bekor bo'ladi."""
    for old in db.scalars(select(PairingCode).where(PairingCode.used.is_(False))):
        old.used = True
    code = f"{secrets.randbelow(1_000_000):06d}"
    db.add(PairingCode(code_hash=hash_token(code), expires_at=utcnow() + PAIRING_TTL))
    db.add(AuditLog(action="pairing.create"))
    db.commit()
    return code


def redeem_pairing_code(db: Session, code: str, device_name: str) -> str | None:
    """Kod to'g'ri bo'lsa yangi qurilma yaratib tokenini qaytaradi. 5 ta noto'g'ri urinishdan keyin kod yonadi."""
    active = db.scalar(select(PairingCode).where(PairingCode.used.is_(False)).order_by(PairingCode.id.desc()))
    if active is None or _aware(active.expires_at) < utcnow() or active.attempts >= PAIRING_MAX_ATTEMPTS:
        return None
    if not secrets.compare_digest(active.code_hash, hash_token(code.strip())):
        active.attempts += 1
        db.add(AuditLog(action="pairing.fail"))
        db.commit()
        return None
    active.used = True
    db.commit()
    return create_device(db, device_name)
