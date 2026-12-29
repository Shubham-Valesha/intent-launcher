#!/usr/bin/env python3
"""ADB-driven UI smoke and lifecycle checks for Intent Launcher."""

from __future__ import annotations

import argparse
import html
import json
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from datetime import datetime, timezone
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import qa_common as qc  # noqa: E402

APP = "com.intentlauncher.app"
ACTIVITY = APP + "/.MainActivity"


def focused_window(serial: str, adb_path: str) -> str:
    _, out, _ = qc.adb(serial, "shell", "dumpsys", "window", adb_path=adb_path)
    match = re.search(r"mCurrentFocus=Window\{[^}]*\s+u0\s+([^\s}]+)", out)
    return match.group(1) if match else ""


def default_home(serial: str, adb_path: str) -> str:
    _, out, _ = qc.adb(serial, "shell", "cmd", "package", "resolve-activity", "--brief",
                       "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME",
                       adb_path=adb_path)
    lines = [line.strip() for line in out.splitlines() if line.strip() and not line.strip().startswith("priority=")]
    for line in reversed(lines):
        if "/" in line and not line.startswith("No activity"):
            return line
    return out.strip().replace("\n", " | ")


def dump_ui(serial: str, adb_path: str, host_path: Path) -> tuple[str, list[dict]]:
    remote = "/data/local/tmp/qa-window.xml"
    qc.adb(serial, "shell", "uiautomator", "dump", remote, adb_path=adb_path, timeout=30)
    rc, xml_text, _ = qc.adb(serial, "exec-out", "cat", remote, adb_path=adb_path)
    qc.adb(serial, "shell", "rm", "-f", remote, adb_path=adb_path)
    host_path.write_text(xml_text, encoding="utf-8")
    nodes: list[dict] = []
    try:
        root = ET.fromstring(xml_text)
        for node in root.iter("node"):
            text = html.unescape(node.attrib.get("text", ""))
            desc = html.unescape(node.attrib.get("content-desc", ""))
            if text or desc:
                nodes.append({
                    "text": text, "desc": desc, "class": node.attrib.get("class", ""),
                    "bounds": node.attrib.get("bounds", ""), "clickable": node.attrib.get("clickable", ""),
                })
    except ET.ParseError:
        pass
    return xml_text, nodes


