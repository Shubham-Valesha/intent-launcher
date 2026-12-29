"""Shared helpers for the Intent Launcher advanced QA scripts."""

from __future__ import annotations

import csv
import os
import re
import shutil
import subprocess
import threading
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any


def find_adb() -> str:
    explicit = os.environ.get("ADB")
    if explicit and Path(explicit).is_file():
        return explicit
    found = shutil.which("adb")
    if found:
        return found
    roots = [os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT")]
    for root in roots:
        if root:
            for rel in ("platform-tools/adb.exe", "platform-tools/adb"):
                candidate = Path(root) / rel
                if candidate.is_file():
                    return str(candidate)
    raise FileNotFoundError("adb not found; set ADB or ANDROID_HOME, or add platform-tools to PATH")


def find_ffmpeg() -> str:
    explicit = os.environ.get("FFMPEG")
    if explicit and Path(explicit).is_file():
        return explicit
    found = shutil.which("ffmpeg")
    if found:
        return found
    fallback = Path.home() / "tools" / "scratch" / "bin" / "ffmpeg.exe"
    if fallback.is_file():
        return str(fallback)
    raise FileNotFoundError("ffmpeg not found; set FFMPEG or add ffmpeg to PATH")


def _adb_raw(serial: str, *args: str, timeout: int = 90, binary: bool = False,
             adb_path: str | None = None) -> tuple[int, str | bytes, str]:
    cmd = [adb_path or find_adb(), "-s", serial, *args]
    proc = subprocess.run(cmd, capture_output=True, timeout=timeout)
    if binary:
        return proc.returncode, proc.stdout, proc.stderr.decode("utf-8", "replace")
    return (proc.returncode, proc.stdout.decode("utf-8", "replace"),
            proc.stderr.decode("utf-8", "replace"))


def _restart_adb_server() -> None:
    subprocess.run([find_adb(), "kill-server"], capture_output=True, timeout=15)
    subprocess.run([find_adb(), "start-server"], capture_output=True, timeout=30)


def adb(serial: str, *args: str, timeout: int = 90, binary: bool = False,
        adb_path: str | None = None, retries: int = 2) -> tuple[int, str | bytes, str]:
    rc, out, err = _adb_raw(serial, *args, timeout=timeout, binary=binary, adb_path=adb_path)
    if rc == 0:
        return rc, out, err
    combined = (err if isinstance(err, str) else err.decode("utf-8", "replace")) + \
               (out if isinstance(out, str) else out.decode("utf-8", "replace"))
    if "daemon not running" not in combined and "could not read" not in combined:
        return rc, out, err
    # Adb daemon may have died mid-campaign; restart once and retry.
    for _ in range(retries):
        _restart_adb_server()
        rc, out, err = _adb_raw(serial, *args, timeout=timeout, binary=binary, adb_path=adb_path)
        if rc == 0:
            return rc, out, err
        time.sleep(2.0)
    return rc, out, err


def sanitize(text: str, serial: str | None = None) -> str:
    if serial:
        text = text.replace(serial, "<DEVICE>")
    user = Path.home()
    for variant in (str(user), str(user).replace("\\", "/")):
        text = text.replace(variant, "<USERPROFILE>")
    text = text.replace(user.name, "<USER>")
    return text


def parse_int(pattern: str, text: str, default: int | None = None) -> int | None:
    match = re.search(pattern, text, re.IGNORECASE | re.MULTILINE)
    return int(match.group(1)) if match else default


def parse_float(pattern: str, text: str, default: float | None = None) -> float | None:
    match = re.search(pattern, text, re.IGNORECASE | re.MULTILINE)
    return float(match.group(1)) if match else default


def resource_snapshot(serial: str, adb_path: str | None = None) -> dict[str, Any]:
    rc_pid, pid_out, _ = adb(serial, "shell", "pidof", "com.intentlauncher.app", adb_path=adb_path)
    pid = parse_int(r"(\d+)", pid_out.strip()) if rc_pid == 0 else None
    _, meminfo, _ = adb(serial, "shell", "dumpsys", "meminfo", "com.intentlauncher.app", adb_path=adb_path)
    pss = parse_int(r"TOTAL PSS:\s+(\d+)", meminfo) or parse_int(r"^\s*TOTAL\s+(\d+)", meminfo)
    java_heap = parse_int(r"Java Heap:\s+(\d+)", meminfo)
    native_heap = parse_int(r"Native Heap:\s+(\d+)", meminfo)
    _, batt, _ = adb(serial, "shell", "dumpsys", "battery", adb_path=adb_path)
    level = parse_int(r"level:\s*(\d+)", batt)
    status = parse_int(r"status:\s*(\d+)", batt)
    temp = parse_float(r"temperature:\s*(\d+)", batt)
    if temp is not None:
        temp = temp / 10.0
    current = parse_int(r"CURRENT_NOW:\s*\[?(-?\d+)", batt)
    if current is None:
        current = parse_int(r"current now:\s*(-?\d+)", batt)
    _, thermal, _ = adb(serial, "shell", "dumpsys", "thermalservice", adb_path=adb_path)
    thermal_status = parse_int(r"Thermal Status:\s*(\d+)", thermal)
    if thermal_status is None:
        thermal_status = parse_int(r"mStatus\s*[=:]\s*(\d+)", thermal)
    headroom = parse_float(r"Thermal Headroom:\s*([0-9.]+)", thermal)
    return {
        "timestamp_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "pid": pid, "pss_kb": pss, "java_heap_kb": java_heap, "native_heap_kb": native_heap,
        "battery_level": level, "battery_status": status, "battery_temp_c": temp,
        "current_now_ua": current, "thermal_status": thermal_status, "thermal_headroom": headroom,
    }


class ResourceSampler(threading.Thread):
    """Poll meminfo/battery/thermal in the background while a benchmark runs."""

    fields = [
        "timestamp_utc", "elapsed_s", "pid", "pss_kb", "java_heap_kb", "native_heap_kb",
        "battery_level", "battery_status", "battery_temp_c", "current_now_ua",
        "thermal_status", "thermal_headroom",
    ]

    def __init__(self, serial: str, csv_path: Path, interval: float = 5.0, adb_path: str | None = None):
        super().__init__(daemon=True)
        self.serial = serial
        self.csv_path = csv_path
        self.interval = interval
        self.adb_path = adb_path
        self.stop_event = threading.Event()
        self.started = time.monotonic()
        self.samples: list[dict[str, Any]] = []

    def run(self) -> None:
        self.csv_path.parent.mkdir(parents=True, exist_ok=True)
        with self.csv_path.open("w", encoding="utf-8", newline="") as f:
            writer = csv.DictWriter(f, fieldnames=self.fields)
            writer.writeheader()
            f.flush()
            while not self.stop_event.is_set():
                snap = resource_snapshot(self.serial, self.adb_path)
                snap["elapsed_s"] = round(time.monotonic() - self.started, 2)
                self.samples.append(snap)
                writer.writerow({k: ("" if snap.get(k) is None else snap.get(k)) for k in self.fields})
                f.flush()
                self.stop_event.wait(self.interval)

    def stop(self) -> None:
        self.stop_event.set()
        self.join(timeout=max(10.0, self.interval + 5.0))


def parse_agent_command(value: str | None) -> dict[str, Any] | None:
    if not value or value == "null":
        return None
    text = value.strip()
    match = re.match(r"^(\w+)\((.*)\)$", text, re.DOTALL)
    if not match:
        return {"kind": "unparsed", "raw": text}
    kind, inner = match.group(1), match.group(2)
    if kind == "Panel" and inner.startswith("name="):
        return {"kind": "panel", "name": inner[len("name="):]}
    if kind == "Launcher" and inner.startswith("query="):
        return {"kind": "launcher", "query": inner[len("query="):]}
    if kind == "Change":
        found = re.match(r"^setting=([^,]+),\s*value=(-?\d+)$", inner)
        if found:
            return {"kind": "change", "setting": found.group(1), "value": int(found.group(2))}
    return {"kind": "unparsed", "raw": text}


def agent_command_matches(value: str | None, expected: dict[str, Any]) -> bool:
    exp_kind = expected.get("kind")
    if exp_kind == "null":
        return value in (None, "", "null")
    parsed = parse_agent_command(value)
    if not parsed or parsed.get("kind") != exp_kind:
        return False
    if exp_kind == "panel":
        return parsed.get("name") == expected.get("name")
    if exp_kind == "change":
        return parsed.get("setting") == expected.get("setting") and parsed.get("value") == expected.get("value")
    if exp_kind == "launcher":
        query = parsed.get("query", "")
        regex = expected.get("regex")
        if regex and not re.search(regex, query, re.IGNORECASE):
            return False
        for term in expected.get("contains", []):
            if term.lower() not in query.lower():
                return False
        return bool(query)
    return False


def norm_words(text: str) -> str:
    text = (text or "").lower().replace("’", "'")
    text = text.replace("'", "")
    return re.sub(r"[^a-z0-9]+", " ", text).strip()


_UNITS = [
    "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
    "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen",
    "seventeen", "eighteen", "nineteen",
]
_TENS = ["", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"]


def int_to_words(n: int) -> str:
    if n < 20:
        return _UNITS[n]
    if n < 100:
        tens, rem = divmod(n, 10)
        return _TENS[tens] + ((" " + _UNITS[rem]) if rem else "")
    if n == 100:
        return "one hundred"
    return str(n)


def term_present(term: str, text: str) -> bool:
    low = (text or "").lower()
    if term.isdigit():
        number = int(term)
        if term in low:
            return True
        words = int_to_words(number)
        if words and re.search(r"\b" + re.escape(words) + r"\b", low):
            return True
        return False
    return norm_words(term) in norm_words(low)


def message_matches(row: dict[str, Any], expected: dict[str, Any]) -> bool:
    message = row.get("message")
    if not message:
        return False
    return (
        norm_words(message.get("recipient", "")) == norm_words(expected.get("recipient", ""))
        and message.get("app", "") == expected.get("app", "")
        and norm_words(message.get("body", "")) == norm_words(expected.get("body", ""))
    )


def voice_expected_agent(expected: dict[str, Any]) -> dict[str, Any]:
    if expected["kind"] == "panel":
        return {"kind": "panel", "name": expected["panel"]}
    if expected["kind"] == "change":
        return {"kind": "change", "setting": expected["setting"], "value": expected["value"]}
    return {}


def evaluate_voice(row: dict[str, Any], expected: dict[str, Any]) -> tuple[bool, str]:
    kind = expected["kind"]
    if row.get("wake"):
        return bool(row.get("wakeDetected")), "wake phrase endpoint"
    if kind == "wake":
        return bool(row.get("wakeDetected")), "wake phrase endpoint"
    if kind == "message":
        ok = bool(row.get("messageValid")) and message_matches(row, expected)
        return ok, "recipient/app/body exact after normalization" if ok else "message mismatch"
    if kind == "message_reject":
        ok = not bool(row.get("messageValid"))
        return ok, "no valid draft parsed" if ok else "invalid/ambiguous message parsed as valid"
    if kind in ("panel", "change"):
        ok = agent_command_matches(row.get("fallback"), voice_expected_agent(expected))
        return ok, "deterministic fallback command exact" if ok else f"fallback={row.get('fallback')}"
    combined = (row.get("intentText") or "") + " " + (row.get("refined") or "")
    if kind == "open_app":
        ok = row.get("intentKind") == "OpenApplication" and term_present(expected["app"], combined)
        return ok, "OpenApplication contains app" if ok else f"intent={row.get('intentKind')} text={row.get('intentText')}"
    if kind == "web_search":
        ok = row.get("intentKind") == "WebSearch" and all(term_present(t, combined) for t in expected.get("terms", []))
        return ok, "WebSearch contains expected terms" if ok else f"intent={row.get('intentKind')} text={row.get('intentText')}"
    if kind == "calculate":
        ok = row.get("intentKind") == "Calculate"
        return ok, "Calculate intent" if ok else f"intent={row.get('intentKind')} text={row.get('intentText')}"
    if kind == "intent":
        ok = row.get("intentKind") == expected.get("intent") and all(
            term_present(t, combined) for t in expected.get("terms", []))
        return ok, f"{expected.get('intent')} with expected terms" if ok else f"intent={row.get('intentKind')} text={row.get('intentText')}"
    if kind == "reject":
        ok = row.get("fallback") in (None, "", "null") and not bool(row.get("messageValid"))
        return ok, "no fallback action and no valid message" if ok else f"fallback={row.get('fallback')}"
    return False, f"unknown expected kind {kind}"


def evaluate_text(row: dict[str, Any], expected: dict[str, Any]) -> tuple[bool, str]:
    kind = expected["kind"]
    if kind == "wake":
        return False, "text pipeline cannot exercise wake audio"
    if kind == "message":
        ok = message_matches(row, expected) and row.get("validator") == "Valid"
        return ok, "message parsed and valid" if ok else "message mismatch"
    if kind == "message_reject":
        ok = row.get("validator") == "Invalid" and not row.get("message")
        # An invalid MessageParser result is represented by recipient=""; that is also a rejection.
        if not ok and row.get("validator") == "Invalid" and row.get("message"):
            ok = not str(row["message"].get("recipient", "")).strip()
        return ok, "message rejected by validator" if ok else "message accepted or not rejected"
    if kind in ("panel", "change"):
        ok = agent_command_matches(row.get("fallback"), voice_expected_agent(expected))
        return ok, "local fallback command exact" if ok else f"fallback={row.get('fallback')}"
    combined = (row.get("intentText") or "") + " " + (row.get("text") or "")
    if kind == "open_app":
        ok = row.get("intentKind") == "OpenApplication" and term_present(expected["app"], combined)
        return ok, "OpenApplication contains app" if ok else f"intent={row.get('intentKind')} text={row.get('intentText')}"
    if kind == "web_search":
        ok = row.get("intentKind") == "WebSearch" and all(term_present(t, combined) for t in expected.get("terms", []))
        return ok, "WebSearch contains expected terms" if ok else f"intent={row.get('intentKind')} text={row.get('intentText')}"
    if kind == "calculate":
        ok = row.get("intentKind") == "Calculate"
        return ok, "Calculate intent" if ok else f"intent={row.get('intentKind')} text={row.get('intentText')}"
    if kind == "intent":
        ok = row.get("intentKind") == expected.get("intent") and all(
            term_present(t, combined) for t in expected.get("terms", []))
        return ok, f"{expected.get('intent')} with expected terms" if ok else f"intent={row.get('intentKind')} text={row.get('intentText')}"
    if kind == "reject":
        ok = (row.get("validator") == "Invalid" and row.get("fallback") in (None, "", "null")
              and not (row.get("message") and str(row["message"].get("recipient", "")).strip()))
        return ok, "rejected by parser/validator without fallback" if ok else f"validator={row.get('validator')} fallback={row.get('fallback')}"
    return False, f"unknown expected kind {kind}"


def percentile(values: list[float], pct: float) -> float | None:
    if not values:
        return None
    ordered = sorted(float(v) for v in values)
    if len(ordered) == 1:
        return round(ordered[0], 2)
    k = (len(ordered) - 1) * pct
    f = int(k)
    c = min(f + 1, len(ordered) - 1)
    return round(ordered[f] + (ordered[c] - ordered[f]) * (k - f), 2)


def latency_stats(values: list[float]) -> dict[str, Any]:
    if not values:
        return {"count": 0}
    import statistics
    ordered = sorted(float(v) for v in values)
    return {
        "count": len(ordered),
        "min": round(ordered[0], 2),
        "mean": round(statistics.mean(ordered), 2),
        "median": round(statistics.median(ordered), 2),
        "p90": percentile(ordered, 0.90),
        "p95": percentile(ordered, 0.95),
        "p99": percentile(ordered, 0.99),
        "max": round(ordered[-1], 2),
    }
