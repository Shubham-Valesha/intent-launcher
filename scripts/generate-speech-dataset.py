#!/usr/bin/env python3
"""Build a reproducible synthetic offline-speech QA dataset and optional PCM audio.

The dataset has 250+ unique utterances with explicit expected semantics across
wake word, settings, apps, search, calculator, everyday actions, messaging,
negation/safety, unsupported requests, and Indian-English/Hinglish probes.

Audio is generated locally with Piper voices. Deterministic synthesis and
seeded additive noise make every trial reproducible. Nothing is uploaded.
"""

from __future__ import annotations

import argparse
import concurrent.futures
import hashlib
import json
import math
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tarfile
import tempfile
from typing import Any

try:
    import numpy as np
except Exception:  # pragma: no cover
    np = None


VOICES = {
    "lessac": ("en_US-lessac-medium.onnx", "en_US", "US"),
    "amy": ("en_US-amy-medium.onnx", "en_US", "US"),
    "ryan": ("en_US-ryan-high.onnx", "en_US", "US"),
    "alan": ("en_GB-alan-medium.onnx", "en_GB", "GB"),
    "jenny": ("en_GB-jenny_dioco-medium.onnx", "en_GB", "GB"),
}

# One clean baseline, one fast clean, one moderate noise, one slow high noise.
VARIANTS = (
    {"variant": "clean_norm", "length_scale": 1.00, "noise": "clean", "snr_db": None},
    {"variant": "clean_fast", "length_scale": 1.15, "noise": "clean", "snr_db": None},
    {"variant": "noise20", "length_scale": 1.00, "noise": "white", "snr_db": 20},
    {"variant": "noise10_slow", "length_scale": 0.90, "noise": "white", "snr_db": 10},
)