def tap_text(serial: str, nodes: list[dict], text: str, adb_path: str) -> bool:
    for node in nodes:
        if node["text"] == text or node["desc"] == text or text in node["text"]:
            match = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node["bounds"])
            if match:
                x1, y1, x2, y2 = map(int, match.groups())
                qc.adb(serial, "shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2), adb_path=adb_path)
                return True
    return False


def screenshot(serial: str, path: Path, adb_path: str) -> None:
    rc, data, err = qc.adb(serial, "exec-out", "screencap", "-p", binary=True, adb_path=adb_path)
    if rc == 0 and isinstance(data, (bytes, bytearray)) and data.startswith(b"\x89PNG"):
        path.write_bytes(data)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--device", required=True)
    parser.add_argument("--run-dir", type=Path, required=True)
    args = parser.parse_args()

    results = args.run_dir / "results"
    logs = args.run_dir / "logs"
    shots = args.run_dir / "screenshots"
    for d in (results, logs, shots):
        d.mkdir(parents=True, exist_ok=True)
    serial = args.device
    adb_path = qc.find_adb()
    checks: list[dict] = []

    def check(name: str, ok: bool, detail: str = "") -> None:
        checks.append({"check": name, "status": "PASS" if ok else "FAIL", "detail": detail})

    home_before = default_home(serial, adb_path)
    qc.adb(serial, "shell", "input", "keyevent", "KEYCODE_WAKEUP", adb_path=adb_path)
    qc.adb(serial, "shell", "am", "force-stop", APP, adb_path=adb_path)
    time.sleep(0.8)
    _, start_out, _ = qc.adb(serial, "shell", "am", "start", "-W", "-n", ACTIVITY, adb_path=adb_path)
    time.sleep(2.0)
    focus = focused_window(serial, adb_path)
    check("home_activity_launches", "com.intentlauncher.app" in focus, focus)
    screenshot(serial, shots / "ui-home.png", adb_path)
    _, home_nodes = dump_ui(serial, adb_path, logs / "ui-home-dump.xml")
    home_texts = [n["text"] for n in home_nodes if n["text"]]
    home_descs = [n["desc"] for n in home_nodes if n["desc"]]
    check("home_title_visible", any("What's your intention?" in t for t in home_texts), " | ".join(home_texts[:12]))
    check("offline_voice_button_visible", any("Tap to speak" in t and "Offline" in t for t in home_texts), " | ".join(home_texts[:12]))
    check("continue_button_visible", any(t == "Continue" for t in home_texts), "")
    check("settings_entry_visible", any(t == "Settings" for t in home_texts), "")
    check("home_widgets_visible", any("Battery" in d for d in home_descs) and any("days left" in d for d in home_descs), " | ".join(home_descs[:5]))

    # Open Settings and capture the voice/offline surface without toggling anything.
    tapped = tap_text(serial, home_nodes, "Settings", adb_path)
    check("settings_entry_tapped", tapped, "")
    time.sleep(1.5)
    screenshot(serial, shots / "ui-settings.png", adb_path)
    _, settings_nodes = dump_ui(serial, adb_path, logs / "ui-settings-dump.xml")
    settings_texts = [n["text"] for n in settings_nodes if n["text"]]
    settings_all = " | ".join(settings_texts)
    check("settings_screen_opens", "Settings" in settings_all or "Qwen3 0.6B" in settings_all or "VOICE" in settings_all, settings_all[:400])
    # Back from Settings should keep the app visible rather than exiting to another app.
    qc.adb(serial, "shell", "input", "keyevent", "KEYCODE_BACK", adb_path=adb_path)
    time.sleep(1.0)
    focus_after_back_settings = focused_window(serial, adb_path)
    check("back_from_settings_stays_in_launcher", "com.intentlauncher.app" in focus_after_back_settings, focus_after_back_settings)

    # Home returns to the existing default launcher (unchanged).
    qc.adb(serial, "shell", "input", "keyevent", "KEYCODE_HOME", adb_path=adb_path)
    time.sleep(1.2)
    focus_home = focused_window(serial, adb_path)
    home_after = default_home(serial, adb_path)
    check("home_key_returns_to_default_launcher", "com.intentlauncher.app" not in focus_home, focus_home)
    check("default_launcher_resolution_unchanged", home_before == home_after, f"before={home_before} after={home_after}")

    # Relaunch, then Back must not exit the Launcher activity.
    qc.adb(serial, "shell", "am", "start", "-W", "-n", ACTIVITY, adb_path=adb_path)
    time.sleep(1.2)
    qc.adb(serial, "shell", "input", "keyevent", "KEYCODE_BACK", adb_path=adb_path)
    time.sleep(1.0)
    focus_after_back = focused_window(serial, adb_path)
    check("back_from_home_keeps_launcher", "com.intentlauncher.app" in focus_after_back, focus_after_back)
    # Second Back also must not leave Home (Back clears state; Home stays).
    qc.adb(serial, "shell", "input", "keyevent", "KEYCODE_BACK", adb_path=adb_path)
    time.sleep(0.8)
    focus_after_back2 = focused_window(serial, adb_path)
    check("repeated_back_keeps_launcher", "com.intentlauncher.app" in focus_after_back2, focus_after_back2)

    # Explicit HOME-category launch exercises the Home entry point without changing default.
    _, home_intent_out, _ = qc.adb(serial, "shell", "am", "start", "-W", "-a", "android.intent.action.MAIN",
                                   "-c", "android.intent.category.HOME", "-n", ACTIVITY, adb_path=adb_path)
    time.sleep(1.2)
    focus_home_intent = focused_window(serial, adb_path)
    check("home_category_intent_starts_launcher", "com.intentlauncher.app" in focus_home_intent, focus_home_intent)
    _, home_after_intent_nodes = dump_ui(serial, adb_path, logs / "ui-home-intent-dump.xml")
    check("home_intent_resets_to_clean_home", any("What's your intention?" in n["text"] for n in home_after_intent_nodes), "")
    screenshot(serial, shots / "ui-home-intent.png", adb_path)

    qc.adb(serial, "shell", "input", "keyevent", "KEYCODE_HOME", adb_path=adb_path)
    time.sleep(1.0)
    final_home = default_home(serial, adb_path)
    check("default_launcher_final_unchanged", home_before == final_home, f"before={home_before} final={final_home}")

    summary = {
        "timestamp_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "method": "ADB UI automation + uiautomator dumps + screenshots",
        "default_home_before": home_before,
        "default_home_after": home_after,
        "default_home_final": final_home,
        "checks": checks,
        "passed": sum(1 for c in checks if c["status"] == "PASS"),
        "failed": sum(1 for c in checks if c["status"] == "FAIL"),
        "home_texts": home_texts,
        "home_descriptions": home_descs,
        "settings_texts": settings_texts,
    }
    (results / "ui-lifecycle.json").write_text(json.dumps(summary, indent=2, ensure_ascii=False), encoding="utf-8")
    print(json.dumps({k: v for k, v in summary.items() if k not in ("home_texts", "home_descriptions", "settings_texts")}, indent=2, ensure_ascii=False))
    return 0 if summary["failed"] == 0 else 2


if __name__ == "__main__":
    raise SystemExit(main())
