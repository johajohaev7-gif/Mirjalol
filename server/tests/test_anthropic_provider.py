"""AnthropicProvider'ni tarmoqsiz tekshirish: so'rov parametrlari va javobni o'qish."""
import asyncio
from types import SimpleNamespace

from app.brain.providers import AnthropicProvider, ChatTurn


class FakeStream:
    def __init__(self, message, captured, kwargs):
        self.message, self.captured, self.kwargs = message, captured, kwargs

    async def __aenter__(self):
        self.captured.update(self.kwargs)
        return self

    async def __aexit__(self, *a):
        return False

    async def get_final_message(self):
        return self.message


def fake_client(message, captured):
    stream = lambda **kw: FakeStream(message, captured, kw)  # noqa: E731
    return SimpleNamespace(beta=SimpleNamespace(messages=SimpleNamespace(stream=stream)))


def msg(stop_reason="end_turn", text="Salom!"):
    return SimpleNamespace(
        stop_reason=stop_reason, model="claude-opus-5-5",
        content=[SimpleNamespace(type="thinking", thinking=""), SimpleNamespace(type="text", text=text)],
    )


def test_request_shape_and_text():
    captured = {}
    p = AnthropicProvider("claude-opus-5-5", "medium", client=fake_client(msg(), captured))
    r = asyncio.run(p.complete("sys", [ChatTurn("user", "salom")]))
    assert r.text == "Salom!" and not r.refused
    assert captured["model"] == "claude-opus-5-5"
    assert captured["thinking"] == {"type": "adaptive"}
    assert captured["output_config"] == {"effort": "medium"}
    assert captured["fallbacks"] == "default"
    assert captured["messages"] == [{"role": "user", "content": "salom"}]


def test_refusal_is_flagged():
    p = AnthropicProvider("m", "low", client=fake_client(msg("refusal", ""), {}))
    r = asyncio.run(p.complete("s", [ChatTurn("user", "x")]))
    assert r.refused
