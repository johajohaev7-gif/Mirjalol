"""LLM provayderlari. AI miyasi faqat LLMProvider interfeysini biladi, shuning uchun
provayderni almashtirish (yoki mahalliy model qo'shish) qolgan kodga tegmaydi."""
from dataclasses import dataclass
import json
import os
from collections.abc import AsyncIterator, Callable
from typing import Protocol

import anthropic
import httpx


@dataclass(frozen=True)
class ChatTurn:
    role: str  # "user" | "assistant"
    content: str


@dataclass(frozen=True)
class LLMResult:
    text: str
    model: str
    refused: bool = False


class ProviderError(Exception):
    """Foydalanuvchiga ko'rsatsa bo'ladigan xato (kalitlar yoki ichki tafsilotsiz)."""

    def __init__(self, message: str, status_code: int = 502):
        super().__init__(message)
        self.status_code = status_code


class LLMProvider(Protocol):
    async def complete(self, system: str, history: list[ChatTurn]) -> LLMResult: ...


Delta = Callable[[str], None]


async def complete_streaming(provider, system: str, history: list[ChatTurn], on_delta: Delta) -> LLMResult:
    """Provayder oqim (stream) qo'llasa, matn bo'laklarini on_delta'ga beradi; aks holda butun javobni."""
    if hasattr(provider, "stream"):
        return await provider.stream(system, history, on_delta)
    result = await provider.complete(system, history)
    on_delta(result.text)
    return result


class EchoProvider:
    """Kalitsiz sinov rejimi. Haqiqiy AI emas va buni javobda aytadi."""

    async def complete(self, system: str, history: list[ChatTurn]) -> LLMResult:
        last = history[-1].content if history else ""
        return LLMResult(text=f"[sinov rejimi, AI ulanmagan] Siz yozdingiz: {last}", model="echo")


class AnthropicProvider:
    """Claude Messages API. Kalit ANTHROPIC_API_KEY yoki `ant auth login` profilidan olinadi."""

    def __init__(self, model: str, effort: str, client: anthropic.AsyncAnthropic | None = None):
        self.model = model
        self.effort = effort
        self.client = client or anthropic.AsyncAnthropic()

    async def complete(self, system: str, history: list[ChatTurn]) -> LLMResult:
        messages = [{"role": t.role, "content": t.content} for t in history]
        try:
            # Xavfsizlik filtri rad etsa, server o'zi mos zaxira modelda qayta urinadi.
            async with self.client.beta.messages.stream(
                model=self.model,
                max_tokens=16000,
                system=system,
                messages=messages,
                thinking={"type": "adaptive"},
                output_config={"effort": self.effort},
                betas=["server-side-fallback-2026-07-01"],
                fallbacks="default",
            ) as stream:
                message = await stream.get_final_message()
        except anthropic.AuthenticationError as e:
            raise ProviderError("Serverda AI kaliti sozlanmagan yoki noto'g'ri.", 503) from e
        except anthropic.PermissionDeniedError as e:
            raise ProviderError("AI kalitining bu modelga ruxsati yo'q.", 503) from e
        except anthropic.RateLimitError as e:
            raise ProviderError("AI xizmati hozir band. Birozdan keyin urinib ko'ring.", 429) from e
        except anthropic.APIStatusError as e:
            raise ProviderError(f"AI xizmati xato qaytardi ({e.status_code}).", 502) from e
        except anthropic.APIConnectionError as e:
            raise ProviderError("Server AI xizmatiga ulana olmadi.", 502) from e

        if message.stop_reason == "refusal":
            return LLMResult(text="Bu so'rovga javob bera olmayman.", model=message.model, refused=True)
        text = "".join(b.text for b in message.content if b.type == "text").strip()
        if message.stop_reason == "max_tokens":
            text += "\n\n(Javob uzunlik chegarasida kesildi.)"
        return LLMResult(text=text or "(bo'sh javob)", model=message.model)


