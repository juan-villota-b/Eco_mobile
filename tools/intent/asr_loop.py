#!/usr/bin/env python3
"""Generate real Vosk transcripts for Eco's base phrases.

Pipeline: text -> gTTS (Spanish) -> ffmpeg 16 kHz mono -> optional noise ->
Vosk small-es-0.42 -> transcript. The transcripts are saved as training data
so the router learns the ASR's actual mistakes.

Usage:
  python3 tools/intent/asr_loop.py --limit 3
  python3 tools/intent/asr_loop.py --limit 5 --noise
"""
import argparse
import hashlib
import json
import subprocess
import wave
from pathlib import Path

from gtts import gTTS
from vosk import KaldiRecognizer, Model, SetLogLevel

from train_router import BASE

ROOT = Path(__file__).resolve().parent
MODEL_DIR = ROOT / "models" / "vosk-model-small-es-0.42"
CACHE = ROOT / ".asr_cache"
OUT = ROOT / "asr_examples.json"


def synth(text: str, mp3: Path) -> bool:
    try:
        gTTS(text=text, lang="es", tld="com.co").save(str(mp3))
        return mp3.exists() and mp3.stat().st_size > 0
    except Exception as exc:
        print(f"TTS skip: {text!r}: {exc}")
        return False


def to_wav(mp3: Path, wav: Path, noise: bool) -> bool:
    cmd = [
        "ffmpeg", "-y", "-loglevel", "error", "-i", str(mp3),
        "-ar", "16000", "-ac", "1",
    ]
    if noise:
        cmd += [
            "-f", "lavfi", "-i", "anoisesrc=d=60:c=white:a=0.015",
            "-filter_complex", "[0:a][1:a]amix=inputs=2:duration=first:dropout_transition=0",
        ]
    cmd += [str(wav)]
    try:
        subprocess.run(cmd, check=True)
        return wav.exists() and wav.stat().st_size > 0
    except Exception as exc:
        print(f"ffmpeg skip: {wav.name}: {exc}")
        return False


def transcribe(model: Model, wav: Path) -> str:
    with wave.open(str(wav), "rb") as wf:
        rec = KaldiRecognizer(model, wf.getframerate())
        while True:
            data = wf.readframes(4000)
            if not data:
                break
            rec.AcceptWaveform(data)
        result = json.loads(rec.FinalResult())
        return result.get("text", "").strip()


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--limit", type=int, default=3, help="phrases per tool")
    parser.add_argument("--noise", action="store_true", help="mix white noise")
    parser.add_argument("--model", default=str(MODEL_DIR))
    args = parser.parse_args()

    if not Path(args.model).exists():
        raise SystemExit(f"Vosk model not found: {args.model}")
    SetLogLevel(-1)
    model = Model(str(args.model))
    CACHE.mkdir(exist_ok=True)
    examples = []
    if OUT.exists():
        try:
            examples = json.loads(OUT.read_text(encoding="utf-8"))
        except Exception:
            examples = []
    total = 0
    for label, phrases in BASE.items():
        for text in phrases[: args.limit]:
            total += 1
            key = hashlib.sha1((label + "|" + text + ("|noise" if args.noise else "")).encode("utf-8")).hexdigest()[:16]
            mp3 = CACHE / f"{key}.mp3"
            wav = CACHE / f"{key}.wav"
            if not wav.exists():
                if not mp3.exists() and not synth(text, mp3):
                    continue
                if not to_wav(mp3, wav, noise=args.noise):
                    continue
            transcript = transcribe(model, wav)
            if transcript:
                examples.append({
                    "label": label,
                    "text": transcript,
                    "source": "asr",
                    "base": text,
                })
                print(f"OK {label:16s} {text!r} -> {transcript!r}")
    unique = {}
    for item in examples:
        unique[(item.get("label", ""), item.get("text", ""))] = item
    examples = list(unique.values())
    OUT.write_text(json.dumps(examples, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"\nwrote {OUT}: {len(examples)}/{total} transcripts")


if __name__ == "__main__":
    main()
