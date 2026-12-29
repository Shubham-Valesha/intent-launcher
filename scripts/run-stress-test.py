#!/usr/bin/env python3
"""Launch/Home/relaunch soak for Intent Launcher using only ADB UI actions.

No typing, external intents, messages, permission changes, or settings changes
are performed. The default launcher is left untouched: pressing Home returns
to whatever Home app the device already uses, and the next cycle reopens the
Intent Launcher activity explicitly.
"""

from __future__ import annotations

import argparse
import csv
import json
import re
import statistics
import subprocess
import time
from datetime import datetime, timezone
from pathlib import Path


def _adb_raw(serial: str, *args: str, timeout: int = 30) -> tuple[int, str, str]:
    cmd = ["adb", "-s", serial, *args]
    proc = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=timeout)
    return proc.returncode, proc.stdout, proc.stderr


def _restart_adb_server() -> None:
    subprocess.run(["adb", "kill-server"], capture_output=True, timeout=15)
    subprocess.run(["adb", "start-server"], capture_output=True, timeout=30)


def adb(serial: str, *args: str, timeout: int = 30, retries: int = 2) -> tuple[int, str, str]:
    rc, out, err = _adb_raw(serial, *args, timeout=timeout)
    if rc == 0 and "daemon not running" not in out + err:
        return rc, out, err
    # Adb daemon may have died mid-soak (observed: all subsequent calls fail fast).
    # Restart it once and retry, rather than aborting the whole soak.
    for _ in range(retries):
        _restart_adb_server()
        rc, out, err = _adb_raw(serial, *args, timeout=timeout)
        if rc == 0:
            return rc, out, err
        time.sleep(2.0)
    return rc, out, err


def parse_int(pattern: str, text: str, default: int | None = None) -> int | None:
    match = re.search(pattern, text, re.IGNORECASE | re.MULTILINE)
    return int(match.group(1)) if match else default