class OllamaProvider:
    """Kompyuterning o'zida ishlaydigan bepul model (https://ollama.com). Internet va kalit talab qilmaydi.

    Videokartasiz kompyuter uchun tezlik sozlamalari: fikrlash rejimi o'chiq, kontekst oynasi
    kichik (prompt tezroq o'qiladi), javob uzunligi cheklangan, model xotirada uzoq turadi.
    """

    def __init__(self, model: str, base_url: str = "http://localhost:11434", transport: httpx.AsyncBaseTransport | None = None,
                 num_ctx: int = 4096, max_tokens: int = 400, keep_alive: str = "4h"):
        self.model = model
        self.base_url = base_url.rstrip("/")
        self.transport = transport
        self.num_ctx = num_ctx
        self.max_tokens = max_tokens
        self.keep_alive = keep_alive

    def _payload(self, system: str, history: list[ChatTurn], stream: bool) -> dict:
        payload = {
            "model": self.model,
            "stream": stream,
            "keep_alive": self.keep_alive,
            "options": {"num_ctx": self.num_ctx, "num_predict": self.max_tokens},
            "messages": [{"role": "system", "content": system}] + [{"role": t.role, "content": t.content} for t in history],
        }
        # Videokartasiz kompyuterda "fikrlash" rejimi javobni bir necha barobar sekinlashtiradi.
        if self.model.startswith(("qwen3", "deepseek-r1")) and "instruct" not in self.model:
            payload["think"] = False
        return payload

    def _client(self) -> httpx.AsyncClient:
        return httpx.AsyncClient(base_url=self.base_url, timeout=httpx.Timeout(600, connect=5), transport=self.transport)

    @staticmethod
    def _check(status: int, model: str) -> None:
        if status == 404:
            raise ProviderError(f"Model topilmadi. Kompyuterda bajaring: ollama pull {model}", 503)
        if status != 200:
            raise ProviderError(f"Ollama xato qaytardi ({status}).", 502)

    @staticmethod
    def _clean(text: str) -> str:
        # Ba'zi modellar fikrlash qismini <think>...</think> ichida qaytaradi: foydalanuvchiga faqat javob.
        if "</think>" in text:
            text = text.split("</think>", 1)[1]
        return text.strip()

    async def warm_up(self) -> None:
        """Modelni oldindan xotiraga yuklaydi, shunda birinchi savol sekin bo'lmaydi."""
        try:
            async with self._client() as client:
                await client.post("/api/generate", json={"model": self.model, "keep_alive": self.keep_alive})
        except httpx.HTTPError:
            pass

    async def complete(self, system: str, history: list[ChatTurn]) -> LLMResult:
        return await self.stream(system, history, lambda _: None)

    async def stream(self, system: str, history: list[ChatTurn], on_delta: Delta) -> LLMResult:
        parts: list[str] = []
        truncated = False
        # "Fikrlaydigan" modellar (masalan, qwen3 thinking-2507) mulohazani ochuvchi <think> tegisiz
        # yozib, oxirida </think> qo'yadi. Shuning uchun boshini ushlab turamiz: </think> chiqsa,
        # undan oldingi hamma narsa tashlanadi; chiqmasa, HOLD belgidan keyin oqim ochiladi.
        hold = 400
        pending = ""
        released = False
        try:
            async with self._client() as client:
                async with client.stream("POST", "/api/chat", json=self._payload(system, history, True)) as r:
                    self._check(r.status_code, self.model)
                    async for line in r.aiter_lines():
                        if not line.strip():
                            continue
                        chunk = json.loads(line)
                        if chunk.get("error"):
                            raise ProviderError(f"Ollama xatosi: {chunk['error']}", 502)
                        piece = (chunk.get("message") or {}).get("content", "")
                        if piece:
                            parts.append(piece)
                            if released:
                                on_delta(piece)
                            else:
                                pending += piece
                                if "</think>" in pending:
                                    pending = pending.split("</think>", 1)[1].lstrip()
                                    released = True
                                    if pending:
                                        on_delta(pending)
                                elif len(pending) > hold and "<think>" not in pending:
                                    released = True
                                    on_delta(pending)
                        if chunk.get("done"):
                            truncated = chunk.get("done_reason") == "length"
            if not released and pending and "<think>" not in pending:
                on_delta(pending)
        except httpx.ConnectError as e:
            raise ProviderError("Ollama ishlamayapti. Kompyuterda Ollama dasturini ishga tushiring.", 503) from e
        except httpx.TimeoutException as e:
            raise ProviderError("Mahalliy model juda uzoq javob berdi. Kichikroq model tanlang.", 504) from e
        text = self._clean("".join(parts))
        if truncated:
            text += " …"
            on_delta(" …")
        return LLMResult(text=text or "(bo'sh javob)", model=f"ollama/{self.model}")


