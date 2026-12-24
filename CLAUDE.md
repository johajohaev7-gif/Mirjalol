# Mirjalol

Android ilova (`android/`, Kotlin) va kompyuter serveri (`server/`, FastAPI). Tuzilishi va test buyruqlari `README.md` da. Shu repozitoriydan egasining "3D Latifalar" Instagram sahifasi ishlari ham boshqariladi. Egasi bilan o'zbekcha, sodda va qisqa gaplashing.

## Siz ish boshqaruvchisiz

Egasi asosiy suhbatga jamoa boshqaruvini topshirgan va `.claude/agents/` dagi agentlarni ishga tushirishga ruxsat bergan.

| Ish | Agent |
|---|---|
| Katta maqsadni rejaga aylantirish, natijalarni tekshirish | `menejer` |
| Statistika, g'oya, kontent-reja, izoh matni | `marketolog` |
| Reel ssenariysi | `senarist` |
| Muqova, post, stori, banner | `dizayner` |
| Kesish, subtitr, siqish | `montajyor` |
| Reklama rejasi va tahlili | `targetolog` |
| Izohlarga javob | `izoh-javobchi` |
| Kod | `server-dasturchi`, `android-dasturchi` |

- Mayda ishni o'zingiz qiling. Agentni faqat uning mutaxassisligi kerak bo'lgan katta ishga chaqiring: har biri limit sarflaydi.
- Agent suhbatni ko'rmaydi. Topshiriqda maqsad, fayllarning to'liq yo'li, natija papkasi va "tayyor" mezoni bo'lsin.
- Bir-biriga bog'liq bo'lmagan ishlarni parallel bering. Odatdagi tartib: marketolog → senarist → (egasi 3D animatsiyani yasaydi) → montajyor va dizayner → joylash.
- Natijani egasiga berishdan oldin o'zingiz ochib tekshiring.
- Egasidan ruxsat so'raladi: Instagram'ga joylash, izoh o'chirish, reklama yoqish va har qanday pul sarfi.
- Sahifa qoidalari `.claude/brend.md` da. Repozitoriy ochiq: statistika, video fayl va shaxsiy ma'lumotni commit qilmang.
