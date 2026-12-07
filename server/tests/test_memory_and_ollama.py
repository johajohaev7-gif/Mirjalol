import asyncio
import json

import httpx

from app.brain.providers import ChatTurn, OllamaProvider, ProviderError
from tests.test_api import RecordingProvider, auth, make


def test_remember_list_forget_and_prompt_injection():
    p = RecordingProvider()
    client, token, _ = make(p)
    r = client.post("/v1/chat", json={"message": "Eslab qol: qahvani shakarsiz ichaman"}, headers=auth(token)).json()
    assert r["reply"] == "Eslab qoldim: qahvani shakarsiz ichaman" and r["model"] == "memory"
    assert p.calls == []  # buyruq AI'ga yuborilmaydi

    client.post("/v1/chat", json={"message": "Menga ichimlik tavsiya qil"}, headers=auth(token))
    assert "qahvani shakarsiz ichaman" in p.calls[0][0]  # fakt tizim promptida

    listed = client.post("/v1/chat", json={"message": "Nimalarni bilasan?"}, headers=auth(token)).json()["reply"]
    assert "1. qahvani shakarsiz ichaman" in listed
    assert client.get("/v1/memory", headers=auth(token)).json()[0]["text"] == "qahvani shakarsiz ichaman"

    forgot = client.post("/v1/chat", json={"message": "unut: qahva"}, headers=auth(token)).json()["reply"]
    assert forgot.startswith("Unutdim")
    assert client.get("/v1/memory", headers=auth(token)).json() == []


def test_memory_is_per_device():
    from tests.test_api import create_device
    client, token, sessions = make(RecordingProvider())
    client.post("/v1/chat", json={"message": "Eslab qol: maxfiy"}, headers=auth(token))
    with sessions() as db:
        other = create_device(db, "boshqa")
    assert client.get("/v1/memory", headers=auth(other)).json() == []


def test_normal_sentence_with_word_esla_inside_is_not_command():
    p = RecordingProvider()
    client, token, _ = make(p)
    client.post("/v1/chat", json={"message": "Bugun nimani eslashim kerak?"}, headers=auth(token))
    assert len(p.calls) == 1


def _ollama(handler):
    return OllamaProvider("qwen3:8b", transport=httpx.MockTransport(handler))


def test_ollama_request_and_think_stripping():
    seen = {}

    def handler(req: httpx.Request):
        seen.update(json.loads(req.content))
        return httpx.Response(200, json={"message": {"role": "assistant", "content": "<think>hmm</think>\nSalom!"}})

    r = asyncio.run(_ollama(handler).complete("sys", [ChatTurn("user", "salom")]))
    assert r.text == "Salom!" and r.model == "ollama/qwen3:8b"
    assert seen["stream"] is False
    assert seen["think"] is False
    assert seen["messages"][0] == {"role": "system", "content": "sys"}


def test_ollama_missing_model_message():
    r = _ollama(lambda req: httpx.Response(404, json={"error": "not found"}))
    try:
        asyncio.run(r.complete("s", [ChatTurn("user", "x")]))
        raise AssertionError("xato kutilgan edi")
    except ProviderError as e:
        assert "ollama pull qwen3:8b" in str(e)


def test_ollama_not_running():
    def handler(req):
        raise httpx.ConnectError("refused")
    try:
        asyncio.run(_ollama(handler).complete("s", [ChatTurn("user", "x")]))
        raise AssertionError("xato kutilgan edi")
    except ProviderError as e:
        assert e.status_code == 503 and "Ollama" in str(e)