class GeminiProvider:
    """Google Gemini API (bepul tarifi bor, tez). Kalit faqat GEMINI_API_KEY muhit o'zgaruvchisidan.

    Eslatma: bepul tarifda Google so'rovlardan o'z modellarini yaxshilash uchun foydalanishi mumkin.
    """

    BASE = "https://generativelanguage.googleapis.com/v1beta"

    def __init__(self, model: str, api_key: str | None, transport: httpx.AsyncBaseTransport | None = None,
                 max_tokens: int = 1024):
        self.model = model
        self.api_key = api_key
        self.transport = transport
        self.max_tokens = max_tokens

    async def complete(self, system: str, history: list[ChatTurn]) -> LLMResult:
        return await self.stream(system, history, lambda _: None)

    async def stream(self, system: str, history: list[ChatTurn], on_delta: Delta) -> LLMResult:
        if not self.api_key:
            raise ProviderError("Gemini kaliti sozlanmagan (server/.env faylida GEMINI_API_KEY).", 503)
        body = {
            "systemInstruction": {"parts": [{"text": system}]},
            "contents": [{"role": "model" if t.role == "assistant" else "user", "parts": [{"text": t.content}]} for t in history],
            "generationConfig": {"maxOutputTokens": self.max_tokens},
        }
        parts: list[str] = []
        blocked = truncated = False
        try:
            async with httpx.AsyncClient(timeout=httpx.Timeout(120, connect=10), transport=self.transport) as client:
                async with client.stream(
                    "POST", f"{self.BASE}/models/{self.model}:streamGenerateContent", params={"alt": "sse"},
                    headers={"x-goog-api-key": self.api_key}, json=body,
                ) as r:
                    if r.status_code != 200:
                        await r.aread()
                        raise ProviderError(*self._status_error(r.status_code))
                    async for line in r.aiter_lines():
                        if not line.startswith("data:"):
                            continue
                        chunk = json.loads(line[5:])
                        if (chunk.get("promptFeedback") or {}).get("blockReason"):
                            blocked = True
                        for cand in chunk.get("candidates") or []:
                            for part in (cand.get("content") or {}).get("parts") or []:
                                if part.get("text") and not part.get("thought"):
                                    parts.append(part["text"])
                                    on_delta(part["text"])
                            reason = cand.get("finishReason")
                            blocked = blocked or reason in ("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST")
                            truncated = truncated or reason == "MAX_TOKENS"
        except httpx.ConnectError as e:
            raise ProviderError("Server Gemini xizmatiga ulana olmadi (internetni tekshiring).", 502) from e
        except httpx.TimeoutException as e:
            raise ProviderError("Gemini juda uzoq javob berdi.", 504) from e
        if blocked and not parts:
            return LLMResult(text="Bu so'rovga javob bera olmayman.", model=self.model, refused=True)
        text = "".join(parts).strip()
        if truncated:
            text += " …"
        return LLMResult(text=text or "(bo'sh javob)", model=self.model)

    def _status_error(self, code: int) -> tuple[str, int]:
        if code in (401, 403):
            return "Gemini kaliti noto'g'ri yoki bu mamlakatda bepul tarif mavjud emas.", 503
        if code == 404:
            return f"Gemini modeli topilmadi: {self.model}. MIRJALOL_MODEL ni tekshiring.", 503
        if code == 429:
            return "Gemini bepul limiti tugadi. Birozdan keyin urinib ko'ring.", 429
        return f"Gemini xato qaytardi ({code}).", 502


def build_provider(name: str, model: str, effort: str, ollama_url: str = "http://localhost:11434") -> LLMProvider:
    if name == "echo":
        return EchoProvider()
    if name == "ollama":
        return OllamaProvider(model=model, base_url=ollama_url)
    if name == "gemini":
        return GeminiProvider(model=model, api_key=os.getenv("GEMINI_API_KEY"))
    if name == "anthropic":
        return AnthropicProvider(model=model, effort=effort)
    raise ValueError(f"Noma'lum provayder: {name}")
