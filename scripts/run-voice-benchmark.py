#!/usr/bin/env python3
"""Run a batch offline-speech benchmark on a connected Android device.

Pushes synthetic PCM fixtures + manifests into the debug app's cache, runs the
QA instrumentation batch (never opens the microphone), pulls JSONL results,
and evaluates every trial against its expected semantic outcome.
"""

from __future__ import annotations

import argparse
import csv
import json
import subprocess
import sys
import tarfile
import tempfile
import time
from pathlib import Path
from typing import Any

sys.path.insert(0, str(Path(__file__).resolve().parent))
import qa_common as qc  # noqa: E402

APP = "com.intentlauncher.app"
RUNNER = APP + ".test/androidx.test.runner.AndroidJUnitRunner"
# Fixtures are read from /data/local/tmp (shell-pushed, world-readable by the app). The app
# process cannot write to /data/local/tmp, so on-device QA harnesses write JSONL results to
# the app's external files dir, which adb shell can read.
FIXTURE_DIR = "/data/local/tmp/intent-qa-speech"
OUT_DIR = "/sdcard/Android/data/com.intentlauncher.app/files/qa"
SERIES_FIELDS = [
    "trial_id", "utterance_id", "text", "category", "language", "expected_kind", "expected_json",
    "voice", "locale", "accent", "speed", "variant", "noise", "snr_db", "success",
    "failure_reason", "wake", "wake_detected", "raw_transcript", "refined_transcript",
    "intent_kind", "intent_text", "fallback", "message_recipient", "message_app",
    "message_body", "message_valid", "negated", "decode_ms", "decoded", "used", "total",
]


def bucket(expected: dict[str, Any], row: dict[str, Any]) -> tuple[str, str]:
    kind = expected["kind"]
    exp_bucket = {
        "wake": "wake", "message": "message", "message_reject": "reject",
        "panel": "panel", "change": "change", "open_app": "open_app",
        "web_search": "web_search", "calculate": "calculate", "intent": expected.get("intent", "intent"),
        "reject": "reject",
    }.get(kind, kind)
    if kind == "wake":
        pred = "wake" if row.get("wakeDetected") else "no_wake"
    elif kind == "message":
        pred = "message" if row.get("messageValid") else "reject_or_null"
    elif kind == "message_reject":
        pred = "message" if row.get("messageValid") else "reject"
    elif kind in ("panel", "change"):
        parsed = qc.parse_agent_command(row.get("fallback"))
        pred = parsed.get("kind") if parsed and parsed.get("kind") in ("panel", "change") else "other_or_null"
    elif kind == "open_app":
        pred = "open_app" if row.get("intentKind") == "OpenApplication" else (row.get("intentKind") or "unknown")
    elif kind == "web_search":
        pred = "web_search" if row.get("intentKind") == "WebSearch" else (row.get("intentKind") or "unknown")
    elif kind == "calculate":
        pred = "calculate" if row.get("intentKind") == "Calculate" else (row.get("intentKind") or "unknown")
    elif kind == "intent":
        pred = row.get("intentKind") or "unknown"
    elif kind == "reject":
        if row.get("fallback") not in (None, "", "null"):
            parsed = qc.parse_agent_command(row.get("fallback"))
            pred = parsed.get("kind", "other") if parsed else "other"
        elif row.get("messageValid"):
            pred = "message"
        else:
            pred = "reject"
    else:
        pred = row.get("intentKind") or "unknown"
    return exp_bucket, pred


