import asyncio

import pytest
from fastapi.testclient import TestClient
from sqlalchemy.pool import StaticPool
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker

from app.brain.providers import ChatTurn, EchoProvider, LLMResult, ProviderError
from app.config import Settings
from app.db import Base, Message
from app.main import create_app
from app.security import create_device, hash_token  # noqa: F401


class RecordingProvider:
    def __init__(self):
        self.calls: list[tuple[str, list[ChatTurn]]] = []

    async def complete(self, system, history):
        self.calls.append((system, list(history)))
        return LLMResult(text=f"javob {len(self.calls)}", model="test-model")


class FailingProvider:
    async def complete(self, system, history):
        raise ProviderError("Serverda AI kaliti sozlanmagan yoki noto'g'ri.", 503)


def make(provider, history_limit=40):
    engine = create_engine("sqlite://", connect_args={"check_same_thread": False}, poolclass=StaticPool)
    Base.metadata.create_all(engine)
    sessions = sessionmaker(engine, expire_on_commit=False)
    settings = Settings("echo", "m", "low", "sqlite://", history_limit)
    app = create_app(settings, provider=provider, session_factory=sessions)
    with sessions() as db:
        token = create_device(db, "test-telefon")
    return TestClient(app), token, sessions


def auth(t):
    return {"Authorization": f"Bearer {t}"}


def test_health_needs_no_token():
    client, _, _ = make(RecordingProvider())
    r = client.get("/health")
    assert r.status_code == 200 and r.json()["status"] == "ok"


def test_chat_requires_token():
    client, _, _ = make(RecordingProvider())
    assert client.post("/v1/chat", json={"message": "salom"}).status_code == 401
    assert client.post("/v1/chat", json={"message": "salom"}, headers=auth("mj_wrong")).status_code == 401


def test_chat_keeps_conversation_history():
    p = RecordingProvider()
    client, token, _ = make(p)
    r1 = client.post("/v1/chat", json={"message": "Ismim Joha"}, headers=auth(token)).json()
    r2 = client.post("/v1/chat", json={"message": "Ismim nima?", "conversation_id": r1["conversation_id"]}, headers=auth(token)).json()
    assert r1["conversation_id"] == r2["conversation_id"]
    assert r2["reply"] == "javob 2"
    history = p.calls[1][1]
    assert [t.role for t in history] == ["user", "assistant", "user"]
    assert history[0].content == "Ismim Joha"
    assert "Mirjalol" in p.calls[0][0]


def test_other_device_cannot_read_conversation():
    p = RecordingProvider()
    client, token, sessions = make(p)
    conv = client.post("/v1/chat", json={"message": "maxfiy"}, headers=auth(token)).json()["conversation_id"]
    with sessions() as db:
        other = create_device(db, "begona")
    r = client.post("/v1/chat", json={"message": "nima dedim?", "conversation_id": conv}, headers=auth(other)).json()
    assert r["conversation_id"] != conv
    assert len(p.calls[1][1]) == 1  # begona qurilma tarixni ko'rmaydi


def test_history_limit_starts_with_user():
    p = RecordingProvider()
    client, token, _ = make(p, history_limit=3)
    cid = None
    for i in range(3):
        cid = client.post("/v1/chat", json={"message": f"x{i}", "conversation_id": cid}, headers=auth(token)).json()["conversation_id"]
    history = p.calls[-1][1]
    assert history[0].role == "user"
    assert history[-1].content == "x2"


def test_provider_error_is_reported_and_nothing_saved():
    client, token, sessions = make(FailingProvider())
    r = client.post("/v1/chat", json={"message": "salom"}, headers=auth(token))
    assert r.status_code == 503
    assert "kalit" in r.json()["detail"]
    with sessions() as db:
        assert db.query(Message).count() == 0


def test_empty_message_rejected():
    client, token, _ = make(RecordingProvider())
    assert client.post("/v1/chat", json={"message": ""}, headers=auth(token)).status_code == 422


def test_token_stored_only_as_hash():
    client, token, sessions = make(RecordingProvider())
    from app.db import Device
    with sessions() as db:
        d = db.query(Device).one()
        assert d.token_hash == hash_token(token)
        assert token not in d.token_hash


def test_echo_provider_says_it_is_not_ai():
    r = asyncio.run(EchoProvider().complete("s", [ChatTurn("user", "salom")]))
    assert "AI ulanmagan" in r.text


def test_no_secrets_in_source():
    import pathlib, re
    root = pathlib.Path(__file__).resolve().parents[1] / "app"
    for f in root.rglob("*.py"):
        assert not re.search(r"sk-ant-[A-Za-z0-9]", f.read_text()), f


def test_me_checks_token():
    client, token, _ = make(RecordingProvider())
    assert client.get("/v1/me", headers=auth(token)).json() == {"device": "test-telefon"}
    assert client.get("/v1/me", headers=auth("mj_x")).status_code == 401


class StreamingProvider:
    async def complete(self, system, history):
        raise AssertionError("stream ishlatilishi kerak")

    async def stream(self, system, history, on_delta):
        for p in ["Sa", "lom", "!"]:
            on_delta(p)
        return LLMResult(text="Salom!", model="stream-model")


def _ndjson(resp):
    import json as _json
    return [_json.loads(x) for x in resp.text.splitlines() if x.strip()]


def test_chat_stream_sends_deltas_then_done_and_saves():
    client, token, sessions = make(StreamingProvider())
    r = client.post("/v1/chat/stream", json={"message": "salom"}, headers={"Authorization": f"Bearer {token}"})
    assert r.status_code == 200
    items = _ndjson(r)
    assert [i["delta"] for i in items if "delta" in i] == ["Sa", "lom", "!"]
    assert items[-1]["done"] is True and items[-1]["reply"] == "Salom!"
    with sessions() as db:
        assert [m.content for m in db.query(Message).order_by(Message.id)] == ["salom", "Salom!"]


def test_chat_stream_fallback_and_error():
    client, token, _ = make(RecordingProvider())
    items = _ndjson(client.post("/v1/chat/stream", json={"message": "x"}, headers={"Authorization": f"Bearer {token}"}))
    assert items[0] == {"delta": "javob 1"} and items[-1]["done"]
    client, token, _ = make(FailingProvider())
    items = _ndjson(client.post("/v1/chat/stream", json={"message": "x"}, headers={"Authorization": f"Bearer {token}"}))
    assert items[-1]["status"] == 503 and "kalit" in items[-1]["error"]


def test_chat_stream_requires_token():
    client, _, _ = make(RecordingProvider())
    assert client.post("/v1/chat/stream", json={"message": "x"}).status_code == 401
