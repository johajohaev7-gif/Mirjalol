"""Mirjalol 2.0 server (2-bosqich): autentifikatsiya, AI miyasi, suhbat xotirasi."""
import asyncio
import json
from collections.abc import AsyncIterator, Iterator
from contextlib import asynccontextmanager

from fastapi import Depends, FastAPI, Header, HTTPException, Request
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field
from sqlalchemy.orm import Session, sessionmaker

from app.brain import memory, uzbek
from app.brain.orchestrator import Brain
from app.brain.providers import LLMProvider, ProviderError, build_provider
from app.config import Settings, load_settings
from app.db import Device, make_session_factory
from app.security import find_device, redeem_pairing_code

VERSION = "0.2.0"


class ChatRequest(BaseModel):
    message: str = Field(min_length=1, max_length=8000)
    conversation_id: int | None = None


class PairRequest(BaseModel):
    code: str = Field(pattern=r"^\s*\d{6}\s*$")
    device_name: str = Field(default="Telefon", min_length=1, max_length=100)


class ChatResponse(BaseModel):
    conversation_id: int
    reply: str
    model: str
    refused: bool


def create_app(settings: Settings | None = None, provider: LLMProvider | None = None,
               session_factory: sessionmaker | None = None) -> FastAPI:
    settings = settings or load_settings()

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        # Mahalliy modelni oldindan yuklab qo'yish: birinchi javob ham tez bo'lsin.
        warm = getattr(app.state.brain.provider, "warm_up", None)
        task = asyncio.create_task(warm()) if warm else None
        yield
        if task and not task.done():
            task.cancel()

    app = FastAPI(title="Mirjalol 2.0", version=VERSION, lifespan=lifespan)
    app.state.sessions = session_factory or make_session_factory(settings.database_url)
    app.state.brain = Brain(
        provider or build_provider(settings.llm_provider, settings.model, settings.effort, settings.ollama_url),
        settings.history_limit,
        uzbek.load() if provider is None else None,  # testlarda toza tarix
    )
    app.state.provider_name = "custom" if provider else settings.llm_provider

    def get_db(request: Request) -> Iterator[Session]:
        with request.app.state.sessions() as db:
            yield db

    def get_device(authorization: str | None = Header(default=None), db: Session = Depends(get_db)) -> Device:
        if not authorization or not authorization.startswith("Bearer "):
            raise HTTPException(401, "Token kerak")
        device = find_device(db, authorization.removeprefix("Bearer ").strip())
        if device is None:
            raise HTTPException(401, "Token noto'g'ri yoki bekor qilingan")
        return device

    @app.get("/health")
    def health() -> dict:
        return {"status": "ok", "version": VERSION, "provider": app.state.provider_name}

    @app.post("/v1/pair")
    def pair(body: PairRequest, db: Session = Depends(get_db)) -> dict:
        token = redeem_pairing_code(db, body.code, body.device_name)
        if token is None:
            raise HTTPException(403, "Ulanish kodi noto'g'ri yoki muddati o'tgan. Serverdagi oynadan yangi kodni oling.")
        return {"token": token, "device": body.device_name}

    @app.get("/v1/me")
    def me(device: Device = Depends(get_device)) -> dict:
        return {"device": device.name}

    @app.get("/v1/memory")
    def list_memory(device: Device = Depends(get_device), db: Session = Depends(get_db)) -> list[dict]:
        return [{"id": f.id, "text": f.text} for f in memory.facts_for(db, device)]

    @app.post("/v1/chat", response_model=ChatResponse)
    async def chat(body: ChatRequest, request: Request, device: Device = Depends(get_device),
                   db: Session = Depends(get_db)) -> ChatResponse:
        try:
            conv_id, result = await request.app.state.brain.chat(db, device, body.message.strip(), body.conversation_id)
        except ProviderError as e:
            raise HTTPException(e.status_code, str(e)) from e
        return ChatResponse(conversation_id=conv_id, reply=result.text, model=result.model, refused=result.refused)

    @app.post("/v1/chat/stream")
    async def chat_stream(body: ChatRequest, request: Request, device: Device = Depends(get_device)) -> StreamingResponse:
        """Javob tayyor bo'lishini kutmasdan, so'zma-so'z yuboradi (NDJSON: har qatorda bitta JSON)."""
        queue: asyncio.Queue[dict | None] = asyncio.Queue()
        sessions = request.app.state.sessions
        brain = request.app.state.brain

        async def run() -> None:
            try:
                with sessions() as db:
                    conv_id, result = await brain.chat(
                        db, device, body.message.strip(), body.conversation_id,
                        on_delta=lambda d: queue.put_nowait({"delta": d}),
                    )
                await queue.put({"done": True, "conversation_id": conv_id, "reply": result.text,
                                 "model": result.model, "refused": result.refused})
            except ProviderError as e:
                await queue.put({"error": str(e), "status": e.status_code})
            except Exception:  # noqa: BLE001 - foydalanuvchiga ichki tafsilot ko'rsatilmaydi
                await queue.put({"error": "Serverda kutilmagan xato.", "status": 500})
            finally:
                await queue.put(None)

        async def lines() -> AsyncIterator[bytes]:
            task = asyncio.create_task(run())
            try:
                while (item := await queue.get()) is not None:
                    yield (json.dumps(item, ensure_ascii=False) + "\n").encode()
            finally:
                if not task.done():
                    task.cancel()

        return StreamingResponse(lines(), media_type="application/x-ndjson")

    return app


# Ishga tushirish: uvicorn app.main:create_app --factory --host 0.0.0.0 --port 8000
