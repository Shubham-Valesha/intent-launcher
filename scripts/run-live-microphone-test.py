#!/usr/bin/env python3
"""Level B physical microphone/speaker harness for offline wake + one command.

Requires an unlocked phone and microphone permission. The foreground test
activity calls production wake and command capture without changing preferences,
running commands or retaining audio. The caller manages runtime permission.
"""

from __future__ import annotations

import argparse
import json
import platform
import secrets
import re
import subprocess
import sys
import tempfile
import time
from datetime import datetime, timezone
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import qa_common as qc  # noqa: E402

APP = "com.intentlauncher.app"
RUNNER = APP + ".test/androidx.test.runner.AndroidJUnitRunner"
WAKE_TEXT = "hey intent"
COMMAND_TEXT = "open bluetooth settings"



def synthesize_wav(text: str, voice: Path, out_wav: Path, ffmpeg: str) -> None:
    from piper_tts import PiperVoice, SynthesisConfig
    voice_model = PiperVoice.load(str(voice))
    raw = b"".join(chunk.audio_int16_bytes for chunk in voice_model.synthesize(
        text, SynthesisConfig(noise_scale=0.0, noise_w_scale=0.0, length_scale=1.1)))
    tmp_raw = out_wav.with_suffix(".raw")
    tmp_raw.write_bytes(raw)
    try:
        subprocess.run(
            [ffmpeg, "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(voice_model.config.sample_rate),
             "-ac", "1", "-i", str(tmp_raw), "-ar", "16000", "-ac", "1", str(out_wav)],
            check=True,
        )
    finally:
        tmp_raw.unlink(missing_ok=True)


