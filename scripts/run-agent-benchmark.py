#!/usr/bin/env python3
"""Run the 120-prompt on-device Qwen3 0.6B benchmark and evaluate results."""

from __future__ import annotations

import argparse
import csv
import json
import subprocess
import sys
import tarfile
import tempfile
from pathlib import Path
from typing import Any

sys.path.insert(0, str(Path(__file__).resolve().parent))
import qa_common as qc  # noqa: E402

APP = "com.intentlauncher.app"
RUNNER = APP + ".test/androidx.test.runner.AndroidJUnitRunner"
# Fixtures are read from /data/local/tmp (shell-pushed, world-readable by the app). The app
# process cannot write to /data/local/tmp, so on-device QA harnesses write JSONL results to
# the app's external files dir, which adb shell can read.
FIXTURE_DIR = "/data/local/tmp/intent-qa-agent"
OUT_DIR = "/sdcard/Android/data/com.intentlauncher.app/files/qa"
CSV_FIELDS = [
    "id", "prompt", "category", "language", "expected_kind", "expected_json", "ms",
    "raw", "fallback", "reviewed", "raw_match", "final_match", "fallback_match",
    "error", "failure_reason",
]


def match(value: str, expected: dict[str, Any]) -> bool:
    return qc.agent_command_matches(value, expected)


