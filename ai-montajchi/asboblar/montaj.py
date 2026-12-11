#!/usr/bin/env python3
"""AI-montajchi: xom videoni tayyor qisqa videoga aylantiradi.

Buyruqlar:
  python asboblar/montaj.py namuna                      # namunalar/havolalar.txt dagi videolarni yuklaydi (yt-dlp)
  python asboblar/montaj.py pauza   KIRISH CHIQISH      # jim joylarni kesadi (FFmpeg)
  python asboblar/montaj.py subtitr KIRISH CHIQISH      # so'zma-so'z subtitr yozadi va videoga yopishtiradi (Whisper)
  python asboblar/montaj.py musiqa  KIRISH MUSIQA CHIQISH  # orqa fon musiqasi, gapirganda pasayadi
  python asboblar/montaj.py hammasi KIRISH [--musiqa FAYL] # hammasi ketma-ket, natija tayyor/ papkasida

Faqat bepul asboblar: FFmpeg, yt-dlp, faster-whisper (yoki openai-whisper).
"""
from __future__ import annotations

import argparse
import json
import re
import shutil
import subprocess
import sys
from pathlib import Path

ILDIZ = Path(__file__).resolve().parent.parent
MANBALAR = ILDIZ / "manbalar"
NAMUNALAR = ILDIZ / "namunalar"
TAYYOR = ILDIZ / "tayyor"


def ishga(cmd: list[str], *, ushla: bool = False) -> subprocess.CompletedProcess:
    print("›", " ".join(str(c) for c in cmd), flush=True)
    return subprocess.run(cmd, check=True, text=True, capture_output=ushla)


def ffmpeg_bormi() -> None:
    if not shutil.which("ffmpeg") or not shutil.which("ffprobe"):
        sys.exit("FFmpeg topilmadi. Avval o'rnatish skriptini ishga tushiring.")


def davomiylik(fayl: Path) -> float:
    r = ishga(["ffprobe", "-v", "error", "-show_entries", "format=duration",
               "-of", "json", str(fayl)], ushla=True)
    return float(json.loads(r.stdout)["format"]["duration"])


# ---------- 1. Namunalar ----------

def namuna(_: argparse.Namespace) -> None:
    havolalar = [q.strip() for q in (NAMUNALAR / "havolalar.txt").read_text(encoding="utf-8").splitlines()
                 if q.strip() and not q.lstrip().startswith("#")]
    if not havolalar:
        sys.exit("namunalar/havolalar.txt bo'sh: 3–5 ta yoqqan video havolasini yozing.")
    ytdlp = shutil.which("yt-dlp")
    cmd = [ytdlp] if ytdlp else [sys.executable, "-m", "yt_dlp"]
    ishga(cmd + ["-f", "mp4/bestvideo*+bestaudio/best", "--merge-output-format", "mp4",
                 "-o", str(NAMUNALAR / "%(title).60s.%(ext)s"), *havolalar])
    print(f"Tayyor: {NAMUNALAR}")


# ---------- 2. Pauzalarni kesish ----------

def jim_joylar(kirish: Path, chegara_db: float, min_jim: float) -> list[tuple[float, float]]:
    r = subprocess.run(["ffmpeg", "-hide_banner", "-nostats", "-i", str(kirish), "-af",
                        f"silencedetect=noise={chegara_db}dB:d={min_jim}", "-f", "null", "-"],
                       text=True, capture_output=True)
    boshlar = [float(x) for x in re.findall(r"silence_start: ([\d.]+)", r.stderr)]
    oxirlar = [float(x) for x in re.findall(r"silence_end: ([\d.]+)", r.stderr)]
    if len(oxirlar) < len(boshlar):
        oxirlar.append(davomiylik(kirish))
    return list(zip(boshlar, oxirlar))