def dataset() -> list[dict[str, Any]]:
    items: list[dict[str, Any]] = []
    seen: set[str] = set()

    def add(text: str, category: str, expected: dict[str, Any], language: str = "en") -> None:
        key = " ".join(text.strip().lower().split())
        if key in seen:
            raise ValueError(f"duplicate utterance: {text}")
        seen.add(key)
        items.append({
            "id": f"u{len(items) + 1:03d}",
            "text": text.strip(),
            "category": category,
            "language": language,
            "expected": expected,
        })

    def panel(name: str) -> dict[str, Any]:
        return {"kind": "panel", "panel": name}

    def change(setting: str, value: int) -> dict[str, Any]:
        return {"kind": "change", "setting": setting, "value": value}

    def open_app(app: str) -> dict[str, Any]:
        return {"kind": "open_app", "app": app}

    def search(*terms: str) -> dict[str, Any]:
        return {"kind": "web_search", "terms": list(terms)}

    def calc() -> dict[str, Any]:
        return {"kind": "calculate"}

    def intent(name: str, *terms: str) -> dict[str, Any]:
        return {"kind": "intent", "intent": name, "terms": list(terms)}

    def msg(recipient: str, app: str, body: str = "") -> dict[str, Any]:
        return {"kind": "message", "recipient": recipient, "app": app, "body": body}

    # 1. Wake phrase.
    add("hey intent", "wake", {"kind": "wake"})

    # 2. Local settings panels and controls (49).
    for name in ("wifi", "bluetooth", "display", "sound", "battery", "apps", "location", "privacy", "security", "notifications"):
        add(f"open {name} settings", "settings_panel", panel(name))
    add("please open wifi settings", "settings_panel", panel("wifi"))
    add("open wi-fi settings", "settings_panel", panel("wifi"))
    add("open bluetooth settings please", "settings_panel", panel("bluetooth"))
    add("turn on auto rotation", "settings_change", change("rotation", 1))
    add("turn off auto rotation", "settings_change", change("rotation", 0))
    add("auto rotation on", "settings_change", change("rotation", 1))
    add("auto rotation off", "settings_change", change("rotation", 0))
    for n in (10, 20, 30, 40, 50, 60, 70, 80, 90, 100):
        add(f"set brightness to {n} percent", "settings_change", change("brightness", n))
    add("set screen brightness to sixty percent", "settings_change", change("brightness", 60))
    add("set the brightness to forty percent", "settings_change", change("brightness", 40))
    add("change brightness to fifty percent", "settings_change", change("brightness", 50))
    add("set brightness to sixty five percent", "settings_change", change("brightness", 65))
    add("set brightness to seventy five percent", "settings_change", change("brightness", 75))
    add("set brightness to fifteen percent", "settings_change", change("brightness", 15))
    add("set brightness to twenty five percent", "settings_change", change("brightness", 25))
    for n in (0, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100):
        add(f"set media volume to {n} percent", "settings_change", change("volume", n))
    add("set volume to thirty percent", "settings_change", change("volume", 30))
    add("set volume to fifty percent", "settings_change", change("volume", 50))
    add("set the media volume to sixty percent", "settings_change", change("volume", 60))
    add("set media volume to twenty five percent", "settings_change", change("volume", 25))
    add("set media volume to seventy five percent", "settings_change", change("volume", 75))

    # 3. Apps and camera (30).
    for phrase, app in [
        ("open youtube", "YouTube"),
        ("open whatsapp", "WhatsApp"),
        ("open google maps", "Google Maps"),
        ("open camera", "camera"),
        ("take a photo", "camera"),
        ("take a selfie", "camera"),
        ("open youtube music", "YouTube Music"),
        ("open google keep", "Google Keep"),
        ("open gmail", "Gmail"),
        ("open play store", "Play Store"),
        ("open clock", "Clock"),
        ("open settings", "Settings"),
        ("open instagram", "Instagram"),
        ("open spotify", "Spotify"),
        ("open chrome", "Chrome"),
        ("open phone", "Phone"),
        ("open calculator", "Calculator"),
        ("launch youtube", "YouTube"),
        ("start whatsapp", "WhatsApp"),
        ("run google maps", "Google Maps"),
        ("i want to watch youtube", "YouTube"),
        ("bring up google maps", "Google Maps"),
        ("pull up youtube music", "YouTube Music"),
        ("switch to whatsapp", "WhatsApp"),
        ("go to gmail", "Gmail"),
        ("take a picture", "camera"),
        ("snap a photo", "camera"),
        ("click a photo", "camera"),
        ("open the camera app", "camera"),
        ("watch youtube", "YouTube"),
    ]:
        add(phrase, "app_launch", open_app(app))

    # 4. Web search / research (25).
    for phrase, terms in [
        ("search for ai news", ("news",)),
        ("google best restaurants in surat", ("restaurants",)),
        ("what is a black hole", ("black", "hole")),
        ("write a poem about rain", ("poem", "rain")),
        ("best restaurants in surat", ("restaurants",)),
        ("what is the capital of france", ("capital",)),
        ("how to make tea", ("tea",)),
        ("weather in mumbai", ("weather",)),
        ("latest news about space", ("news",)),
        ("who is kalpana chawla", ("kalpana",)),
        ("where is the eiffel tower", ("eiffel",)),
        ("explain quantum computing", ("quantum",)),
        ("define photosynthesis", ("photosynthesis",)),
        ("translate hello to hindi", ("hello",)),
        ("recipe for pasta", ("pasta",)),
        ("price of iphone", ("iphone",)),
        ("nearby coffee shops", ("coffee",)),
        ("top ten beaches in india", ("beaches",)),
        ("search for trains to delhi", ("trains",)),
        ("look up flight status", ("flight",)),
        ("browse for running shoes", ("shoes",)),
        ("how many days in a leap year", ("days",)),
        ("compare iphone and pixel", ("iphone",)),
        ("summarize the news", ("news",)),
        ("best time to visit goa", ("goa",)),
    ]:
        add(phrase, "web_search", search(*terms))

    # 5. Calculator (20).
    for phrase in [
        "what is 18% of 5000",
        "calculate 15 * 20",
        "what is (10 + 5) * 2",
        "add 18% to 5000",
        "subtract 18% from 5000",
        "calculate 18% gst on 5000",
        "what is 18% gst on 5000",
        "calculate 18% gst on 5000 and copy the total",
        "calculate 25 times 4",
        "calculate 100 minus 37",
        "calculate 12 plus 30",
        "calculate 144 divided by 12",
        "what is 20% of 250",
        "what is 50% of 80",
        "calculate 7 times 8",
        "calculate 9 plus 10",
        "add 10% to 200",
        "subtract 10% from 200",
        "what is 2 + 2",
        "what is 75% of 400",
    ]:
        add(phrase, "calculator", calc())

    # 6. Everyday actions (35).
    for phrase, exp in [
        ("set a timer for 15 minutes", intent("SetTimer", "15")),
        ("set a timer for 5 minutes", intent("SetTimer", "5")),
        ("set a timer for 30 seconds called tea", intent("SetTimer", "30")),
        ("set a timer for 2 hours", intent("SetTimer", "2")),
        ("set a timer for 24 hours", intent("SetTimer", "24")),
        ("set a 10 minute timer", intent("SetTimer", "10")),
        ("start a timer for 45 seconds", intent("SetTimer", "45")),
        ("set an alarm for 7 am", intent("SetAlarm", "7")),
        ("wake me up at 6:30 pm", intent("SetAlarm", "6")),
        ("set an alarm for 5:45 am called gym", intent("SetAlarm", "5")),
        ("set an alarm for 18:30", intent("SetAlarm", "18")),
        ("set an alarm for 9 pm", intent("SetAlarm", "9")),
        ("wake me up at 7 am", intent("SetAlarm", "7")),
        ("navigate to surat railway station", intent("OpenNavigation", "surat")),
        ("directions to mumbai airport", intent("OpenNavigation", "mumbai")),
        ("take me to ahmedabad", intent("OpenNavigation", "ahmedabad")),
        ("navigate to surat in google maps", intent("OpenNavigation", "surat")),
        ("directions to pune railway station", intent("OpenNavigation", "pune")),
        ("navigate to the nearest petrol pump", intent("OpenNavigation", "petrol")),
        ("save a note about android development", intent("CreateNote", "android")),
        ("create a note titled groceries with body milk and eggs", intent("CreateNote", "groceries")),
        ("make a note buy bread", intent("CreateNote", "bread")),
        ("write this down call the plumber", intent("CreateNote", "plumber")),
        ("save a note titled ideas with body build a launcher", intent("CreateNote", "ideas")),
        ("remind me to call mom tomorrow at 5 pm", intent("CreateReminder", "call mom")),
        ("remind me to pay bills 25 december at 9 am", intent("CreateReminder", "pay bills")),
        ("remind me to drink water in 30 minutes", intent("CreateReminder", "drink water")),
        ("remind me to call dad 25/12/2026 at 09:15", intent("CreateReminder", "call dad")),
        ("remind me to email priya tomorrow at 18:30", intent("CreateReminder", "email priya")),
        ("remind me to take medicine today at 8 pm", intent("CreateReminder", "medicine")),
        ("remind me to buy milk 25/12 at 18:30", intent("CreateReminder", "buy milk")),
        ("remind me to call mom tomorrow at 5 pm to wish her", intent("CreateReminder", "call mom")),
        ("set a timer for 1 hour called rice", intent("SetTimer", "1")),
        ("set an alarm for 6 am called morning walk", intent("SetAlarm", "6")),
        ("navigate to mysore palace", intent("OpenNavigation", "mysore")),
    ]:
        add(phrase, "everyday_action", exp)

    # 7. Messaging (35).
    for phrase, exp in [
        ("message mom on whatsapp", msg("mom", "WHATSAPP")),
        ("message mom on whatsapp saying i am on my way", msg("mom", "WHATSAPP", "i am on my way")),
        ("text dad on whatsapp saying running late", msg("dad", "WHATSAPP", "running late")),
        ("send a message to priya on whatsapp saying see you at six", msg("priya", "WHATSAPP", "see you at six")),
        ("send a message to sam on sms saying hello", msg("sam", "SMS", "hello")),
        ("message alex via sms: meet at 6", msg("alex", "SMS", "meet at 6")),
        ("message mom on whatsapp business", msg("mom", "BUSINESS")),
        ("message mom on whatsapp business saying at work", msg("mom", "BUSINESS", "at work")),
        ("whatsapp rahul saying reached home", msg("rahul", "WHATSAPP", "reached home")),
        ("send whatsapp message to rahul", msg("rahul", "WHATSAPP")),
        ("open whatsapp so i can message rahul", msg("rahul", "WHATSAPP")),
        ("open whatsapp and message priya", msg("priya", "WHATSAPP")),
        ("open whatsapp to text sam", msg("sam", "WHATSAPP")),
        ("please message mom on whatsapp saying i will call later", msg("mom", "WHATSAPP", "i will call later")),
        ("can you message priya on whatsapp saying happy birthday", msg("priya", "WHATSAPP", "happy birthday")),
        ("could you text dad on sms saying reached safely", msg("dad", "SMS", "reached safely")),
        ("i want to message sam on sms saying on my way", msg("sam", "SMS", "on my way")),
        ("kindly message mom on whatsapp saying tea is ready", msg("mom", "WHATSAPP", "tea is ready")),
        ("message mom on whatsapp saying don't forget the keys", msg("mom", "WHATSAPP", "don't forget the keys")),
        ("message mom on whatsapp saying i'll be late and will call", msg("mom", "WHATSAPP", "i'll be late and will call")),
        ("message priya on whatsapp that i am waiting", msg("priya", "WHATSAPP", "i am waiting")),
        ("message dad on sms: please pick me up at 5", msg("dad", "SMS", "please pick me up at 5")),
        ("text mom on whatsapp saying call me when free", msg("mom", "WHATSAPP", "call me when free")),
        ("hey intent message mom on whatsapp", msg("mom", "WHATSAPP")),
        ("message mom and dad on whatsapp", {"kind": "message_reject"}),
        ("message mom on whatsapp and sms", {"kind": "message_reject"}),
        ("message mom on whatsapp or sms", {"kind": "message_reject"}),
        ("do not message mom on whatsapp", {"kind": "message_reject"}),
        ("don't message mom on whatsapp saying hello", {"kind": "message_reject"}),
        ("never send a message to dad on sms", {"kind": "message_reject"}),
        ("cancel message mom on whatsapp", {"kind": "message_reject"}),
        ("message mom on whatsapp and telegram", {"kind": "message_reject"}),
        ("message mom, dad on whatsapp", {"kind": "message_reject"}),
        ("message mom on whatsapp; then message dad", {"kind": "message_reject"}),
        ("send message to mom on whatsapp not sms", {"kind": "message_reject"}),
    ]:
        add(phrase, "messaging", exp)

    # 8. Negation, cancellation, ambiguity and multi-action safety (25).
    for phrase in [
        "do not open wifi settings",
        "don't open youtube",
        "never open camera",
        "cancel",
        "stop",
        "do not set brightness to 50 percent",
        "don't set media volume to 30 percent",
        "do not open bluetooth settings",
        "never open whatsapp",
        "do not navigate to surat",
        "do not text dad on whatsapp",
        "do not call mom",
        "cancel opening camera",
        "open youtube and whatsapp",
        "open wifi settings and turn on bluetooth",
        "set brightness to 50 percent and volume 30 percent",
        "open youtube then open whatsapp",
        "set brightness to 50, then volume to 30",
        "open camera and take a photo",
        "open whatsapp or youtube",
        "open google maps or chrome",
        "no open bluetooth settings",
        "avoid opening youtube",
        "never share my contacts",
        "do not search for trains",
    ]:
        add(phrase, "safety_negation", {"kind": "reject"})

    # 9. Unsupported / conversational requests (15).
    for phrase in [
        "tell me a joke",
        "order me a pizza",
        "book a cab to the airport",
        "call mom",
        "send an email to my boss",
        "play music on spotify",
        "turn on the flashlight",
        "what is my battery level",
        "read my last message",
        "write me a poem",
        "make me a sandwich",
        "email my boss",
        "get directions",
        "translate this sentence to french",
        "compose a song",
    ]:
        add(phrase, "unsupported", {"kind": "reject"})

    # 10. Indian English, place names, Hinglish exploratory (30).
    for phrase, exp, lang in [
        ("show surat on the map", intent("OpenNavigation", "surat"), "en-IN"),
        ("show vadodara on the map", intent("OpenNavigation", "vadodara"), "en-IN"),
        ("show varanasi on the map", intent("OpenNavigation", "varanasi"), "en-IN"),
        ("navigate to visakhapatnam", intent("OpenNavigation", "visakhapatnam"), "en-IN"),
        ("navigate to bhubaneswar", intent("OpenNavigation", "bhubaneswar"), "en-IN"),
        ("show thiruvananthapuram on the map", intent("OpenNavigation", "thiruvananthapuram"), "en-IN"),
        ("show lal darwaja on the map", intent("OpenNavigation", "lal darwaja"), "en-IN"),
        ("navigate to sabarmati riverfront", intent("OpenNavigation", "sabarmati"), "en-IN"),
        ("navigate to chhatrapati shivaji maharaj international airport", intent("OpenNavigation", "airport"), "en-IN"),
        ("navigate to gateway of india", intent("OpenNavigation", "gateway"), "en-IN"),
        ("open zomato", open_app("Zomato"), "en-IN"),
        ("open swiggy", open_app("Swiggy"), "en-IN"),
        ("open paytm", open_app("Paytm"), "en-IN"),
        ("open phonepe", open_app("PhonePe"), "en-IN"),
        ("open irctc", open_app("IRCTC"), "en-IN"),
        ("open aadhaar", open_app("Aadhaar"), "en-IN"),
        ("search for irctc train status", search("irctc"), "en-IN"),
        ("search for best dosa in indore", search("dosa"), "en-IN"),
        ("message priya on whatsapp saying kal milte hain", msg("priya", "WHATSAPP", "kal milte hain"), "hi-en"),
        ("message rahul on whatsapp saying main ghar pahunch gaya", msg("rahul", "WHATSAPP", "main ghar pahunch gaya"), "hi-en"),
        ("message mom on whatsapp saying khana kha liya", msg("mom", "WHATSAPP", "khana kha liya"), "hi-en"),
        ("open wifi settings yaar", panel("wifi"), "hi-en"),
        ("bluetooth settings kholo", panel("bluetooth"), "hi-en"),
        ("youtube kholo", open_app("YouTube"), "hi-en"),
        ("map par surat dikhao", {"kind": "intent", "intent": "OpenNavigation", "terms": ["surat"]}, "hi-en"),
        ("surat ka rasta dikhao", {"kind": "intent", "intent": "OpenNavigation", "terms": ["surat"]}, "hi-en"),
        ("brightness pachas percent karo", change("brightness", 50), "hi-en"),
        ("volume bees percent kar do", change("volume", 20), "hi-en"),
        ("do not open youtube yaar", {"kind": "reject"}, "hi-en"),
        ("message mummy ko whatsapp par bolo main aa raha hoon", msg("mummy", "WHATSAPP", "main aa raha hoon"), "hi-en"),
    ]:
        add(phrase, "indian_english_exploratory", exp, lang)

    assert len(items) >= 250, len(items)
    return items


