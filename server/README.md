# Mirjalol 2.0 server (2-bosqich)

FastAPI server: qurilma tokeni bilan kirish, AI miyasi (Claude), suhbat xotirasi, audit jurnali.

## Kompyuterda ishga tushirish (Windows)

```powershell
cd server
py -3.12 -m venv .venv
.venv\Scripts\activate
pip install -r requirements.txt

# AI kaliti: brauzer orqali kirish (tavsiya) yoki API kaliti
ant auth login                       # yoki: $env:ANTHROPIC_API_KEY = "..."  (kodga yozilmaydi)

python -m app.cli create-device "Telefonim"   # chiqqan mj_... tokenni ilovaga kiriting
uvicorn app.main:create_app --factory --host 0.0.0.0 --port 8000
```

Linux/macOS'da `source .venv/bin/activate` va `export ANTHROPIC_API_KEY=...`.

Telefonda: Sozlamalar → AI server → manzil `http://<kompyuter IP>:8000`, token → Saqlash → Tekshirish.
Kompyuter IP'sini `ipconfig` bilan bilib olasiz; telefon va kompyuter bitta Wi-Fi'da bo'lishi kerak,
Windows Firewall 8000-portga ruxsat so'rasa, "Private network" uchun ruxsat bering.

Kalitsiz sinash: `MIRJALOL_LLM_PROVIDER=echo` (javob AI emas, faqat ulanishni tekshiradi).

## API

| Endpoint | Token | Vazifasi |
| --- | --- | --- |
| `GET /health` | yo'q | Server holati |
| `GET /v1/me` | ha | Token tekshiruvi |
| `POST /v1/chat` `{message, conversation_id?}` | ha | AI javobi, suhbat tarixi serverda saqlanadi |

## Testlar

```bash
pip install -r requirements-dev.txt
pytest
```

Testlar haqiqiy AI'ga so'rov yubormaydi (soxta provayder bilan ishlaydi).