def parse_float(pattern: str, text: str, default: float | None = None) -> float | None:
    match = re.search(pattern, text, re.IGNORECASE | re.MULTILINE)
    return float(match.group(1)) if match else default


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--device", required=True)
    parser.add_argument("--run-dir", type=Path, required=True)
    parser.add_argument("--duration-minutes", type=float, default=30.0)
    parser.add_argument("--pause-seconds", type=float, default=1.5)
    parser.add_argument("--resource-every", type=int, default=4)
    args = parser.parse_args()

    results = args.run_dir / "results"
    results.mkdir(parents=True, exist_ok=True)
    cycles_path = results / "stress-cycles.csv"
    series_path = results / "stress-timeseries.csv"
    summary_path = results / "stress-summary.json"
    crashes_path = results / "stress-crash.log"

    started_epoch = time.time()
    deadline = time.monotonic() + max(1.0, args.duration_minutes * 60.0)
    _, start_crash, _ = adb(args.device, "logcat", "-d", "-b", "crash", "-v", "epoch")
    initial_crash_lines = set(start_crash.splitlines())

    cycle_fields = [
        "cycle", "elapsed_s", "timestamp_utc", "launch_status", "launch_state", "launch_total_ms",
        "launch_wait_ms", "pid", "app_present", "pss_kb", "java_heap_kb", "native_heap_kb",
        "home_rc",
    ]
    series_fields = [
        "cycle", "elapsed_s", "timestamp_utc", "pss_kb", "battery_level", "battery_status",
        "battery_temp_c", "current_now_ua", "thermal_status", "thermal_headroom",
    ]

    launches: list[dict] = []
    samples: list[dict] = []
    failures: list[str] = []
    cycle = 0
    with cycles_path.open("w", encoding="utf-8", newline="") as cf, series_path.open("w", encoding="utf-8", newline="") as sf:
        cw = csv.DictWriter(cf, fieldnames=cycle_fields)
        sw = csv.DictWriter(sf, fieldnames=series_fields)
        cw.writeheader()
        sw.writeheader()
        cf.flush()
        sf.flush()
        while time.monotonic() < deadline:
            cycle += 1
            elapsed = round(time.time() - started_epoch, 2)
            now_utc = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
            failures_before = len(failures)

            # Wake the display without changing lock/settings, then open the app.
            adb(args.device, "shell", "input", "keyevent", "KEYCODE_WAKEUP")
            rc, out, err = adb(args.device, "shell", "am", "start", "-W", "-n",
                               "com.intentlauncher.app/.MainActivity", timeout=45)
            launch_status = re.search(r"Status:\s*(\S+)", out)
            launch_state = re.search(r"LaunchState:\s*(\S+)", out)
            total_ms = parse_int(r"TotalTime:\s*(\d+)", out)
            wait_ms = parse_int(r"WaitTime:\s*(\d+)", out)
            if rc != 0 or "Status: ok" not in out:
                failures.append(f"cycle {cycle}: am start failed rc={rc} err={err.strip()[:120]}")
            if total_ms is None:
                failures.append(f"cycle {cycle}: missing TotalTime")
            time.sleep(args.pause_seconds)

            _, pid_out, _ = adb(args.device, "shell", "pidof", "com.intentlauncher.app")
            pid = parse_int(r"(\d+)", pid_out.strip())
            _, meminfo, _ = adb(args.device, "shell", "dumpsys", "meminfo", "com.intentlauncher.app")
            pss = parse_int(r"TOTAL PSS:\s+(\d+)", meminfo) or parse_int(r"^\s*TOTAL\s+(\d+)", meminfo)
            java_heap = parse_int(r"Java Heap:\s+(\d+)", meminfo)
            native_heap = parse_int(r"Native Heap:\s+(\d+)", meminfo)
            if pid is None or pss is None:
                failures.append(f"cycle {cycle}: no live process/meminfo after launch (pid={pid}, pss={pss})")

            # Capture resource state before leaving Home; this keeps the measurement tied to the app launch.
            if cycle == 1 or cycle % max(1, args.resource_every) == 0:
                _, batt, _ = adb(args.device, "shell", "dumpsys", "battery")
                _, thermal, _ = adb(args.device, "shell", "dumpsys", "thermalservice")
                level = parse_int(r"level:\s*(\d+)", batt)
                status = parse_int(r"status:\s*(\d+)", batt)
                temp = parse_float(r"temperature:\s*(\d+)", batt)
                if temp is not None:
                    temp = temp / 10.0
                current = parse_int(r"CURRENT_NOW:\s*\[?(-?\d+)", batt)
                if current is None:
                    current = parse_int(r"current now:\s*(-?\d+)", batt)
                thermal_status = parse_int(r"Thermal Status:\s*(\d+)", thermal)
                if thermal_status is None:
                    thermal_status = parse_int(r"mStatus\s*[=:]\s*(\d+)", thermal)
                headroom = parse_float(r"Thermal Headroom:\s*([0-9.]+)", thermal)
                # Some builds report headroom as a ratio; leave raw value and report it as provided.
                sw.writerow({
                    "cycle": cycle, "elapsed_s": elapsed, "timestamp_utc": now_utc,
                    "pss_kb": pss or "", "battery_level": level if level is not None else "",
                    "battery_status": status if status is not None else "",
                    "battery_temp_c": temp if temp is not None else "",
                    "current_now_ua": current if current is not None else "",
                    "thermal_status": thermal_status if thermal_status is not None else "",
                    "thermal_headroom": headroom if headroom is not None else "",
                })
                sf.flush()
                samples.append({
                    "cycle": cycle, "elapsed_s": elapsed, "pss_kb": pss,
                    "battery_level": level, "battery_temp_c": temp,
                    "current_now_ua": current, "thermal_status": thermal_status,
                })

            # Press Home to exercise lifecycle release and return to the existing default launcher.
            home_rc, _, home_err = adb(args.device, "shell", "input", "keyevent", "KEYCODE_HOME")
            if home_rc != 0:
                failures.append(f"cycle {cycle}: Home keyevent failed: {home_err.strip()[:100]}")
            row = {
                "cycle": cycle, "elapsed_s": elapsed, "timestamp_utc": now_utc,
                "launch_status": launch_status.group(1) if launch_status else "",
                "launch_state": launch_state.group(1) if launch_state else "",
                "launch_total_ms": total_ms if total_ms is not None else "",
                "launch_wait_ms": wait_ms if wait_ms is not None else "",
                "pid": pid if pid is not None else "",
                "app_present": "true" if pid is not None else "false",
                "pss_kb": pss if pss is not None else "",
                "java_heap_kb": java_heap if java_heap is not None else "",
                "native_heap_kb": native_heap if native_heap is not None else "",
                "home_rc": home_rc,
            }
            cw.writerow(row)
            cf.flush()
            launches.append(row)
            remaining = deadline - time.monotonic()
            if remaining > 0:
                time.sleep(min(args.pause_seconds, remaining))

    _, end_crash, _ = adb(args.device, "logcat", "-d", "-b", "crash", "-v", "epoch")
    new_crash_lines = [line for line in end_crash.splitlines() if line not in initial_crash_lines]
    if new_crash_lines:
        crashes_path.write_text("\n".join(new_crash_lines) + "\n", encoding="utf-8")

    totals = [int(r["launch_total_ms"]) for r in launches if r["launch_total_ms"] != ""]
    pss_values = [int(r["pss_kb"]) for r in launches if r["pss_kb"] != ""]
    totals_sorted = sorted(totals)

    def percentile(values: list[int], pct: float) -> float | None:
        if not values:
            return None
        if len(values) == 1:
            return float(values[0])
        k = (len(values) - 1) * pct
        f = int(k)
        c = min(f + 1, len(values) - 1)
        return round(values[f] + (values[c] - values[f]) * (k - f), 2)

    summary = {
        "device": args.device,
        "started_utc": datetime.fromtimestamp(started_epoch, timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "ended_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "planned_duration_minutes": args.duration_minutes,
        "actual_duration_seconds": round(time.time() - started_epoch, 2),
        "cycles": len(launches),
        "failures": failures,
        "crash_lines_added": len(new_crash_lines),
        "crash_log": str(crashes_path) if new_crash_lines else None,
        "launch_total_ms": {
            "count": len(totals), "min": min(totals) if totals else None,
            "mean": round(statistics.mean(totals), 2) if totals else None,
            "median": round(statistics.median(totals), 2) if totals else None,
            "p95": percentile(totals_sorted, 0.95), "max": max(totals) if totals else None,
        },
        "pss_kb": {
            "count": len(pss_values), "min": min(pss_values) if pss_values else None,
            "mean": round(statistics.mean(pss_values), 2) if pss_values else None,
            "median": round(statistics.median(pss_values), 2) if pss_values else None,
            "p95": percentile(sorted(pss_values), 0.95), "max": max(pss_values) if pss_values else None,
            "first": pss_values[0] if pss_values else None,
            "last": pss_values[-1] if pss_values else None,
        },
        "resource_samples": samples,
        "cycles_csv": str(cycles_path),
        "timeseries_csv": str(series_path),
    }
    summary_path.write_text(json.dumps(summary, indent=2), encoding="utf-8")
    print(json.dumps({k: v for k, v in summary.items() if k != "resource_samples"}, indent=2))
    return 0 if not failures and not new_crash_lines else 2


if __name__ == "__main__":
    raise SystemExit(main())