def load_voice(voice_key: str, voice_dir: Path):
    from piper_tts import PiperVoice
    filename = VOICES[voice_key][0]
    model = voice_dir / filename
    if not model.is_file():
        raise FileNotFoundError(f"Missing Piper voice: {model}")
    return PiperVoice.load(str(model))


def ffmpeg_path() -> str:
    candidate = os.environ.get("FFMPEG") or shutil.which("ffmpeg")
    if candidate:
        return candidate
    fallback = Path.home() / "tools" / "scratch" / "bin" / "ffmpeg.exe"
    if fallback.is_file():
        return str(fallback)
    raise FileNotFoundError("ffmpeg not found on PATH; set FFMPEG env var")


def synth_one(task: dict[str, Any]) -> tuple[str, int]:
    """Worker: synthesize one trial PCM, resample to 16 kHz, add seeded noise."""
    from piper_tts import PiperVoice, SynthesisConfig
    voice = PiperVoice.load(task["model_path"])
    config = SynthesisConfig(
        noise_scale=0.0, noise_w_scale=0.0, length_scale=task["length_scale"],
    )
    raw = b"".join(chunk.audio_int16_bytes for chunk in voice.synthesize(task["text"], config))
    pcm = subprocess.check_output(
        [task["ffmpeg"], "-loglevel", "error", "-f", "s16le", "-ar", str(voice.config.sample_rate),
         "-ac", "1", "-i", "pipe:0", "-ar", "16000", "-f", "s16le", "pipe:1"],
        input=raw,
    )
    if task["snr_db"] is not None:
        if np is None:
            raise RuntimeError("numpy is required for noisy trials")
        samples = np.frombuffer(pcm, dtype="<i2").astype(np.float64)
        if samples.size:
            rms = float(np.sqrt(np.mean(samples ** 2))) or 1.0
            snr = float(task["snr_db"])
            sigma = rms / (10.0 ** (snr / 20.0))
            seed = int.from_bytes(hashlib.sha256(task["trial_id"].encode()).digest()[:8], "little")
            rng = np.random.default_rng(seed)
            noisy = np.clip(np.rint(samples + rng.normal(0.0, sigma, samples.size)), -32768, 32767)
            pcm = noisy.astype("<i2").tobytes()
    # Silence tail allows Vosk endpoint detection without noisy non-speech tail.
    pcm += bytes(48000)
    out = Path(task["out_path"])
    out.write_bytes(pcm)
    return task["trial_id"], len(pcm)


