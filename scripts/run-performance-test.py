#!/usr/bin/env python3
"""Measure cold/warm launch, idle memory, graphics stats, battery and thermal state."""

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
ACTIVITY = APP + "/.MainActivity"


def parse_start(output: str) -> dict:
    def grab(pattern: str, default: str = "") -> str:
        match = re.search(pattern, output)
        return match.group(1) if match else default

    return {
        "status": grab(r"Status:\s*(\S+)"),
        "launch_state": grab(r"LaunchState:\s*(\S+)"),
        "total_ms": int(grab(r"TotalTime:\s*(\d+)", "-1")),
        "wait_ms": int(grab(r"WaitTime:\s*(\d+)", "-1")),
    }


def graph_stats(text: str) -> dict:
    out = {}
    for key, pattern in {
        "total_frames": r"Total frames rendered:\s*(\d+)",
        "janky_frames": r"Janky frames:\s*(\d+)",
        "janky_percent": r"Janky frames:.*?\(([0-9.]+)%\)",
        "p50_ms": r"50th percentile:\s*(\d+)ms",
        "p90_ms": r"90th percentile:\s*(\d+)ms",
        "p95_ms": r"95th percentile:\s*(\d+)ms",
        "p99_ms": r"99th percentile:\s*(\d+)ms",
        "missed_vsync": r"Number Missed Vsync:\s*(\d+)",
        "slow_ui_thread": r"Number Slow UI thread:\s*(\d+)",
        "slow_bitmap": r"Number Slow bitmap uploads:\s*(\d+)",
        "slow_issue": r"Number Slow issue draw commands:\s*(\d+)",
    }.items():
        match = re.search(pattern, text)
        if match:
            value = match.group(1)
            out[key] = float(value) if "." in value else int(value)
    return out


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--device", required=True)
    parser.add_argument("--run-dir", type=Path, required=True)
    parser.add_argument("--cold-runs", type=int, default=5)
    parser.add_argument("--warm-runs", type=int, default=10)
    args = parser.parse_args()

    results = args.run_dir / "results"
    logs = args.run_dir / "logs"
    results.mkdir(parents=True, exist_ok=True)
    logs.mkdir(parents=True, exist_ok=True)
    serial = args.device
    adb_path = qc.find_adb()

    rows = []
    cold, warm = [], []

    def wake_home() -> None:
        qc.adb(serial, "shell", "input", "keyevent", "KEYCODE_WAKEUP", adb_path=adb_path)
        qc.adb(serial, "shell", "input", "keyevent", "KEYCODE_HOME", adb_path=adb_path)
        time.sleep(0.5)

    # Cold launches from a force-stopped process.
    for i in range(1, args.cold_runs + 1):
        qc.adb(serial, "shell", "am", "force-stop", APP, adb_path=adb_path)
        time.sleep(0.8)
        rc, out, err = qc.adb(serial, "shell", "am", "start", "-W", "-n", ACTIVITY, timeout=45, adb_path=adb_path)
        parsed = parse_start(out)
        parsed.update({"phase": "cold", "run": i, "rc": rc,
                       "timestamp_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")})
        cold.append(parsed)
        rows.append(parsed)
        time.sleep(1.0)
        wake_home()

    # Warm launches while the process is still cached; Home leaves the app lifecycle foreground.
    for i in range(1, args.warm_runs + 1):
        wake_home()
        rc, out, err = qc.adb(serial, "shell", "am", "start", "-W", "-n", ACTIVITY, timeout=45, adb_path=adb_path)
        parsed = parse_start(out)
        parsed.update({"phase": "warm", "run": i, "rc": rc,
                       "timestamp_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")})
        warm.append(parsed)
        rows.append(parsed)
        time.sleep(0.6)

    # With the app foregrounded, let it settle and capture idle resources and gfx stats.
    qc.adb(serial, "shell", "am", "start", "-W", "-n", ACTIVITY, adb_path=adb_path)
    time.sleep(2.0)
    idle_snapshot = qc.resource_snapshot(serial, adb_path)
    _, gfx_text, _ = qc.adb(serial, "shell", "dumpsys", "gfxinfo", APP, adb_path=adb_path)
    (logs / "gfxinfo-idle.txt").write_text(qc.sanitize(gfx_text, serial), encoding="utf-8")
    gfx = graph_stats(gfx_text)

    # Collect 10 seconds of idle memory/battery samples with the app visible.
    idle_series = []
    series_path = results / "startup-idle-resources.csv"
    fields = ["timestamp_utc", "elapsed_s", "pss_kb", "java_heap_kb", "native_heap_kb",
              "battery_level", "battery_status", "battery_temp_c", "current_now_ua",
              "thermal_status", "thermal_headroom"]
    started = time.monotonic()
    with series_path.open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=fields)
        writer.writeheader()
        for _ in range(5):
            snap = qc.resource_snapshot(serial, adb_path)
            snap["elapsed_s"] = round(time.monotonic() - started, 2)
            writer.writerow({k: ("" if snap.get(k) is None else snap.get(k)) for k in fields})
            f.flush()
            idle_series.append(snap)
            time.sleep(2.0)

    qc.adb(serial, "shell", "input", "keyevent", "KEYCODE_HOME", adb_path=adb_path)

    startup_csv = results / "startup-launches.csv"
    with startup_csv.open("w", encoding="utf-8", newline="") as f:
        fields = ["phase", "run", "status", "launch_state", "total_ms", "wait_ms", "rc", "timestamp_utc"]
        writer = csv.DictWriter(f, fieldnames=fields)
        writer.writeheader()
        for row in rows:
            writer.writerow({k: row.get(k, "") for k in fields})

    summary = {
        "device": serial,
        "cold": {**qc.latency_stats([r["total_ms"] for r in cold if r["total_ms"] >= 0]),
                 "launches": cold},
        "warm": {**qc.latency_stats([r["total_ms"] for r in warm if r["total_ms"] >= 0]),
                 "launches": warm},
        "idle_snapshot": idle_snapshot,
        "idle_series": idle_series,
        "gfxinfo_after_launches": gfx,
        "notes": [
            "Launch times come from `adb shell am start -W` TotalTime.",
            "Idle samples are taken with the app foregrounded; device remains on charger and was not altered.",
        ],
    }
    (results / "performance-summary.json").write_text(json.dumps(summary, indent=2), encoding="utf-8")
    (results / "startup-summary.json").write_text(json.dumps({
        "cold": {k: v for k, v in summary["cold"].items() if k != "launches"},
        "warm": {k: v for k, v in summary["warm"].items() if k != "launches"},
        "gfxinfo_after_launches": gfx,
    }, indent=2), encoding="utf-8")
    print(json.dumps({"cold": {k: v for k, v in summary["cold"].items() if k != "launches"},
                      "warm": {k: v for k, v in summary["warm"].items() if k != "launches"},
                      "idle_snapshot": idle_snapshot, "gfxinfo": gfx}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
