#!/usr/bin/env python3
"""Repeat one instrumentation test class N times on a device to quantify flakiness.

Example:
  python scripts/run-flake-repeat.py --device <serial> --run-dir <run> \\
      --class com.intentlauncher.app.ui.CalculatorScreenTest --runs 20

Writes results/flake-repeat.json, results/flake-repeat.csv and logs/flake-*.log.
"""

from __future__ import annotations

import argparse
import csv
import json
import re
import subprocess
import sys
import time
from datetime import datetime, timezone
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import qa_common as qc  # noqa: E402

APP = "com.intentlauncher.app"
RUNNER = APP + ".test/androidx.test.runner.AndroidJUnitRunner"


def parse(output: str) -> dict:
    ok = re.search(r"OK \((\d+) tests?\)", output)
    failed = re.search(r"Tests run:\s*(\d+),\s*Failures:\s*(\d+)", output)
    if ok:
        return {"tests": int(ok.group(1)), "failures": 0, "passed": True, "summary": ok.group(0)}
    if failed:
        names = re.findall(r"^\d+\)\s+(\S+)\(", output, re.M)
        return {"tests": int(failed.group(1)), "failures": int(failed.group(2)), "passed": False,
                "summary": failed.group(0), "failed_tests": names[:10]}
    return {"tests": 0, "failures": 0, "passed": False, "summary": "no JUnit summary parsed", "failed_tests": []}


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--device", required=True)
    parser.add_argument("--run-dir", type=Path, required=True)
    parser.add_argument("--class", dest="klass", required=True)
    parser.add_argument("--runs", type=int, default=20)
    args = parser.parse_args()
    results = args.run_dir / "results"
    logs = args.run_dir / "logs"
    results.mkdir(parents=True, exist_ok=True)
    logs.mkdir(parents=True, exist_ok=True)
    adb = qc.find_adb()
    rows = []
    for i in range(1, args.runs + 1):
        started = time.time()
        proc = subprocess.run(
            [adb, "-s", args.device, "shell", "am", "instrument", "-w", "-e", "class", args.klass, RUNNER],
            capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=300)
        out = proc.stdout + proc.stderr
        parsed = parse(out)
        (logs / f"flake-{i:02d}.log").write_text(qc.sanitize(out, args.device), encoding="utf-8")
        rows.append({"run": i, "result": "PASS" if parsed["passed"] else "FAIL", "tests": parsed["tests"],
                     "failures": parsed["failures"], "failed_tests": ";".join(parsed.get("failed_tests") or []),
                     "elapsed_s": round(time.time() - started, 1),
                     "timestamp_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")})
        print(f"run {i}/{args.runs}: {rows[-1]['result']} ({rows[-1]['elapsed_s']}s)", flush=True)
    failures = sum(1 for r in rows if r["result"] == "FAIL")
    passes = len(rows) - failures
    summary = {
        "test_class": args.klass, "runs": len(rows), "passes": passes, "failures": failures,
        "failure_rate": round(failures / len(rows), 4) if rows else None,
        "status": "FLAKY" if failures and passes else ("FAIL" if failures else "PASS"),
        "failed_tests": sorted({t for r in rows for t in r["failed_tests"].split(";") if t}),
        "results": rows,
        "generated_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
    }
    (results / "flake-repeat.json").write_text(json.dumps(summary, indent=2), encoding="utf-8")
    with (results / "flake-repeat.csv").open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=list(rows[0].keys()))
        writer.writeheader()
        writer.writerows(rows)
    print(json.dumps({k: summary[k] for k in ("test_class", "runs", "passes", "failures", "failure_rate", "status")}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
