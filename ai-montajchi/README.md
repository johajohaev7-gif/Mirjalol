# AI-MONTAJCHI: Claude orqali bepul montaj

Xom videoni tashlaysiz, Claude o'zi pauzalarni kesadi, o'zbekcha subtitr yozadi, musiqa va hook qo'shadi.

## 5 qadam

1. **Claude'ni yuklang.** [claude.ai/download](https://claude.ai/download) dan ilovani o'rnating va **Claude Code** bo'limini oching.
2. **Papkani oching.** Shu `ai-montajchi` papkasini kompyuterga ko'chiring (nomini `AI-MONTAJCHI` qilsangiz ham bo'ladi). Ichida 3 ta papka bor: `manbalar`, `namunalar`, `tayyor`. Claude Code'da yangi chat ochib, shu papkani **lokal papka** qilib belgilang.
3. **Asboblar (5 ta, hammasi bepul):** Remotion, HyperFrames, FFmpeg, Whisper, yt-dlp. `ornatish-windows.bat` ni ikki marta bosing (Mac: `ornatish-mac.sh`) yoki Claude'ga "asboblarni o'rnat" deng: o'zi o'rnatadi.
4. **Namunalar.** `namunalar/havolalar.txt` ga sizga yoqqan 3–5 ta video havolasini yozing. Ilhomlaning, lekin ko'chirmang.
5. **Suratga oling.** Videoni `manbalar` papkasiga tashlang va Claude'ga ayting. U pauza, subtitr, musiqa qiladi. "Hukni kattaroq qil" kabi tuzatishlarni oddiy so'z bilan ayting.

Tayyor promptlar: [PROMPTLAR.md](PROMPTLAR.md).

## Qo'lda ishlatish (Claude'siz)

```
python asboblar/montaj.py hammasi manbalar/video.mp4 --musiqa manbalar/musiqa.mp3
```

Natija: `tayyor/video_tayyor.mp4`. Alohida qadamlar: `pauza`, `subtitr`, `musiqa`, `namuna` (`--help` bilan ko'ring).
