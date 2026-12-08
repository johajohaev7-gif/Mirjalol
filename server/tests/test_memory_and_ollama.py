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
        lines = [
            {"message": {"role": "assistant", "content": "<think>hmm</think>"}, "done": False},
            {"message": {"role": "assistant", "content": "\nSalom"}, "done": False},
            {"message": {"role": "assistant", "content": "!"}, "done": True, "done_reason": "stop"},
        ]
        return httpx.Response(200, content="\n".join(json.dumps(x) for x in lines).encode())

    deltas = []
    r = asyncio.run(_ollama(handler).stream("sys", [ChatTurn("user", "salom")], deltas.append))
    assert r.text == "Salom!" and r.model == "ollama/qwen3:8b"
    assert "".join(deltas).strip() == "Salom!"
    assert seen["stream"] is True
    assert seen["think"] is False
    assert seen["options"]["num_ctx"] == 4096 and seen["options"]["num_predict"] == 400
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


def test_ollama_length_cut_is_marked():
    def handler(req):
        return httpx.Response(200, content=json.dumps(
            {"message": {"content": "uzun"}, "done": True, "done_reason": "length"}).encode())
    r = asyncio.run(_ollama(handler).complete("s", [ChatTurn("user", "x")]))
    assert r.text.endswith("…")


def _gemini(handler, key="k"):
    from app.brain.providers import GeminiProvider
    return GeminiProvider("gemini-test", key, transport=httpx.MockTransport(handler))


def test_gemini_streams_and_maps_roles():
    seen = {}

    def handler(req):
        seen["url"] = str(req.url)
        seen["key"] = req.headers.get("x-goog-api-key")
        seen["body"] = json.loads(req.content)
        sse = "".join(
            "data: " + json.dumps({"candidates": [{"content": {"parts": [{"text": t}]}}]}) + "\n\n" for t in ["Sa", "lom"]
        )
        return httpx.Response(200, content=sse.encode())

    deltas = []
    r = asyncio.run(_gemini(handler).stream("sys", [ChatTurn("user", "a"), ChatTurn("assistant", "b"), ChatTurn("user", "c")], deltas.append))
    assert r.text == "Salom" and deltas == ["Sa", "lom"]
    assert ":streamGenerateContent" in seen["url"] and "alt=sse" in seen["url"] and seen["key"] == "k"
    assert [c["role"] for c in seen["body"]["contents"]] == ["user", "model", "user"]
    assert seen["body"]["systemInstruction"]["parts"][0]["text"] == "sys"


def test_gemini_errors_are_friendly():
    try:
        asyncio.run(_gemini(lambda req: httpx.Response(429)).complete("s", [ChatTurn("user", "x")]))
        assert False
    except ProviderError as e:
        assert e.status_code == 429 and "limit" in str(e)
    try:
        asyncio.run(_gemini(lambda req: httpx.Response(200), key=None).complete("s", [ChatTurn("user", "x")]))
        assert False
    except ProviderError as e:
        assert "GEMINI_API_KEY" in str(e)


def test_thinking_without_open_tag_is_not_streamed():
    def handler(req):
        lines = [{"message": {"content": "Okay, the user asked. Let me think."}, "done": False},
                 {"message": {"content": "</think>\n\nSalom!"}, "done": False},
                 {"message": {"content": " Qalaysiz?"}, "done": True, "done_reason": "stop"}]
        return httpx.Response(200, content="\n".join(json.dumps(x) for x in lines).encode())
    deltas = []
    r = asyncio.run(_ollama(handler).stream("s", [ChatTurn("user", "x")], deltas.append))
    assert r.text == "Salom! Qalaysiz?"
    assert "Okay" not in "".join(deltas) and "".join(deltas) == "Salom! Qalaysiz?"


def test_instruct_model_gets_no_think_flag():
    seen = {}
    def handler(req):
        seen.update(json.loads(req.content))
        return httpx.Response(200, content=json.dumps({"message": {"content": "ok"}, "done": True}).encode())
    asyncio.run(OllamaProvider("qwen3:4b-instruct-2507-q4_K_M", transport=httpx.MockTransport(handler)).complete("s", [ChatTurn("user", "x")]))
    assert "think" not in seen
