from datetime import timedelta

from app.db import PairingCode
from app.security import PAIRING_MAX_ATTEMPTS, create_pairing_code
from tests.test_api import RecordingProvider, make


def test_pair_with_code_gives_working_token():
    client, _, sessions = make(RecordingProvider())
    with sessions() as db:
        code = create_pairing_code(db)
    r = client.post("/v1/pair", json={"code": code, "device_name": "Joha telefoni"})
    assert r.status_code == 200
    token = r.json()["token"]
    me = client.get("/v1/me", headers={"Authorization": f"Bearer {token}"})
    assert me.json() == {"device": "Joha telefoni"}
    # kod bir martalik
    assert client.post("/v1/pair", json={"code": code}).status_code == 403


def test_wrong_code_attempts_burn_the_code():
    client, _, sessions = make(RecordingProvider())
    with sessions() as db:
        code = create_pairing_code(db)
    wrong = f"{(int(code) + 1) % 1_000_000:06d}"
    for _ in range(PAIRING_MAX_ATTEMPTS):
        assert client.post("/v1/pair", json={"code": wrong}).status_code == 403
    assert client.post("/v1/pair", json={"code": code}).status_code == 403


def test_expired_and_replaced_codes_fail():
    client, _, sessions = make(RecordingProvider())
    with sessions() as db:
        first = create_pairing_code(db)
        second = create_pairing_code(db)
    if first != second:
        assert client.post("/v1/pair", json={"code": first}).status_code == 403
    with sessions() as db:
        pc = db.query(PairingCode).filter_by(used=False).one()
        pc.expires_at = pc.expires_at - timedelta(minutes=11)
        db.commit()
    assert client.post("/v1/pair", json={"code": second}).status_code == 403


def test_pair_rejects_non_digit_code():
    client, _, _ = make(RecordingProvider())
    assert client.post("/v1/pair", json={"code": "abc"}).status_code == 422
