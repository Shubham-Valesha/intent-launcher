#!/usr/bin/env python3
"""Generate synthetic test phrases with Piper and replay them on a debug device."""

import argparse
from pathlib import Path
import subprocess
import tempfile

from piper_tts import PiperVoice

PHRASES = (
    "hey intent",
    "open wifi settings",
    "set brightness to sixty percent",
    "open bluetooth settings",
    "open youtube",
    "set media volume to thirty percent",
    "show surat on the map",
    "open whatsapp",
    "do not open wifi settings",
    "tell me a joke",
    "message mom on whatsapp",
    "message mom on whatsapp saying I am on my way",
)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    parser.add_argument("voice", type=Path, help="English Piper .onnx with adjacent .onnx.json")
    parser.add_argument("--full", action="store_true", help="Run the whole instrumentation suite")
    args = parser.parse_args()
    adb = ["adb", "-s", args.serial]
    app = "com.intentlauncher.app"
    private = adb + ["shell", "-T", "run-as", app]
    voice = PiperVoice.load(str(args.voice))
    with tempfile.TemporaryDirectory() as directory:
        root = Path(directory) / "speech-replay"
        root.mkdir()
        for i, phrase in enumerate(PHRASES):
            raw = b"".join(chunk.audio_int16_bytes for chunk in voice.synthesize(phrase))
            pcm = subprocess.check_output(
                ["ffmpeg", "-loglevel", "error", "-f", "s16le", "-ar", str(voice.config.sample_rate),
                 "-ac", "1", "-i", "pipe:0", "-ar", "16000", "-f", "s16le", "pipe:1"],
                input=raw,
            )
            # Trailing silence lets Vosk detect the end of the command.
            (root / f"sample{i}.pcm").write_bytes(pcm + bytes(48000))
        archive = subprocess.check_output(["tar", "-C", directory, "-cf", "-", root.name])
        subprocess.run(private + ["tar", "-C", "cache", "-xf", "-"], input=archive, check=True)
    try:
        options = [] if args.full else ["-e", "class", app + ".voice.SpeechReplayTest"]
        result = subprocess.check_output(
            adb + ["shell", "am", "instrument", "-w", "-e", "replaySpeech", "true"]
            + options + [app + ".test/androidx.test.runner.AndroidJUnitRunner"], text=True,
        )
        print(result)
        log = subprocess.check_output(adb + ["shell", "logcat", "-d", "-s", "IntentSpeechTest:I"], text=True)
        print("\n".join(log.splitlines()[-len(PHRASES):]))
        if "OK (" not in result:
            raise SystemExit(1)
    finally:
        subprocess.run(private + ["rm", "-f"] + [
            f"cache/speech-replay/sample{i}.pcm" for i in range(len(PHRASES))
        ], check=True)


if __name__ == "__main__":
    main()