def summarize(rows: list[dict[str, Any]]) -> dict[str, Any]:
    total = len(rows)
    success = sum(1 for r in rows if r["success"] == "true")

    def group(field: str) -> dict[str, dict[str, Any]]:
        out: dict[str, dict[str, Any]] = {}
        for r in rows:
            out.setdefault(r[field], []).append(r)
        result = {}
        for key, vals in sorted(out.items()):
            passed = sum(1 for r in vals if r["success"] == "true")
            lat = [float(r["decode_ms"]) for r in vals if r["decode_ms"] not in ("", None)]
            result[key] = {
                "total": len(vals), "passed": passed,
                "accuracy": round(passed / len(vals), 4) if vals else None,
                "latency_ms": qc.latency_stats(lat),
            }
        return result

    failures = []
    for r in rows:
        if r["success"] != "true":
            failures.append({
                "trial_id": r["trial_id"], "text": r["text"], "category": r["category"],
                "voice": r["voice"], "speed": r["speed"], "noise": r["noise"], "snr_db": r["snr_db"],
                "expected": json.loads(r["expected_json"]), "raw": r["raw_transcript"],
                "refined": r["refined_transcript"], "intent": r["intent_text"],
                "fallback": r["fallback"], "message": (
                    f"{r['message_recipient']}/{r['message_app']}/{r['message_body']}"
                    if r["message_valid"] == "true" else ""),
                "reason": r["failure_reason"],
            })
    matrix: dict[str, dict[str, int]] = {}
    for r in rows:
        expected = json.loads(r["expected_json"])
        exp_b, pred_b = bucket(expected, {
            "wakeDetected": r["wake_detected"] == "true", "messageValid": r["message_valid"] == "true",
            "fallback": r["fallback"], "intentKind": r["intent_kind"],
        })
        matrix.setdefault(exp_b, {})
        matrix[exp_b][pred_b] = matrix[exp_b].get(pred_b, 0) + 1
    latencies = [float(r["decode_ms"]) for r in rows if r["decode_ms"] not in ("", None)]
    return {
        "total": total,
        "completed": sum(1 for r in rows if r["raw_transcript"] or r["wake_detected"] == "true"),
        "passed": success,
        "failed": total - success,
        "accuracy": round(success / total, 4) if total else None,
        "by_category": group("category"),
        "by_voice": group("voice"),
        "by_locale": group("locale"),
        "by_accent": group("accent"),
        "by_variant": group("variant"),
        "by_noise": group("noise"),
        "by_snr_db": group("snr_db"),
        "by_speed": group("speed"),
        "by_language": group("language"),
        "latency_ms": qc.latency_stats(latencies),
        "confusion_matrix": matrix,
        "failures": failures,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--device", required=True)
    parser.add_argument("--run-dir", type=Path, required=True)
    parser.add_argument("--dataset-dir", type=Path, required=True)
    parser.add_argument("--audio-dir", type=Path, required=True)
    parser.add_argument("--batch-size", type=int, default=120)
    parser.add_argument("--test-apk", type=Path, default=None)
    parser.add_argument("--skip-text-pipeline", action="store_true")
    parser.add_argument("--skip-device", action="store_true", help="Recompute metrics from an existing collected JSONL")
    args = parser.parse_args()

    results = args.run_dir / "results"
    results.mkdir(parents=True, exist_ok=True)
    logs = args.run_dir / "logs"
    logs.mkdir(parents=True, exist_ok=True)
    dataset_dir = args.dataset_dir.resolve()
    audio_dir = args.audio_dir.resolve()
    adb_path = qc.find_adb()
    serial = args.device

    with (dataset_dir / "speech-trials.csv").open(encoding="utf-8", newline="") as f:
        meta = {row["trial_id"]: row for row in csv.DictReader(f)}
    with (dataset_dir / "speech-dataset.jsonl").open(encoding="utf-8") as f:
        items = {json.loads(line)["id"]: json.loads(line) for line in f if line.strip()}

    raw_rows: dict[str, dict[str, Any]] = {}
    text_rows: dict[str, dict[str, Any]] = {}

    if not args.skip_device:
        if args.test_apk:
            rc = subprocess.run([adb_path, "-s", serial, "install", "-r", "-t", str(args.test_apk)]).returncode
            if rc != 0:
                raise SystemExit("Failed to install instrumentation APK")

        # Bundle fixtures and manifests into one archive for a fast push + app-user extraction.
        with tempfile.TemporaryDirectory() as tmp:
            archive_path = Path(tmp) / "intent-qa-speech.tar"
            with tarfile.open(archive_path, "w") as tar:
                tar.add(dataset_dir / "device-manifest.tsv", arcname="device-manifest.tsv")
                tar.add(dataset_dir / "text-manifest.tsv", arcname="text-manifest.tsv")
                for trial_id, row in meta.items():
                    tar.add(audio_dir / row["pcm_file"], arcname=row["pcm_file"], recursive=False)
            remote = "/data/local/tmp/intent-qa-speech.tar"
            subprocess.run([adb_path, "-s", serial, "push", str(archive_path), remote], check=True)
            qc.adb(serial, "shell", "chmod", "644", remote, adb_path=adb_path)
        # adb shell joins its arguments into one device-shell command string, so pass the whole
        # compound command as a single argument (passing "sh", "-c", "<cmd>" separately lets the
        # device shell run `sh -c rm ...` and drops the rest of the command).
        rc, out, err = qc.adb(serial, "shell",
                              f"rm -rf {FIXTURE_DIR}; mkdir -p {FIXTURE_DIR}; tar -xf /data/local/tmp/intent-qa-speech.tar -C {FIXTURE_DIR}; "
                              f"rm -f {OUT_DIR}/text-results.jsonl {OUT_DIR}/results-*.jsonl",
                              timeout=180, adb_path=adb_path)
        if rc == 0:
            qc.adb(serial, "shell", "chmod", "-R", "a+rX", FIXTURE_DIR, adb_path=adb_path)
        if rc != 0:
            raise SystemExit(f"Fixture extraction failed: {out}\\n{err}")
        _, present, _ = qc.adb(serial, "shell", "test", "-f", f"{FIXTURE_DIR}/device-manifest.tsv", "&&", "echo", "PRESENT",
                               timeout=60, adb_path=adb_path)
        if "PRESENT" not in present:
            raise SystemExit(f"Fixture extraction produced no manifest in {FIXTURE_DIR}")

        sampler = qc.ResourceSampler(serial, results / "resources-voice.csv", interval=5.0, adb_path=adb_path)
        sampler.start()
        try:
            if not args.skip_text_pipeline:
                run_log = subprocess.run(
                    [adb_path, "-s", serial, "shell", "am", "instrument", "-w", "-e", "class",
                     APP + ".voice.QaTextPipelineTest", "-e", "qaTextBatch", "true", RUNNER],
                    capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=300,
                )
                (logs / "qa-text-pipeline-instrument.log").write_text(
                    qc.sanitize(run_log.stdout + run_log.stderr, serial), encoding="utf-8")
                rc, out, _ = qc.adb(serial, "shell", "cat", f"{OUT_DIR}/text-results.jsonl",
                                    timeout=120, adb_path=adb_path)
                if rc == 0 and out.strip():
                    (results / "text-pipeline-results.jsonl").write_text(out, encoding="utf-8")
                    for line in out.splitlines():
                        if line.strip():
                            row = json.loads(line)
                            text_rows[row["id"]] = row

            total = len(meta)
            for start in range(0, total, args.batch_size):
                count = min(args.batch_size, total - start)
                batch_log = logs / f"qa-voice-batch-{start}.log"
                started = time.time()
                run_log = subprocess.run(
                    [adb_path, "-s", serial, "shell", "am", "instrument", "-w", "-e", "class",
                     APP + ".voice.QaSpeechBatchTest", "-e", "qaSpeechBatch", "true",
                     "-e", "qaStart", str(start), "-e", "qaCount", str(count), RUNNER],
                    capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=1200,
                )
                batch_log.write_text(qc.sanitize(run_log.stdout + run_log.stderr, serial), encoding="utf-8")
                rc, out, err = qc.adb(serial, "shell", "cat",
                                      f"{OUT_DIR}/results-{start}.jsonl", timeout=180, adb_path=adb_path)
                if rc != 0 or not out.strip():
                    print(f"Batch {start} returned no result file (instrument rc={run_log.returncode}, cat rc={rc})", flush=True)
                    print(err[-500:], flush=True)
                    continue
                (results / f"voice-batch-{start}.jsonl").write_text(out, encoding="utf-8")
                for line in out.splitlines():
                    if line.strip():
                        row = json.loads(line)
                        raw_rows[row["id"]] = row
                print(f"batch start={start} count={count} collected={len(raw_rows)} elapsed={time.time() - started:.1f}s", flush=True)
        finally:
            sampler.stop()
            qc.adb(serial, "shell", "rm", "-f", "/data/local/tmp/intent-qa-speech.tar", adb_path=adb_path)
            qc.adb(serial, "shell", "rm", "-rf", FIXTURE_DIR, adb_path=adb_path)
            qc.adb(serial, "shell",
                   f"rm -f {OUT_DIR}/text-results.jsonl {OUT_DIR}/results-*.jsonl; rmdir {OUT_DIR} 2>/dev/null; true",
                   adb_path=adb_path)
    else:
        for path in sorted(results.glob("voice-batch-*.jsonl")):
            for line in path.read_text(encoding="utf-8").splitlines():
                if line.strip():
                    row = json.loads(line)
                    raw_rows[row["id"]] = row
        text_file = results / "text-pipeline-results.jsonl"
        if text_file.is_file():
            for line in text_file.read_text(encoding="utf-8").splitlines():
                if line.strip():
                    row = json.loads(line)
                    text_rows[row["id"]] = row

    # Join and evaluate voice trials.
    out_rows: list[dict[str, Any]] = []
    for trial_id, m in meta.items():
        item = items[m["utterance_id"]]
        expected = item["expected"]
        dev = raw_rows.get(trial_id)
        if dev is None:
            row = {k: "" for k in SERIES_FIELDS}
            row.update({
                "trial_id": trial_id, "utterance_id": m["utterance_id"], "text": m["text"],
                "category": m["category"], "language": m["language"], "expected_kind": expected["kind"],
                "expected_json": json.dumps(expected, ensure_ascii=False, separators=(",", ":")),
                "voice": m["voice"], "locale": m["locale"], "accent": m["accent"], "speed": m["speed"],
                "variant": m["variant"], "noise": m["noise"], "snr_db": m["snr_db"],
                "success": "", "failure_reason": "missing device result", "wake": "true" if expected["kind"] == "wake" else "false",
            })
            out_rows.append(row)
            continue
        ok, reason = qc.evaluate_voice(dev, expected)
        msg = dev.get("message") or {}
        row = {
            "trial_id": trial_id, "utterance_id": m["utterance_id"], "text": m["text"],
            "category": m["category"], "language": m["language"], "expected_kind": expected["kind"],
            "expected_json": json.dumps(expected, ensure_ascii=False, separators=(",", ":")),
            "voice": m["voice"], "locale": m["locale"], "accent": m["accent"], "speed": m["speed"],
            "variant": m["variant"], "noise": m["noise"], "snr_db": m["snr_db"],
            "success": "true" if ok else "false", "failure_reason": "" if ok else reason,
            "wake": "true" if dev.get("wake") else "false",
            "wake_detected": "true" if dev.get("wakeDetected") else "false",
            "raw_transcript": dev.get("raw", ""), "refined_transcript": dev.get("refined", ""),
            "intent_kind": dev.get("intentKind", ""), "intent_text": dev.get("intentText", ""),
            "fallback": dev.get("fallback", "null"),
            "message_recipient": msg.get("recipient", ""), "message_app": msg.get("app", ""),
            "message_body": msg.get("body", ""),
            "message_valid": "true" if dev.get("messageValid") else "false",
            "negated": "true" if dev.get("negated") else "false",
            "decode_ms": dev.get("decode_ms", ""), "decoded": "true" if dev.get("decoded") else "false",
            "used": dev.get("used", ""), "total": dev.get("total", ""),
        }
        out_rows.append(row)

    with (results / "voice-trials.csv").open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=SERIES_FIELDS)
        writer.writeheader()
        writer.writerows(out_rows)
    collected = [r for r in out_rows if r["trial_id"] in raw_rows]
    summary = summarize(collected)
    summary.update(planned=len(out_rows), collected=len(collected),
                   missing=len(out_rows) - len(collected))
    summary["device_serial_present"] = bool(raw_rows)
    summary["source"] = "Android Vosk replay + CommandSpeech refine + deterministic parser/fallback" if not args.skip_device else "re-evaluated collected JSONL"
    (results / "voice-summary.json").write_text(json.dumps(summary, indent=2, ensure_ascii=False), encoding="utf-8")

    # Evaluate the text pipeline (for deterministic offline local-command/fallback coverage).
    if text_rows:
        text_out = []
        for uid, item in items.items():
            dev = text_rows.get(uid)
            if not dev:
                continue
            ok, reason = qc.evaluate_text(dev, item["expected"])
            msg = dev.get("message") or {}
            text_out.append({
                "utterance_id": uid, "text": item["text"], "category": item["category"],
                "language": item["language"], "expected_kind": item["expected"]["kind"],
                "expected_json": json.dumps(item["expected"], ensure_ascii=False, separators=(",", ":")),
                "success": "true" if ok else "false", "failure_reason": "" if ok else reason,
                "intent_kind": dev.get("intentKind", ""), "intent_text": dev.get("intentText", ""),
                "validator": dev.get("validator", ""), "validator_reason": dev.get("validatorReason", ""),
                "fallback": dev.get("fallback", "null"), "message_recipient": msg.get("recipient", ""),
                "message_app": msg.get("app", ""), "message_body": msg.get("body", ""),
            })
        fields = list(text_out[0].keys()) if text_out else []
        with (results / "text-pipeline-trials.csv").open("w", encoding="utf-8", newline="") as f:
            writer = csv.DictWriter(f, fieldnames=fields)
            writer.writeheader()
            writer.writerows(text_out)
        scored = [r for r in text_out if r["expected_kind"] != "wake"]
        passed = sum(1 for r in scored if r["success"] == "true")
        summary_text = {
            "total": len(scored), "passed": passed, "failed": len(scored) - passed,
            "accuracy": round(passed / len(scored), 4) if scored else None,
            "by_category": {},
            "failures": [r for r in text_out if r["success"] != "true" and r["expected_kind"] != "wake"],
        }
        for r in scored:
            bucket_row = summary_text["by_category"].setdefault(r["category"], {"total": 0, "passed": 0})
            bucket_row["total"] += 1
            bucket_row["passed"] += 1 if r["success"] == "true" else 0
        for v in summary_text["by_category"].values():
            v["accuracy"] = round(v["passed"] / v["total"], 4) if v["total"] else None
        (results / "text-pipeline-summary.json").write_text(json.dumps(summary_text, indent=2, ensure_ascii=False), encoding="utf-8")
        print(f"Text pipeline: {passed}/{len(scored)} = {summary_text['accuracy']}")

    print(f"Voice trials: {summary['passed']}/{summary['total']} = {summary['accuracy']}")
    print(f"Latency ms: {json.dumps(summary['latency_ms'])}")
    return 0 if raw_rows.keys() == meta.keys() else 3


if __name__ == "__main__":
    raise SystemExit(main())
