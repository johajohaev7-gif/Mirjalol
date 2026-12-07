import asyncio

from app.brain import uzbek
from app.brain.orchestrator import Brain
from app.brain.providers import LLMResult
from tests.test_api import make


def test_pack_loads_rules_examples_and_corrections():
    pack = uzbek.load()
    assert "O'ZBEK TILI" in pack.rules
    assert pack.examples[0].role == "user" and pack.examples[1].role == "assistant"
    assert len(pack.examples) % 2 == 0
    assert pack.fix("Salom! Qanday yordam bermoqda?") == "Salom! Qanday yordam bera olaman?"
    assert pack.fix("Men Sen Mirjalol 2.0") == "Men Mirjalolman 2.0"


def test_brain_injects_rules_and_examples_and_fixes_reply():
    class Spy:
        async def complete(self, system, history):
            self.system, self.history = system, history
            return LLMResult(text="Qanday yordam bermoqda?", model="m")

    spy = Spy()
    client, token, sessions = make(spy)
    client.app.state.brain = Brain(spy, 12, uzbek.load())
    r = client.post("/v1/chat", json={"message": "salom"}, headers={"Authorization": f"Bearer {token}"})
    assert r.json()["reply"] == "Qanday yordam bera olaman?"
    assert "O'ZBEK TILI" in spy.system
    assert spy.history[0].content == "Salom" and spy.history[-1].content == "salom"
