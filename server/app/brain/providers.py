"""LLM provayderlari. AI miyasi faqat LLMProvider interfeysini biladi, shuning uchun
provayderni almashtirish (yoki mahalliy model qo'shish) qolgan kodga tegmaydi."""
from dataclasses import dataclass
from typing import Protocol

import anthropic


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


def build_provider(name: str, model: str, effort: str) -> LLMProvider:
    if name == "echo":
        return EchoProvider()
    if name == "anthropic":
        return AnthropicProvider(model=model, effort=effort)
    raise ValueError(f"Noma'lum provayder: {name}")
