"""AI miyasi (2-bosqich): suhbat xotirasi + LLM. 7-bosqichdan boshlab shu yerga modul
vositalari (tool use) va Ruxsatlar tekshiruvi ulanadi."""
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.brain import memory
from app.brain.providers import complete_streaming, ChatTurn, LLMProvider, LLMResult
from app.db import AuditLog, Conversation, Device, Message

SYSTEM_PROMPT = """Sen Mirjalol 2.0 — foydalanuvchining shaxsiy AI yordamchisisan.
Foydalanuvchi qaysi tilda yozsa, o'sha tilda javob ber (ko'pincha o'zbek tilida).
Aniq, foydali va qisqa javob ber; murakkab vazifani bosqichlarga bo'lib, reja taklif qil.
Hissiyotlarni taqlid qilma. Bilmagan narsangni bilmasligingni ayt.
Hozircha sen faqat matnli suhbat qila olasan: internetda qidirish, to'lov, savdo, fayllar yoki
qurilmani boshqarish kabi amallarni bajara olmaysan. Bunday amalni bajardim deb hech qachon aytma;
kerak bo'lsa, foydalanuvchi o'zi qanday bajarishini tushuntir.
Foydalanuvchi "Eslab qol: ..." deb yozib senga yangi narsalarni o'rgatishi mumkin.
Telefon ekranida o'qiladi: uzun jadval va ortiqcha formatlashdan qoch."""


class Brain:
    def __init__(self, provider: LLMProvider, history_limit: int = 40):
        self.provider = provider
        self.history_limit = history_limit

    def _conversation(self, db: Session, device: Device, conversation_id: int | None) -> Conversation:
        if conversation_id is not None:
            conv = db.get(Conversation, conversation_id)
            if conv is not None and conv.device_id == device.id:
                return conv
        conv = Conversation(device_id=device.id)
        db.add(conv)
        db.flush()
        return conv

    def _history(self, db: Session, conv: Conversation) -> list[ChatTurn]:
        rows = db.scalars(
            select(Message)
            .where(Message.conversation_id == conv.id)
            .order_by(Message.id.desc())
            .limit(self.history_limit)
        ).all()
        turns = [ChatTurn(m.role, m.content) for m in reversed(rows)]
        # API birinchi xabar "user" bo'lishini talab qiladi.
        while turns and turns[0].role != "user":
            turns.pop(0)
        return turns

    async def chat(self, db: Session, device: Device, text: str, conversation_id: int | None,
                   on_delta=None) -> tuple[int, LLMResult]:
        conv = self._conversation(db, device, conversation_id)
        command = memory.handle_command(db, device, text)
        if command is not None:
            result = LLMResult(text=command.text, model="memory")
            if on_delta:
                on_delta(result.text)
        elif on_delta:
            history = self._history(db, conv) + [ChatTurn("user", text)]
            system = SYSTEM_PROMPT + memory.prompt_block(memory.facts_for(db, device))
            result = await complete_streaming(self.provider, system, history, on_delta)
        else:
            history = self._history(db, conv) + [ChatTurn("user", text)]
            system = SYSTEM_PROMPT + memory.prompt_block(memory.facts_for(db, device))
            result = await self.provider.complete(system, history)
        # Xabarlar faqat muvaffaqiyatli javobdan keyin saqlanadi, shunda tarix "user, user" bo'lib qolmaydi.
        db.add(Message(conversation_id=conv.id, role="user", content=text))
        db.add(Message(conversation_id=conv.id, role="assistant", content=result.text))
        db.add(AuditLog(device_id=device.id, action="chat", detail=f"conv={conv.id} model={result.model} refused={result.refused}"))
        db.commit()
        return conv.id, result
