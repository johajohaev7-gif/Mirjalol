"""O'rganish tizimi (1-qadam): foydalanuvchi o'rgatgan narsalarni eslab qolish.

Buyruqlar (chatda yoziladi, AI'ga yuborilmaydi, darhol bajariladi):
    "Eslab qol: men har kuni 7:00 da turaman"   -> fakt saqlanadi
    "Nimalarni bilasan?" / "xotira"             -> saqlangan faktlar ro'yxati
    "Unut: 7:00"                                -> matnida shu so'z bor faktlar o'chiriladi
Saqlangan faktlar har bir AI so'roviga kontekst sifatida qo'shiladi, shuning uchun AI
keyingi javoblarda ularni hisobga oladi.
"""
import re
from dataclasses import dataclass

from sqlalchemy import select
from sqlalchemy.orm import Session

from app.db import AuditLog, Device, Fact

MAX_FACTS_IN_PROMPT = 50

_REMEMBER = re.compile(r"^\s*(eslab\s+qol|esla|yodda\s+tut|remember|запомни)\s*[:,\-–]?\s*(?P<text>.+)$", re.I | re.S)
_FORGET = re.compile(r"^\s*(unut|esdan\s+chiqar|forget|забудь)\s*[:,\-–]?\s*(?P<text>.+)$", re.I | re.S)
_LIST = re.compile(r"^\s*(xotira|nimalarni\s+bilasan|men\s+haqimda\s+nima\s+bilasan|what\s+do\s+you\s+know|что\s+ты\s+знаешь)\s*\??\s*$", re.I)


@dataclass(frozen=True)
class MemoryReply:
    text: str


def facts_for(db: Session, device: Device) -> list[Fact]:
    return list(db.scalars(select(Fact).where(Fact.device_id == device.id).order_by(Fact.id)))


def prompt_block(facts: list[Fact]) -> str:
    if not facts:
        return ""
    lines = "\n".join(f"- {f.text}" for f in facts[-MAX_FACTS_IN_PROMPT:])
    return ("\n\nFoydalanuvchi senga o'rgatgan faktlar va afzalliklar (javob berishda hisobga ol, "
            "lekin so'ralmasa takrorlama):\n" + lines)


def handle_command(db: Session, device: Device, text: str) -> MemoryReply | None:
    """Xotira buyrug'i bo'lsa bajaradi va javob qaytaradi; bo'lmasa None."""
    if m := _REMEMBER.match(text):
        fact = m.group("text").strip().rstrip(".")
        if not fact:
            return MemoryReply("Nimani eslab qolay? Masalan: \"Eslab qol: qahvani shakarsiz ichaman\".")
        db.add(Fact(device_id=device.id, text=fact))
        db.add(AuditLog(device_id=device.id, action="memory.add", detail=fact[:200]))
        db.commit()
        return MemoryReply(f"Eslab qoldim: {fact}")
    if m := _FORGET.match(text):
        needle = m.group("text").strip().rstrip(".").lower()
        hits = [f for f in facts_for(db, device) if needle and needle in f.text.lower()]
        for f in hits:
            db.delete(f)
        db.add(AuditLog(device_id=device.id, action="memory.forget", detail=f"{needle[:100]} n={len(hits)}"))
        db.commit()
        if not hits:
            return MemoryReply(f"\"{needle}\" bo'yicha hech narsa topilmadi.")
        return MemoryReply("Unutdim: " + "; ".join(f.text for f in hits))
    if _LIST.match(text):
        facts = facts_for(db, device)
        if not facts:
            return MemoryReply("Hali menga hech narsa o'rgatmadingiz. \"Eslab qol: ...\" deb yozing.")
        return MemoryReply("Siz haqingizda bilganlarim:\n" + "\n".join(f"{i}. {f.text}" for i, f in enumerate(facts, 1)))
    return None
