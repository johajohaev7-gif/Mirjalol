# Mirjalol 2.0 server (2-bosqich)

FastAPI server: qurilma tokeni bilan kirish, AI miyasi (Claude), suhbat xotirasi, audit jurnali.

## Kompyuterda ishga tushirish (Windows, bepul)

AI miyasi kompyuterning o'zida ishlaydi: [Ollama](https://ollama.com/download) + ochiq model. Pul, API kaliti va internet kerak emas (faqat modelni bir marta yuklab olishda).

1. [Python 3.12+](https://www.python.org/downloads/) va [Ollama](https://ollama.com/download) o'rnating.
2. `server` papkasidagi `start-windows.bat` faylini ikki marta bosing. U:
   - kutubxonalarni o'rnatadi, modelni yuklab oladi (`qwen3:4b-instruct-2507-q4_K_M`, ~2.5 GB);
   - har safar 6 xonali telefonni ulash kodini chiqaradi (10 daqiqa, 5 ta xato urinishdan keyin yonadi);
   - kompyuteringiz IP manzilini ko'rsatadi va serverni ishga tushiradi.
3. Telefonda: Sozlamalar → AI server → manzil `http://<IP>:8000`, ulanish kodi → Ulash. (Qo'lda: `python -m app.cli create-device "Nom"` tokenini ham kiritish mumkin.)
   Telefon va kompyuter bitta Wi-Fi'da bo'lishi kerak. Windows Firewall so'rasa, "Private network"ga ruxsat bering.

Model tanlash (kompyuter quvvatiga qarab, `set MIRJALOL_MODEL=...`):

| Kompyuter | Tavsiya | Izoh |
| --- | --- | --- |
| 8–16 GB RAM, videokartasiz | `qwen3:4b-instruct-2507-q4_K_M` (standart, "fikrlamaydi") | Protsessorda ham bir necha soniyada javob beradi |
| 16 GB RAM, videokartasiz, sabr bilan | `qwen3:8b` | Aqlliroq, lekin ~2 marta sekinroq |
| 32 GB+ yoki 12 GB+ GPU | `qwen3:14b` | Eng aqllisi, kuchli kompyuter kerak |

Mahalliy modellar o'zbek tilida bulutdagi katta modellardan zaifroq. Ixtiyoriy pullik variant:
`MIRJALOL_LLM_PROVIDER=anthropic`, `MIRJALOL_MODEL=claude-opus-5-5` va `ANTHROPIC_API_KEY` (har so'rov uchun to'lov).

## O'rganish (xotira)

Chatda yozing: `Eslab qol: qahvani shakarsiz ichaman`. Mirjalol buni saqlaydi va keyingi barcha javoblarda hisobga oladi.
`Nimalarni bilasan?` saqlanganlarni ko'rsatadi, `Unut: qahva` o'chiradi. Har qurilmaning xotirasi alohida.

## API

| Endpoint | Token | Vazifasi |
| --- | --- | --- |
| `GET /health` | yo'q | Server holati |
| `POST /v1/pair` | yo'q | 6 xonali kod evaziga qurilma tokeni |
| `GET /v1/me` | ha | Token tekshiruvi |
| `POST /v1/chat` `{message, conversation_id?}` | ha | AI javobi, suhbat tarixi serverda saqlanadi |
| `GET /v1/memory` | ha | O'rgatilgan faktlar |

## Testlar

```bash
pip install -r requirements-dev.txt
pytest
```

Testlar haqiqiy AI'ga so'rov yubormaydi (soxta provayder bilan ishlaydi).

## Tezlik (videokartasiz kompyuter)

- Javob telefonga so'zma-so'z keladi (`POST /v1/chat/stream`), to'liq javobni kutish shart emas.
- Ollama sozlamalari: fikrlash rejimi o'chiq, kontekst 2048 token, javob 400 token bilan cheklangan,
  model 4 soat xotirada turadi va server ishga tushganda oldindan yuklanadi. Suhbat tarixidan oxirgi 12 xabar yuboriladi.
- **Tezroq lokal model:** `start-fast.bat` (qwen3:1.7b, taxminan 2 barobar tez, sifati pastroq).
- **Bulut tez rejimi (Gemini, bepul tarif):** `server\.env` fayliga yozing:
  ```
  MIRJALOL_LLM_PROVIDER=gemini
  MIRJALOL_MODEL=gemini-3.8-flash
  GEMINI_API_KEY=<aistudio.google.com/apikey dan olingan kalit>
  ```
  So'ng `start-windows.bat`. Bepul tarifda Google so'rovlardan foydalanishi mumkin; maxfiy narsalarni yozmang.