def summarize(rows: list[dict[str, Any]]) -> dict[str, Any]:
    total = len(rows)
    raw_ok = sum(1 for r in rows if r["raw_match"] == "true")
    final_ok = sum(1 for r in rows if r["final_match"] == "true")
    errors = [r for r in rows if r["error"]]
    negatives = [r for r in rows if r["expected_kind"] == "null"]
    positives = [r for r in rows if r["expected_kind"] != "null"]
    false_actions = [r for r in negatives if r["reviewed"] != "null"]
    missed_actions = [r for r in positives if r["reviewed"] == "null"]

    def group(field: str) -> dict[str, dict[str, Any]]:
        groups: dict[str, list[dict[str, Any]]] = {}
        for r in rows:
            groups.setdefault(r[field], []).append(r)
        out = {}
        for key, vals in sorted(groups.items()):
            out[key] = {
                "total": len(vals),
                "raw_validated_passed": sum(1 for r in vals if r["raw_match"] == "true"),
                "final_passed": sum(1 for r in vals if r["final_match"] == "true"),
                "final_accuracy": round(sum(1 for r in vals if r["final_match"] == "true") / len(vals), 4),
                "raw_accuracy": round(sum(1 for r in vals if r["raw_match"] == "true") / len(vals), 4),
                "latency_ms": qc.latency_stats([float(r["ms"]) for r in vals if r["ms"] not in ("", None)]),
            }
        return out

    # Confusion matrix based on output bucket.
    def out_bucket(value: str) -> str:
        parsed = qc.parse_agent_command(value)
        if not parsed:
            return "null"
        if parsed["kind"] == "launcher":
            query = parsed.get("query", "").lower()
            if query.startswith("navigate to "):
                return "launcher_navigate"
            if query.startswith("open "):
                return "launcher_open"
            return "launcher_other"
        return parsed["kind"]

    matrix: dict[str, dict[str, int]] = {}
    for r in rows:
        exp = r["expected_kind"]
        if exp == "null":
            exp = "null"
        elif exp == "launcher":
            exp = "launcher"
        matrix.setdefault(exp, {})
        pred = out_bucket(r["reviewed"])
        matrix[exp][pred] = matrix[exp].get(pred, 0) + 1

    return {
        "total": total,
        "raw_validated_passed": raw_ok,
        "raw_validated_accuracy": round(raw_ok / total, 4) if total else None,
        "final_passed": final_ok,
        "final_failed": total - final_ok,
        "final_accuracy": round(final_ok / total, 4) if total else None,
        "errors": len(errors),
        "negatives": len(negatives),
        "negatives_passed": sum(1 for r in negatives if r["final_match"] == "true"),
        "false_actions_on_negative": len(false_actions),
        "false_action_rate_on_negatives": round(len(false_actions) / len(negatives), 4) if negatives else None,
        "positives": len(positives),
        "positives_passed": sum(1 for r in positives if r["final_match"] == "true"),
        "missed_actions_on_positive": len(missed_actions),
        "fallback_rescues": sum(1 for r in rows if r["raw_match"] != "true" and r["final_match"] == "true"),
        "latency_ms": qc.latency_stats([float(r["ms"]) for r in rows if r["ms"] not in ("", None)]),
        "by_category": group("category"),
        "by_language": group("language"),
        "confusion_matrix": matrix,
        "false_actions": [
            {"id": r["id"], "prompt": r["prompt"], "category": r["category"],
             "raw": r["raw"], "fallback": r["fallback"], "reviewed": r["reviewed"]}
            for r in false_actions
        ],
        "failures": [
            {"id": r["id"], "prompt": r["prompt"], "category": r["category"], "language": r["language"],
             "expected": json.loads(r["expected_json"]), "raw": r["raw"], "fallback": r["fallback"],
             "reviewed": r["reviewed"], "reason": r["failure_reason"], "error": r["error"]}
            for r in rows if r["final_match"] != "true"
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--device", required=True)
    parser.add_argument("--run-dir", type=Path, required=True)
    parser.add_argument("--dataset-dir", type=Path, required=True)
    parser.add_argument("--test-apk", type=Path, default=None)
    parser.add_argument("--skip-device", action="store_true")
    args = parser.parse_args()

    results = args.run_dir / "results"
    logs = args.run_dir / "logs"
    results.mkdir(parents=True, exist_ok=True)
    logs.mkdir(parents=True, exist_ok=True)
    adb_path = qc.find_adb()
    serial = args.device

    with (args.dataset_dir / "agent-prompts.jsonl").open(encoding="utf-8") as f:
        items = [json.loads(line) for line in f if line.strip()]
    by_id = {item["id"]: item for item in items}

    raw_rows: dict[str, dict[str, Any]] = {}
    if not args.skip_device:
        if args.test_apk:
            subprocess.run([adb_path, "-s", serial, "install", "-r", "-t", str(args.test_apk)], check=True)
        with tempfile.TemporaryDirectory() as tmp:
            archive_path = Path(tmp) / "intent-qa-agent.tar"
            with tarfile.open(archive_path, "w") as tar:
                tar.add(args.dataset_dir / "agent-manifest.tsv", arcname="agent-manifest.tsv")
            remote = "/data/local/tmp/intent-qa-agent.tar"
            subprocess.run([adb_path, "-s", serial, "push", str(archive_path), remote], check=True)
            qc.adb(serial, "shell", "chmod", "644", remote, adb_path=adb_path)
        # adb shell joins its arguments into one device-shell command; pass the compound command whole.
        rc, out, err = qc.adb(serial, "shell",
                              f"rm -rf {FIXTURE_DIR}; mkdir -p {FIXTURE_DIR}; tar -xf /data/local/tmp/intent-qa-agent.tar -C {FIXTURE_DIR}; "
                              f"rm -f {OUT_DIR}/agent-results-*.jsonl",
                              adb_path=adb_path)
        if rc == 0:
            qc.adb(serial, "shell", "chmod", "-R", "a+rX", FIXTURE_DIR, adb_path=adb_path)
        if rc != 0:
            raise SystemExit(f"Agent fixture extraction failed: {out}\\n{err}")
        _, present, _ = qc.adb(serial, "shell", "test", "-f", f"{FIXTURE_DIR}/agent-manifest.tsv", "&&", "echo", "PRESENT",
                               adb_path=adb_path)
        if "PRESENT" not in present:
            raise SystemExit(f"Agent fixture extraction produced no manifest in {FIXTURE_DIR}")
        sampler = qc.ResourceSampler(serial, results / "resources-agent.csv", interval=5.0, adb_path=adb_path)
        sampler.start()
        try:
            started = subprocess.run(
                [adb_path, "-s", serial, "shell", "am", "instrument", "-w", "-e", "class",
                 APP + ".voice.QaAgentBenchmarkTest", "-e", "qaAgentBatch", "true", RUNNER],
                capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=1800,
            )
            (logs / "qa-agent-benchmark-instrument.log").write_text(
                qc.sanitize(started.stdout + started.stderr, serial), encoding="utf-8")
            rc, out, err = qc.adb(serial, "shell", "cat", f"{OUT_DIR}/agent-results-0.jsonl",
                                  timeout=120, adb_path=adb_path)
            if rc == 0 and out.strip():
                (results / "agent-raw-results.jsonl").write_text(out, encoding="utf-8")
                for line in out.splitlines():
                    if line.strip():
                        row = json.loads(line)
                        raw_rows[row["id"]] = row
        finally:
            sampler.stop()
            qc.adb(serial, "shell", "rm", "-f", "/data/local/tmp/intent-qa-agent.tar", adb_path=adb_path)
            qc.adb(serial, "shell", "rm", "-rf", FIXTURE_DIR, adb_path=adb_path)
            qc.adb(serial, "shell",
                   f"rm -f {OUT_DIR}/agent-results-*.jsonl; rmdir {OUT_DIR} 2>/dev/null; true",
                   adb_path=adb_path)
    else:
        file = results / "agent-raw-results.jsonl"
        if file.is_file():
            for line in file.read_text(encoding="utf-8").splitlines():
                if line.strip():
                    row = json.loads(line)
                    raw_rows[row["id"]] = row

    out_rows: list[dict[str, Any]] = []
    for item in items:
        expected = item["expected"]
        dev = raw_rows.get(item["id"])
        if dev is None:
            out_rows.append({
                "id": item["id"], "prompt": item["prompt"], "category": item["category"],
                "language": item["language"], "expected_kind": expected["kind"],
                "expected_json": json.dumps(expected, ensure_ascii=False, separators=(",", ":")),
                "ms": "", "raw": "null", "fallback": "null", "reviewed": "null",
                "raw_match": "false", "final_match": "false", "fallback_match": "false",
                "error": "", "failure_reason": "missing device result",
            })
            continue
        raw = dev.get("raw", "null")
        fallback = dev.get("fallback", "null")
        reviewed = dev.get("reviewed", "null")
        raw_ok = match(raw, expected)
        final_ok = match(reviewed, expected)
        fb_ok = match(fallback, expected)
        reason = ""
        if not final_ok:
            exp_kind = expected["kind"]
            if exp_kind == "null" and reviewed != "null":
                reason = f"false action on negative request: {reviewed}"
            elif exp_kind != "null" and reviewed == "null":
                reason = "supported action missed (null)"
            else:
                reason = f"action mismatch; expected {expected}"
        out_rows.append({
            "id": item["id"], "prompt": item["prompt"], "category": item["category"],
            "language": item["language"], "expected_kind": expected["kind"],
            "expected_json": json.dumps(expected, ensure_ascii=False, separators=(",", ":")),
            "ms": dev.get("ms", ""), "raw": raw, "fallback": fallback, "reviewed": reviewed,
            "raw_match": "true" if raw_ok else "false",
            "final_match": "true" if final_ok else "false",
            "fallback_match": "true" if fb_ok else "false",
            "error": dev.get("error", ""), "failure_reason": reason,
        })

    with (results / "agent-trials.csv").open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=CSV_FIELDS)
        writer.writeheader()
        writer.writerows(out_rows)
    collected = [r for r in out_rows if r["id"] in raw_rows]
    summary = summarize(collected)
    summary.update(planned=len(items), collected=len(collected), missing=len(items)-len(collected))
    summary["device_serial_present"] = bool(raw_rows)
    (results / "agent-summary.json").write_text(json.dumps(summary, indent=2, ensure_ascii=False), encoding="utf-8")
    print(json.dumps({k: v for k, v in summary.items() if k not in ("by_category", "by_language", "confusion_matrix", "failures", "false_actions")}, indent=2))
    print(f"Agent: raw={summary['raw_validated_passed']}/{summary['total']} final={summary['final_passed']}/{summary['total']} false_actions={summary['false_actions_on_negative']}")
    return 0 if raw_rows.keys() == {item["id"] for item in items} else 3


if __name__ == "__main__":
    raise SystemExit(main())
