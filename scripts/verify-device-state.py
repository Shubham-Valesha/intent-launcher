#!/usr/bin/env python3
"""Capture a read-only device/app/model state snapshot for QA evidence."""

from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

sys.path.insert(0, str(Path(__file__).resolve().parent))
import qa_common as qc  # noqa: E402

APP = "com.intentlauncher.app"


def sha256_cmd(serial: str, adb_path: str, rel: str) -> dict[str, Any]:
    rc, out, err = qc.adb(serial, "shell", "run-as", APP, "sha256sum", rel, adb_path=adb_path)
    if rc != 0:
        return {"path": rel, "exists": False, "error": (err or out).strip()[:200]}
    parts = out.strip().split()
    return {"path": rel, "exists": True, "sha256": parts[0] if parts else "", "bytes": None}


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--device", required=True)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--label", default="")
    args = parser.parse_args()
    serial = args.device
    adb_path = qc.find_adb()

    def shell(*a: str) -> str:
        _, out, _ = qc.adb(serial, "shell", *a, adb_path=adb_path)
        return out

    props = {k: shell("getprop", k).strip() for k in (
        "ro.product.manufacturer", "ro.product.model", "ro.product.device", "ro.build.version.release",
        "ro.build.version.sdk", "ro.build.version.security_patch", "ro.build.fingerprint",
        "ro.debuggable", "ro.boot.verifiedbootstate",
    )}
    package_text = shell("dumpsys", "package", APP)
    version_name = (re.search(r"versionName=(\S+)", package_text) or [None, ""])[1]
    version_code = (re.search(r"versionCode=(\d+)", package_text) or [None, ""])[1]
    apk_path = (re.search(r"codePath=(\S+)", package_text) or [None, ""])[1]
    apk_path = next((x[8:] for x in shell("pm", "path", APP).splitlines() if x.endswith("/base.apk")), apk_path)
    first_install = (re.search(r"firstInstallTime=([^\n]+)", package_text) or [None, ""])[1].strip()
    last_update = (re.search(r"lastUpdateTime=([^\n]+)", package_text) or [None, ""])[1].strip()
    permissions: dict[str, str] = {}
    for perm in ("android.permission.RECORD_AUDIO", "android.permission.READ_CONTACTS",
                 "android.permission.WRITE_SETTINGS", "android.permission.POST_NOTIFICATIONS",
                 "android.permission.INTERNET", "android.permission.SET_ALARM",
                 "android.permission.MODIFY_AUDIO_SETTINGS"):
        m = re.search(re.escape(perm) + r": granted=(true|false)", package_text)
        permissions[perm] = m.group(1) if m else "not_declared_or_unknown"
    # `dumpsys package` prints certificate hashes/digests in the signingDetails block on modern Android.
    sign_block = "\n".join(line for line in package_text.splitlines() if re.search(
        r"signatures|Signing|apkContentsSigners|pastSigningCertificates|SHA256|digest|public key|sequence", line, re.I))
    sign_sha256 = sorted(set(re.findall(r"(?i)sha256[:= ]+\[?([0-9a-f: ]{16,})", sign_block)))

    launcher_text = shell("cmd", "package", "resolve-activity", "--brief", "-a", "android.intent.action.MAIN",
                          "-c", "android.intent.category.HOME")
    launcher = ""
    for line in reversed([ln.strip() for ln in launcher_text.splitlines() if ln.strip()]):
        if "/" in line and not line.startswith("priority=") and not line.startswith("No activity"):
            launcher = line
            break
    alternates = shell("cmd", "package", "query-activities", "-a", "android.intent.action.MAIN",
                       "-c", "android.intent.category.HOME")
    alternates = sorted(set(re.findall(r"([A-Za-z0-9_.]+/[A-Za-z0-9_.$]+)", alternates)))
    home_mode = shell("cmd", "role", "get-role-holders", "android.app.role.HOME")
    battery = shell("dumpsys", "battery")
    storage = shell("df", "-h", "/data")
    meminfo = shell("cat", "/proc/meminfo")
    mem_total = (re.search(r"MemTotal:\s+(\d+)", meminfo) or [None, ""])[1]
    mem_available = (re.search(r"MemAvailable:\s+(\d+)", meminfo) or [None, ""])[1]
    swap_total = (re.search(r"SwapTotal:\s+(\d+)", meminfo) or [None, ""])[1]
    apk_hash = ""
    rc_apk, pulled, _ = qc.adb(serial, "exec-out", "cat", apk_path, binary=True, timeout=120, adb_path=adb_path)
    if rc_apk == 0 and isinstance(pulled, (bytes, bytearray)) and len(pulled) > 1000:
        apk_hash = hashlib.sha256(bytes(pulled)).hexdigest()

    models = [
        sha256_cmd(serial, adb_path, "no_backup/mobile-actions.litertlm"),
        sha256_cmd(serial, adb_path, "no_backup/qwen3-0.6b.litertlm"),
        sha256_cmd(serial, adb_path, "no_backup/vosk-model-small-en-us-0.15/am/final.mdl"),
    ]
    for model in models:
        if model.get("exists"):
            rc_size, size_out, _ = qc.adb(serial, "shell", "run-as", APP, "stat", "-c", "%s",
                                           model["path"], adb_path=adb_path)
            model["bytes"] = int(size_out.strip()) if rc_size == 0 and size_out.strip().isdigit() else None

    voice_pref_sha = sha256_cmd(serial, adb_path, "shared_prefs/voice.xml")
    rc_pref, pref_head, _ = qc.adb(serial, "shell", "run-as", APP, "head", "-c", "512",
                                    "shared_prefs/voice.xml", adb_path=adb_path)
    voice_keys = sorted(set(re.findall(r'name="([^"]+)"', pref_head))) if rc_pref == 0 else []

    snapshot = {
        "label": args.label,
        "timestamp_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "device_serial": serial,
        "device": props,
        "app": {
            "package": APP,
            "version_name": version_name, "version_code": version_code,
            "apk_path": apk_path, "apk_sha256": apk_hash,
            "first_install_time": first_install, "last_update_time": last_update,
            "permissions": permissions, "signing_sha256_lines": sign_sha256[:3],
            "signing_block": sign_block.splitlines()[:12],
        },
        "default_home": {"resolved": launcher, "role_holders": [ln for ln in home_mode.splitlines() if ln.strip()][:5],
                         "home_capable_activities": alternates[:12]},
        "models_prefs_hashes": {"models": models, "voice_prefs": {**voice_pref_sha, "keys": voice_keys}},
        "battery": {
            "level": qc.parse_int(r"level:\s*(\d+)", battery),
            "status": qc.parse_int(r"status:\s*(\d+)", battery),
            "temperature_c": (lambda t: t / 10.0 if t is not None else None)(qc.parse_float(r"temperature:\s*(\d+)", battery)),
            "charging": "AC powered: true" in battery or "USB powered: true" in battery,
        },
        "storage_data": storage.strip(),
        "memory_kb": {"mem_total": int(mem_total) if mem_total else None,
                      "mem_available": int(mem_available) if mem_available else None,
                      "swap_total": int(swap_total) if swap_total else None},
        "notes": [
            "Snapshot is read-only. It does not grant permissions, change launcher role, or modify app data.",
            "Model and preference hashes are computed on-device via sha256sum; voice.xml keys are listed, values omitted.",
        ],
    }
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(snapshot, indent=2), encoding="utf-8")
    print(json.dumps({k: snapshot[k] for k in ("label", "device", "default_home", "models_prefs_hashes", "battery")}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
