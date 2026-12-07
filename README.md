# Mirjalol 2.0

Shaxsiy AI yordamchi: Android, Windows va bitta server. To'liq arxitektura va bosqichli reja alohida hujjatda.

## Holat: 2-bosqich (AI miyasi va matnli muloqot)

- `server/` — FastAPI, Claude orqali AI javoblari, suhbat xotirasi, qurilma tokenlari. Ishga tushirish: [server/README.md](server/README.md).
- Android ilova Sozlamalar ekranida server manzili va token kiritiladi; server bo'lmasa offline buyruqlarga qaytadi.

## 1-bosqich (Android interfeysi)

| Qism | Holat |
| --- | --- |
| `android/core` — domen modeli, modullar reestri, ruxsatlar siyosati, offline buyruqlar, chat mantig'i | Yozilgan, 15 unit test o'tadi |
| `android/app` — Compose UI: bosh ekran, avatar o'rinbosari, chat, modullar, moliya, vazifalar, sozlamalar | Yozilgan, hali kompilyatsiya qilinmagan |
| AI miyasi, ovoz, 3D avatar, kamera, moliya va boshqa modullar | Rejada (ilovada "Tez orada" deb ko'rsatiladi) |

## APK yig'ish

Talablar: JDK 17+, Android SDK (platform 35). Android Studio'da `android/` papkasini oching yoki:

```bash
cd android
./gradlew :core:test            # yadro testlari
./gradlew :app:assembleDebug    # APK: app/build/outputs/apk/debug/app-debug.apk
```

GitHub'ga yuklansa, `.github/workflows/android.yml` har push'da testlarni ishga tushiradi va APK'ni artefakt sifatida beradi.

## Maxfiy kalitlar

Kodda hech qanday API kaliti yo'q. Server manzili va kalitlar 2-bosqichdan boshlab `local.properties` (git'ga kirmaydi) yoki CI maxfiy o'zgaruvchilaridan olinadi.
