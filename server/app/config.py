"""Sozlamalar faqat muhit o'zgaruvchilaridan o'qiladi. Kodda hech qanday kalit yo'q."""
import os
from dataclasses import dataclass


@dataclass(frozen=True)
class Settings:
    llm_provider: str
    model: str
    effort: str
    database_url: str
    history_limit: int
    ollama_url: str = "http://localhost:11434"


def load_settings() -> Settings:
    return Settings(
        # Standart: kompyuterdagi bepul mahalliy model (Ollama). Pullik bulut AI faqat ixtiyoriy.
        llm_provider=os.getenv("MIRJALOL_LLM_PROVIDER", "ollama"),
        model=os.getenv("MIRJALOL_MODEL", "qwen3:4b-instruct-2507-q4_K_M"),
        effort=os.getenv("MIRJALOL_EFFORT", "medium"),
        database_url=os.getenv("MIRJALOL_DATABASE_URL", "sqlite:///./mirjalol.db"),
        history_limit=int(os.getenv("MIRJALOL_HISTORY_LIMIT", "12")),
        ollama_url=os.getenv("MIRJALOL_OLLAMA_URL", "http://localhost:11434"),
    )