def play_wav(path: Path) -> None:
    # Keep the speaker level unchanged. Normalize the test fixture and allow the audio route to settle.
    prepared = path.with_name("level-" + path.name)
    subprocess.run([qc.find_ffmpeg(), "-loglevel", "error", "-y", "-i", str(path),
                    "-af", "adelay=450:all=1,loudnorm=I=-20:TP=-3:LRA=7,apad=pad_dur=1.0",
                    "-ar", "16000", str(prepared)], check=True)
    path = prepared
    if platform.system() == "Windows":
        import winsound
        winsound.PlaySound(str(path), winsound.SND_FILENAME)
    else:
        subprocess.run(["ffplay", "-nodisp", "-autoexit", "-loglevel", "quiet", str(path)], check=True)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--device", required=True)
    parser.add_argument("--run-dir", type=Path, required=True)
    parser.add_argument("--voice", type=Path, default=Path.home() / "tools" / "voice" / "en_US-lessac-medium.onnx")
    parser.add_argument("--test-apk", type=Path, default=None)
    args = parser.parse_args()

    results = args.run_dir / "results"
    logs = args.run_dir / "logs"
    results.mkdir(parents=True, exist_ok=True)
    logs.mkdir(parents=True, exist_ok=True)
    serial = args.device
    adb_path = qc.find_adb()
    status = "PENDING HUMAN INPUT"
    blockers: list[str] = []

    _, pkg, _ = qc.adb(serial, "shell", "dumpsys", "package", APP, adb_path=adb_path)
    granted_match = re.search(r"android\.permission\.RECORD_AUDIO: granted=(true|false)", pkg)
    mic_granted = bool(granted_match and granted_match.group(1) == "true")
    if not mic_granted:
        blockers.append("RECORD_AUDIO is not granted. In the app: tap 'Tap to speak' or turn on 'Listen for Hey Intent' and allow the microphone.")

    rc, prefs, _ = qc.adb(serial, "shell", "run-as", APP, "cat", "shared_prefs/voice.xml", adb_path=adb_path)
    wake_enabled = rc == 0 and bool(re.search(r'name="wake"\s+value="true"', prefs))
    rc_model, out_model, _ = qc.adb(serial, "shell", "run-as", APP, "test", "-f",
                                    "no_backup/vosk-model-small-en-us-0.15/am/final.mdl", adb_path=adb_path)
    if rc_model != 0:
        blockers.append("Vosk model is missing from app private storage; run the offline model setup first.")
    _, win, _ = qc.adb(serial, "shell", "dumpsys", "window", adb_path=adb_path)
    unlocked = "mDreamingLockscreen=true" not in win and "isStatusBarKeyguard=true" not in win
    if not unlocked:
        blockers.append("Phone appears locked/asleep. Unlock it and keep the screen on; run only when a human is present.")

    rc_test_pkg, test_out, _ = qc.adb(serial, "shell", "pm", "path", APP + ".test", adb_path=adb_path)
    test_installed = rc_test_pkg == 0 and "package:" in test_out
    if not test_installed:
        blockers.append("QA instrumentation APK is not installed. Build :app:assembleDebugAndroidTest and install it with adb install -r -t.")

    record = {
        "timestamp_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "verification_method": "PHYSICAL MICROPHONE / SPEAKER",
        "status": status,
        "blockers": blockers,
        "microphone_permission_granted": mic_granted,
        "wake_listener_enabled": wake_enabled,
        "phone_unlocked": unlocked,
        "test_apk_installed": test_installed,
        "notes": "Harness is read-only unless all preconditions are met; it does not grant permissions or change preferences.",
    }

    if blockers:
        (results / "live-microphone-result.json").write_text(json.dumps(record, indent=2), encoding="utf-8")
        print(json.dumps(record, indent=2))
        print("Level B physical test remains PENDING HUMAN INPUT; no permission/preference was changed.")
        return 0

    try:
        if args.test_apk:
            subprocess.run([adb_path, "-s", serial, "install", "-r", "-t", str(args.test_apk)], check=True)
        with tempfile.TemporaryDirectory() as tmp:
            wake_wav = Path(tmp) / "wake.wav"
            cmd_wav = Path(tmp) / "command.wav"
            synthesize_wav(WAKE_TEXT, args.voice, wake_wav, qc.find_ffmpeg())
            synthesize_wav(COMMAND_TEXT, args.voice, cmd_wav, qc.find_ffmpeg())
            token = secrets.token_hex(6)
            def events():
                _, lines, _ = qc.adb(serial, "logcat", "-d", "-s", "QALiveMic:I", timeout=5, adb_path=adb_path)
                return [line.split(token + " ", 1)[1].strip() for line in lines.splitlines() if token + " " in line]
            proc = subprocess.Popen(
                [adb_path, "-s", serial, "shell", "am", "instrument", "-w", "-e", "class",
                 APP + ".voice.QaLiveMicrophoneTest", "-e", "qaLiveMic", "true", "-e", "qaToken", token, RUNNER],
                stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")
            played = []
            try:
                for ready, wav in [("WAKE_READY", wake_wav), ("COMMAND_READY", cmd_wav)]:
                    deadline = time.monotonic() + 16
                    while proc.poll() is None and time.monotonic() < deadline:
                        if ready in events():
                            time.sleep(0.9 if ready == "COMMAND_READY" else 0.5)
                            play_wav(wav)
                            played.append(ready)
                            break
                        time.sleep(0.15)
                    if ready not in played:
                        break
                output, _ = proc.communicate(timeout=30)
            finally:
                if proc.poll() is None:
                    proc.kill()
                    proc.wait()
            (logs / "live-microphone-instrument.log").write_text(qc.sanitize(output, serial), encoding="utf-8")
            observed = events()
            wake = "wakeDetected=true" in observed
            valid = "OK (1 test)" in output and "WAKE_READY" in played and (not wake or "COMMAND_READY" in played)
            passed = wake and "command=match" in observed
            record.update(status=("PASS" if passed else "FAIL") if valid else "BLOCKED",
                          wake_detected=wake, command_expected=COMMAND_TEXT, events=observed,
                          played=played, command_transcript=COMMAND_TEXT if passed else "",
                          notes="Foreground production AudioRecord and Vosk. No action executed. No raw audio saved.")
    except Exception as exc:  # keep the harness honest about failures
        record.update({"status": "BLOCKED", "error": f"{type(exc).__name__}: {exc}"})

    (results / "live-microphone-result.json").write_text(json.dumps(record, indent=2), encoding="utf-8")
    print(json.dumps(record, indent=2))
    return 0 if record["status"] in ("PASS", "PENDING HUMAN INPUT") else 2


if __name__ == "__main__":
    raise SystemExit(main())
