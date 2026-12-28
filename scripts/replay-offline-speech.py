#!/usr/bin/env python3
"""Generate synthetic test phrases with Piper and replay them on a debug device."""

import argparse
from pathlib import Path
import subprocess
import tempfile

from piper_tts import PiperVoice, SynthesisConfig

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
    # Piper samples pitch/duration noise on every call, so the default gives
    # different audio for the same phrase each run. Zero noise keeps isolated
    # and --full replays on identical PCM. A slightly slower pace keeps short
    # leading verbs such as "set" from being clipped by the small Vosk model.
    stable = SynthesisConfig(noise_scale=0.0, noise_w_scale=0.0, length_scale=1.1)
    with tempfile.TemporaryDirectory() as directory:
        root = Path(directory) / "speech-replay"
        root.mkdir()
        for i, phrase in enumerate(PHRASES):
            raw = b"".join(chunk.audio_int16_bytes for chunk in voice.synthesize(phrase, stable))
            pcm = subprocess.check_output(
                ["ffmpeg", "-loglevel", "error", "-f", "s16le", "-ar", str(voice.config.sample_rate),
                 "-ac", "1", "-i", "pipe:0", "-ar", "16000", "-f", "s16le", "pipe:1"],
                input=raw,
            )
            # Trailing silence lets Vosk detect the end of the command.
            (root / f"sample{i}.pcm").write_bytes(pcm + bytes(48000))
        archive = subprocess.check_output(["tar", "-C", directory, "-cf", "-", root.name])
        archive_file = Path(directory) / "speech-replay.tar"
        archive_file.write_bytes(archive)
        # Toybox tar cannot seek on a piped archive, so push the file to a
        # world-readable temporary path and extract it as the app user.
        remote_archive = "/data/local/tmp/intent-speech-replay.tar"
        subprocess.run(adb + ["push", str(archive_file), remote_archive], check=True, stdout=subprocess.DEVNULL)
        subprocess.run(private + ["tar", "-C", "cache", "-xf", remote_archive], check=True)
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
        subprocess.run(adb + ["shell", "rm", "-f", remote_archive], check=True)
        subprocess.run(private + ["rm", "-f"] + [
            f"cache/speech-replay/sample{i}.pcm" for i in range(len(PHRASES))
        ], check=True)


if __name__ == "__main__":
    main()