def saqlanadigan_qismlar(jim: list[tuple[float, float]], jami: float, zaxira: float) -> list[tuple[float, float]]:
    """Jim joylar orasidagi gapli qismlar; har ikki chetida `zaxira` soniya nafas qoldiriladi."""
    qismlar, joriy = [], 0.0
    for b, o in jim:
        oxiri = min(b + zaxira, jami)
        if oxiri - joriy > 0.05:
            qismlar.append((joriy, oxiri))
        joriy = max(o - zaxira, 0.0)
    if jami - joriy > 0.05:
        qismlar.append((joriy, jami))
    # bir-biriga tegib turganlarini birlashtiramiz
    birlashgan: list[tuple[float, float]] = []
    for b, o in qismlar:
        if birlashgan and b <= birlashgan[-1][1]:
            birlashgan[-1] = (birlashgan[-1][0], max(o, birlashgan[-1][1]))
        else:
            birlashgan.append((b, o))
    return birlashgan


def pauza_kes(kirish: Path, chiqish: Path, chegara_db: float = -35, min_jim: float = 0.45,
              zaxira: float = 0.12) -> Path:
    ffmpeg_bormi()
    jami = davomiylik(kirish)
    qismlar = saqlanadigan_qismlar(jim_joylar(kirish, chegara_db, min_jim), jami, zaxira)
    if not qismlar:
        sys.exit("Butun video jim chiqdi: --chegara qiymatini pasaytiring (masalan -45).")
    ifoda = "+".join(f"between(t,{b:.3f},{o:.3f})" for b, o in qismlar)
    filtr = (f"[0:v]select='{ifoda}',setpts=N/FRAME_RATE/TB[v];"
             f"[0:a]aselect='{ifoda}',asetpts=N/SR/TB[a]")
    skript = chiqish.with_suffix(".filtr.txt")
    skript.write_text(filtr, encoding="utf-8")
    try:
        ishga(["ffmpeg", "-y", "-hide_banner", "-loglevel", "error", "-i", str(kirish),
               "-filter_complex_script", str(skript), "-map", "[v]", "-map", "[a]",
               "-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-c:a", "aac", "-b:a", "192k",
               "-movflags", "+faststart", str(chiqish)])
    finally:
        skript.unlink(missing_ok=True)
    yangi = davomiylik(chiqish)
    print(f"Pauzalar kesildi: {jami:.1f}s → {yangi:.1f}s ({len(qismlar)} bo'lak)")
    return chiqish


def pauza(a: argparse.Namespace) -> None:
    pauza_kes(Path(a.kirish), Path(a.chiqish), a.chegara, a.min_jim, a.zaxira)


# ---------- 3. Subtitr ----------

def sozlarni_tani(kirish: Path, til: str | None, model: str) -> list[dict]:
    """[{'soz': str, 'b': float, 'o': float}] qaytaradi."""
    try:
        from faster_whisper import WhisperModel  # type: ignore
        import numpy as np
        m = WhisperModel(model, device="auto", compute_type="int8")
        # audioni FFmpeg o'qiydi: PyAV versiyalari bilan muammo bo'lmaydi
        xom = subprocess.run(["ffmpeg", "-v", "error", "-i", str(kirish), "-f", "f32le", "-ac", "1",
                              "-ar", "16000", "-"], capture_output=True, check=True).stdout
        # VAD o'chiq: musiqa ostidagi nutqni kesib yubormasin
        segmentlar, _ = m.transcribe(np.frombuffer(xom, np.float32), language=til, word_timestamps=True,
                                     vad_filter=False, condition_on_previous_text=False, beam_size=5)
        return [{"soz": w.word.strip(), "b": w.start, "o": w.end}
                for s in segmentlar for w in (s.words or []) if w.word.strip()]
    except ImportError:
        pass
    try:
        import whisper  # type: ignore
    except ImportError:
        sys.exit("Whisper topilmadi: pip install faster-whisper")
    natija = whisper.load_model(model).transcribe(str(kirish), language=til, word_timestamps=True)
    return [{"soz": w["word"].strip(), "b": w["start"], "o": w["end"]}
            for s in natija["segments"] for w in s.get("words", []) if w["word"].strip()]


def vaqt_ass(t: float) -> str:
    cs = int(round(t * 100))
    return f"{cs // 360000}:{cs // 6000 % 60:02d}:{cs // 100 % 60:02d}.{cs % 100:02d}"


