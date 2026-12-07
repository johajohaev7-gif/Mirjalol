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


def load_settings() -> Settings:
    return Settings(
        llm_provider=os.getenv("MIRJALOL_LLM_PROVIDER", "anthropic"),
        model=os.getenv("MIRJALOL_MODEL", "claude-opus-5-5"),
        effort=os.getenv("MIRJALOL_EFFORT", "medium"),
        database_url=os.getenv("MIRJALOL_DATABASE_URL", "sqlite:///./mirjalol.db"),
        history_limit=int(os.getenv("MIRJALOL_HISTORY_LIMIT", "40")),
    )