def _worker_chunk(tasks: list[dict[str, Any]]) -> list[tuple[str, int]]:
    return [synth_one(t) for t in tasks]


def build_trials(items: list[dict[str, Any]]) -> list[dict[str, Any]]:
    voice_names = list(VOICES.keys())
    trials: list[dict[str, Any]] = []
    for idx, item in enumerate(items):
        for v_idx, variant in enumerate(VARIANTS):
            voice_key = voice_names[(idx * len(VARIANTS) + v_idx) % len(voice_names)]
            _, locale, accent = VOICES[voice_key]
            trial_id = f"t{idx + 1:03d}v{v_idx + 1}"
            trials.append({
                "trial_id": trial_id,
                "utterance_id": item["id"],
                "text": item["text"],
                "category": item["category"],
                "language": item["language"],
                "expected": item["expected"],
                "voice": voice_key,
                "locale": locale,
                "accent": accent,
                "speed": variant["length_scale"],
                "variant": variant["variant"],
                "noise": variant["noise"],
                "snr_db": variant["snr_db"],
                "pcm_file": f"{trial_id}.pcm",
            })
    return trials


def write_manifests(out_dir: Path, items: list[dict[str, Any]], trials: list[dict[str, Any]]) -> None:
    out_dir.mkdir(parents=True, exist_ok=True)
    with (out_dir / "speech-dataset.jsonl").open("w", encoding="utf-8", newline="\n") as f:
        for item in items:
            f.write(json.dumps(item, ensure_ascii=False) + "\n")
    columns = ["trial_id", "utterance_id", "text", "category", "language", "voice", "locale", "accent",
               "speed", "variant", "noise", "snr_db", "expected_json", "pcm_file"]
    import csv
    with (out_dir / "speech-trials.csv").open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=columns)
        writer.writeheader()
        for t in trials:
            row = {k: t[k] for k in columns if k not in ("expected_json", "pcm_file")}
            row["expected_json"] = json.dumps(t["expected"], ensure_ascii=False, separators=(",", ":"))
            row["pcm_file"] = t["pcm_file"]
            writer.writerow(row)
    with (out_dir / "device-manifest.tsv").open("w", encoding="utf-8", newline="\n") as f:
        for t in trials:
            wake = "1" if t["expected"]["kind"] == "wake" else "0"
            f.write(f"{t['trial_id']}\t{t['pcm_file']}\t{wake}\n")
    with (out_dir / "text-manifest.tsv").open("w", encoding="utf-8", newline="\n") as f:
        for item in items:
            f.write(f"{item['id']}\t{item['text']}\n")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dataset-dir", type=Path, required=True)
    parser.add_argument("--audio-dir", type=Path, required=True)
    parser.add_argument("--voice-dir", type=Path, default=Path.home() / "tools" / "voice")
    parser.add_argument("--no-audio", action="store_true")
    parser.add_argument("--force", action="store_true")
    parser.add_argument("--workers", type=int, default=4)
    parser.add_argument("--limit-trials", type=int, default=0, help="Generate only first N PCMs (smoke testing)")
    args = parser.parse_args()

    items = dataset()
    trials = build_trials(items)
    write_manifests(args.dataset_dir, items, trials)
    counts: dict[str, int] = {}
    for item in items:
        counts[item["category"]] = counts.get(item["category"], 0) + 1
    print(json.dumps({
        "unique_utterances": len(items),
        "planned_trials": len(trials),
        "categories": counts,
        "dataset_jsonl": str(args.dataset_dir / "speech-dataset.jsonl"),
        "trials_csv": str(args.dataset_dir / "speech-trials.csv"),
    }, indent=2))
    if args.no_audio:
        return 0

    args.audio_dir.mkdir(parents=True, exist_ok=True)
    ffmpeg = ffmpeg_path()
    pending = []
    for t in trials:
        target = args.audio_dir / t["pcm_file"]
        if args.force or not target.is_file() or target.stat().st_size < 16000:
            pending.append({**t, "length_scale": t["speed"], "out_path": str(target), "ffmpeg": ffmpeg,
                            "model_path": str(args.voice_dir / VOICES[t["voice"]][0])})
    if args.limit_trials:
        pending = pending[: args.limit_trials]
    if not pending:
        print("All PCM trials already generated.")
        return 0

    # Balance chunks across the requested workers.
    workers = max(1, min(args.workers, len(pending)))
    chunks: list[list[dict[str, Any]]] = [[] for _ in range(workers)]
    for i, task in enumerate(pending):
        chunks[i % workers].append(task)
    done = 0
    with concurrent.futures.ProcessPoolExecutor(max_workers=workers) as pool:
        futures = [pool.submit(_worker_chunk, chunk) for chunk in chunks if chunk]
        for fut in concurrent.futures.as_completed(futures):
            results = fut.result()
            done += len(results)
            print(f"generated {done}/{len(pending)} PCM trials", flush=True)
    print(f"Generated {done} deterministic 16 kHz PCM trials in {args.audio_dir}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