def ass_yoz(sozlar: list[dict], fayl: Path, kenglik: int, balandlik: int, bolak: int = 3) -> None:
    """Qisqa videolar uslubi: 1–3 so'zli katta yozuv, aytilayotgan so'z sariq."""
    shrift = max(26, balandlik // 24)
    sarlavha = f"""[Script Info]
ScriptType: v4.00+
PlayResX: {kenglik}
PlayResY: {balandlik}
WrapStyle: 2

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Asosiy,Montserrat Black,{shrift},&H00FFFFFF,&H0000D7FF,&H00000000,&H64000000,-1,0,0,0,100,100,0,0,1,{max(3, shrift // 12)},2,2,60,60,{balandlik // 4},1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
"""
    qatorlar = []
    for i in range(0, len(sozlar), bolak):
        guruh = sozlar[i:i + bolak]
        keyingi = sozlar[i + bolak]["b"] if i + bolak < len(sozlar) else guruh[-1]["o"] + 0.3
        for j, w in enumerate(guruh):
            b = w["b"]
            o = guruh[j + 1]["b"] if j + 1 < len(guruh) else min(keyingi, w["o"] + 0.6)
            matn = " ".join(("{\\c&H00D7FF&}" + x["soz"].upper() + "{\\c&HFFFFFF&}") if k == j
                            else x["soz"].upper() for k, x in enumerate(guruh))
            matn = "{\\fad(40,0)}" + matn if j == 0 else matn
            qatorlar.append(f"Dialogue: 0,{vaqt_ass(b)},{vaqt_ass(max(o, b + 0.05))},Asosiy,,0,0,0,,{matn}")
    fayl.write_text(sarlavha + "\n".join(qatorlar) + "\n", encoding="utf-8")


def olcham(kirish: Path) -> tuple[int, int]:
    r = ishga(["ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries",
               "stream=width,height", "-of", "json", str(kirish)], ushla=True)
    s = json.loads(r.stdout)["streams"][0]
    return int(s["width"]), int(s["height"])


def subtitr_yopishtir(kirish: Path, chiqish: Path, til: str | None = "uz", model: str = "small",
                      sozlar: list[dict] | None = None) -> Path:
    ffmpeg_bormi()
    if sozlar is None:
        sozlar = sozlarni_tani(kirish, til, model)
    k, b = olcham(kirish)
    ass = chiqish.with_suffix(".ass")
    ass_yoz(sozlar, ass, k, b)
    srt = chiqish.with_suffix(".srt")  # tahrirlash uchun oddiy matn ham
    srt.write_text("".join(
        f"{n}\n{vaqt_ass(w['b']).replace('.', ',')}0 --> {vaqt_ass(w['o']).replace('.', ',')}0\n{w['soz']}\n\n"
        for n, w in enumerate(sozlar, 1)), encoding="utf-8")
    # ass filtri yo'lni ':' va '\' siz yaxshi o'qiydi, shuning uchun papkaga kirib ishlatamiz
    subprocess.run(["ffmpeg", "-y", "-hide_banner", "-loglevel", "error", "-i", str(kirish.resolve()),
                    "-vf", f"ass={ass.name}", "-c:v", "libx264", "-preset", "veryfast", "-crf", "20",
                    "-c:a", "copy", "-movflags", "+faststart", str(chiqish.resolve())],
                   check=True, cwd=ass.parent)
    print(f"Subtitr: {len(sozlar)} so'z → {chiqish} (tahrir uchun: {srt.name})")
    return chiqish


def subtitr(a: argparse.Namespace) -> None:
    subtitr_yopishtir(Path(a.kirish), Path(a.chiqish), a.til or None, a.model)


# ---------- 4. Musiqa ----------

def musiqa_qosh(kirish: Path, musiqa_fayl: Path, chiqish: Path, ovoz: float = 0.25) -> Path:
    """Musiqa video oxirigacha aylanadi, gapirganda avtomatik pasayadi (sidechain), oxirida so'nadi."""
    ffmpeg_bormi()
    jami = davomiylik(kirish)
    filtr = (f"[1:a]volume={ovoz},afade=t=out:st={max(jami - 1.5, 0):.2f}:d=1.5[m];"
             "[0:a]asplit=2[gap][yon];"
             "[m][yon]sidechaincompress=threshold=0.03:ratio=8:attack=20:release=400[past];"
             "[gap][past]amix=inputs=2:duration=first:normalize=0[a]")
    ishga(["ffmpeg", "-y", "-hide_banner", "-loglevel", "error", "-i", str(kirish),
           "-stream_loop", "-1", "-i", str(musiqa_fayl), "-filter_complex", filtr,
           "-map", "0:v", "-map", "[a]", "-c:v", "copy", "-c:a", "aac", "-b:a", "192k",
           "-t", f"{jami:.3f}", "-movflags", "+faststart", str(chiqish)])
    print(f"Musiqa qo'shildi → {chiqish}")
    return chiqish


def musiqa(a: argparse.Namespace) -> None:
    musiqa_qosh(Path(a.kirish), Path(a.musiqa), Path(a.chiqish), a.ovoz)


# ---------- 5. Hammasi ----------

def hammasi(a: argparse.Namespace) -> None:
    kirish = Path(a.kirish)
    if not kirish.exists() and (MANBALAR / kirish).exists():
        kirish = MANBALAR / kirish
    TAYYOR.mkdir(exist_ok=True)
    nom = kirish.stem
    ish = TAYYOR / f".{nom}"
    ish.mkdir(exist_ok=True)
    v = pauza_kes(kirish, ish / "1_pauzasiz.mp4", a.chegara, a.min_jim, a.zaxira)
    if not a.subtitrsiz:
        v = subtitr_yopishtir(v, ish / "2_subtitr.mp4", a.til or None, a.model)
    if a.musiqa:
        v = musiqa_qosh(v, Path(a.musiqa), ish / "3_musiqa.mp4", a.ovoz)
    natija = TAYYOR / f"{nom}_tayyor.mp4"
    shutil.copyfile(v, natija)
    print(f"\n✅ Tayyor video: {natija}\n   Oraliq fayllar: {ish}")


def main() -> None:
    p = argparse.ArgumentParser(description="AI-montajchi: bepul asboblar bilan avtomatik montaj")
    s = p.add_subparsers(dest="buyruq", required=True)

    def pauza_sozlamalari(x: argparse.ArgumentParser) -> None:
        x.add_argument("--chegara", type=float, default=-35, help="jimlik chegarasi, dB (shovqinli xonada -30)")
        x.add_argument("--min-jim", type=float, default=0.45, help="shundan uzun jimlik kesiladi, soniya")
        x.add_argument("--zaxira", type=float, default=0.12, help="gap chetida qoldiriladigan nafas, soniya")

    def subtitr_sozlamalari(x: argparse.ArgumentParser) -> None:
        x.add_argument("--til", default="uz", help="uz, ru, en... bo'sh qoldirsangiz o'zi aniqlaydi")
        x.add_argument("--model", default="turbo", help="turbo (tavsiya), medium, large-v3...")

    s.add_parser("namuna").set_defaults(f=namuna)
    x = s.add_parser("pauza"); x.add_argument("kirish"); x.add_argument("chiqish"); pauza_sozlamalari(x); x.set_defaults(f=pauza)
    x = s.add_parser("subtitr"); x.add_argument("kirish"); x.add_argument("chiqish"); subtitr_sozlamalari(x); x.set_defaults(f=subtitr)
    x = s.add_parser("musiqa"); x.add_argument("kirish"); x.add_argument("musiqa"); x.add_argument("chiqish")
    x.add_argument("--ovoz", type=float, default=0.25); x.set_defaults(f=musiqa)
    x = s.add_parser("hammasi"); x.add_argument("kirish"); x.add_argument("--musiqa"); x.add_argument("--ovoz", type=float, default=0.25)
    x.add_argument("--subtitrsiz", action="store_true"); pauza_sozlamalari(x); subtitr_sozlamalari(x); x.set_defaults(f=hammasi)

    a = p.parse_args()
    a.f(a)


if __name__ == "__main__":
    main()
