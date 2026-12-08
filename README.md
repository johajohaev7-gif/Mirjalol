# Mirjalol 2.0

Shaxsiy AI yordamchi: Android ilova + kompyuteringizda ishlaydigan server. AI miyasi kompyuterda bepul ishlaydi (Ollama), to'lov va API kaliti kerak emas.

## Tez boshlash

1. **Telefon:** [APK'ni yuklab oling](https://github.com/johajohaev7-gif/Mirjalol/releases/download/latest/app-debug.apk) va o'rnating.
2. **Kompyuter (Windows):** [Python](https://www.python.org/downloads/) va [Ollama](https://ollama.com/download) o'rnating. Shu sahifada yashil **Code → Download ZIP** tugmasini bosing, ZIP'ni oching va `server\start-windows.bat` faylini ikki marta bosing.
3. Skript chiqargan `http://IP:8000` manzilini va 6 xonali **ulanish kodini** telefonda **Sozlamalar → AI server** bo'limiga kiriting va **Ulash**ni bosing. Kod 10 daqiqa amal qiladi; yangi kod uchun skriptni qayta ishga tushiring.

Batafsil: [server/README.md](server/README.md).

## Holat

| Bosqich | Nima ishlaydi | Sinov |
| --- | --- | --- |
| 1. Android interfeysi | Bosh ekran, animatsiyali avatar o'rinbosari, chat, modullar, sozlamalar | CI'da yig'iladi |
| 2. AI miyasi | Kompyuterdagi bepul model (qwen3 4B instruct), suhbat xotirasi, "Eslab qol" o'rganish, qurilma tokenlari; server bo'lmasa offline buyruqlar | 19 server + 20 core testi |
| 3–11 | Ovoz, 3D avatar, kamera, moliya, trading va boshqalar | Rejada (ilovada "Tez orada") |

Telefon va haqiqiy kompyuterda hali sinalmagan: chiqqan xatolarni yozing.

## Dasturchilar uchun

```bash
cd android && ./gradlew :core:test :app:assembleDebug   # JDK 17+, Android SDK 35
cd server && pip install -r requirements-dev.txt && pytest
```

Har `main` push'ida GitHub Actions testlarni ishga tushiradi va APK'ni `latest` relizga joylaydi. Kodda hech qanday maxfiy kalit yo'q.
