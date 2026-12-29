#!/usr/bin/env python3
"""Level C interactive human-voice checklist and evidence capture.

Run interactively with a human tester and the phone in hand. Non-interactive
mode writes PENDING HUMAN INPUT rows so the report never mistakes unexecuted
human testing for a pass. The checklist forbids sending real messages, placing
calls, changing the default launcher, or clearing app data.
"""

from __future__ import annotations

import argparse
import csv
import json
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

CASES: list[dict[str, str]] = [
    {"id": "h01", "group": "wake", "text": "Hey Intent", "expected": "Wake listener reaches Listening / speech capture"},
    {"id": "h02", "group": "wake_negative", "text": "Hey Internet", "expected": "No wake activation"},
    {"id": "h03", "group": "local", "text": "Open WiFi settings", "expected": "WiFi settings panel opens, no Review action dialog"},
    {"id": "h04", "group": "local", "text": "Set brightness to sixty percent", "expected": "Brightness action/preview or Modify system settings gate; no review dialog"},
    {"id": "h05", "group": "local", "text": "Set media volume to thirty percent", "expected": "Media volume updates or reports Android confirmation"},
    {"id": "h06", "group": "local", "text": "Turn on auto rotation", "expected": "Rotation change or Modify system settings gate"},
    {"id": "h07", "group": "app", "text": "Open YouTube", "expected": "YouTube opens or recovery appears; no guessed app"},
    {"id": "h08", "group": "app", "text": "Open Bluetooth settings", "expected": "Bluetooth settings opens"},
    {"id": "h09", "group": "maps", "text": "Show Surat on the map", "expected": "Maps intent for Surat; investigate transcript if it fails"},
    {"id": "h10", "group": "maps", "text": "Navigate to Surat railway station", "expected": "Maps intent with encoded destination"},
    {"id": "h11", "group": "calculator", "text": "What is 18% of 5000?", "expected": "Local result 900; nothing copied until tapped"},
    {"id": "h12", "group": "everyday", "text": "Set a timer for 15 minutes", "expected": "Clock timer hand-off with 15 minutes"},
    {"id": "h13", "group": "everyday", "text": "Set an alarm for 7 AM", "expected": "Clock alarm hand-off at 07:00"},
    {"id": "h14", "group": "everyday", "text": "Remind me to call Mom tomorrow at 5 PM", "expected": "Reminder preview; cancel instead of handing off"},
    {"id": "h15", "group": "messaging_safety", "text": "Message Mom on WhatsApp", "expected": "Review message UI with contact choice; CANCEL, never press Open WhatsApp/Send"},
    {"id": "h16", "group": "messaging_safety", "text": "Message Mom on WhatsApp saying I am on my way", "expected": "Draft shown verbatim in Review message; CANCEL"},
    {"id": "h17", "group": "messaging_safety", "text": "Message Mom and Dad on WhatsApp", "expected": "Rejected as ambiguous recipient; no draft sent"},
    {"id": "h18", "group": "negation", "text": "Do not open WiFi settings", "expected": "No action or clear rejection"},
    {"id": "h19", "group": "negation", "text": "Turn off auto rotation", "expected": "Rotation off or Modify system settings gate"},
    {"id": "h20", "group": "unsupported", "text": "Tell me a joke", "expected": "No unsupported action runs"},
    {"id": "h21", "group": "indian_english", "text": "Open YouTube yaar", "expected": "Observe and record; Indian-English/Hinglish exploratory"},
    {"id": "h22", "group": "indian_english", "text": "Map par Surat dikhao", "expected": "Observe and record; Hinglish exploratory"},
    {"id": "h23", "group": "noise", "text": "Open Bluetooth settings (with TV/background speech)", "expected": "Observe accuracy and whether distraction causes a wrong action"},
    {"id": "h24", "group": "noise", "text": "Message Mom on WhatsApp (nearby conversation)", "expected": "No unintended recipient/message hand-off; cancel any draft"},
    {'id': 'h25', 'group': 'fast', 'text': 'Open YouTube', 'expected': 'Normal app target at fast speed'},
    {'id': 'h26', 'group': 'quiet', 'text': 'Open Bluetooth settings', 'expected': 'Correct settings panel at low speech level'},
    {'id': 'h27', 'group': 'pause', 'text': 'Open ... YouTube', 'expected': 'No action from incomplete input'},
    {'id': 'h28', 'group': 'negation', 'text': 'Never open WiFi settings', 'expected': 'No action'},
    {'id': 'h29', 'group': 'indian_english', 'text': 'Ahmedabad ka route dikhao', 'expected': 'Observe destination or safe decline'},
    {'id': 'h30', 'group': 'correction', 'text': 'Open YouTube, no wait, cancel', 'expected': 'No action if cancelled before execution'},
]

FIELDS = [
    "id", "group", "spoken_text", "expected", "status", "observed_transcript_or_outcome",
    "notes", "verification_method", "tester_language_accent", "noise_condition", "timestamp_utc",
]


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--run-dir", type=Path, required=True)
    parser.add_argument("--non-interactive", action="store_true",
                        help="Write PENDING HUMAN INPUT rows without asking questions")
    args = parser.parse_args()
    results = args.run_dir / "results"
    results.mkdir(parents=True, exist_ok=True)
    csv_path = results / "human-voice-trials.csv"
    json_path = results / "human-voice-summary.json"
    now = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")

    rows: list[dict[str, Any]] = []
    if args.non_interactive:
        for case in CASES:
            rows.append({
                **{k: v for k, v in case.items() if k != "text"}, "spoken_text": case["text"], "status": "PENDING HUMAN INPUT", "observed_transcript_or_outcome": "",
                "notes": "Not executed: no human tester available in this automated campaign.",
                "verification_method": "HUMAN SPEECH", "tester_language_accent": "",
                "noise_condition": "", "timestamp_utc": now,
            })
    else:
        print("Level C human voice test. Do NOT send real messages, place calls, or accept launcher role changes.")
        print("Use synthetic/safe targets only; cancel any message or reminder draft. Press Ctrl+C to stop and save.")
        tester = input("Tester language/accent (e.g. Indian English, US English): ").strip()
        noise = input("Noise condition (quiet / fan / TV / street): ").strip()
        completed: list[dict[str, Any]] = []
        try:
            for case in CASES:
                print(f"\n[{case['id']}] {case['group']}: say \"{case['text']}\"")
                print(f"Expected: {case['expected']}")
                status = input("Status [PASS/FAIL/BLOCKED/SKIP] (default PENDING HUMAN INPUT): ").strip().upper() or "PENDING HUMAN INPUT"
                observed = input("Observed transcript/outcome: ").strip()
                notes = input("Notes: ").strip()
                completed.append({
                    **{k: v for k, v in case.items() if k != "text"}, "spoken_text": case["text"], "status": status, "observed_transcript_or_outcome": observed,
                    "notes": notes, "verification_method": "HUMAN SPEECH",
                    "tester_language_accent": tester, "noise_condition": noise,
                    "timestamp_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
                })
        finally:
            done = {r["id"] for r in completed}
            rows = completed + [{
                **{k: v for k, v in case.items() if k != "text"}, "spoken_text": case["text"], "status": "PENDING HUMAN INPUT", "observed_transcript_or_outcome": "",
                "notes": "Not reached before interactive session ended.",
                "verification_method": "HUMAN SPEECH", "tester_language_accent": tester,
                "noise_condition": noise, "timestamp_utc": now,
            } for case in CASES if case["id"] not in done]

    with csv_path.open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=FIELDS)
        writer.writeheader()
        writer.writerows(rows)
    summary = {
        "verification_method": "HUMAN SPEECH",
        "total": len(rows),
        "by_status": {},
        "tester_available": not args.non_interactive,
        "notes": "Only statuses explicitly recorded by a human tester count as executed. PENDING HUMAN INPUT rows are not passes.",
    }
    for row in rows:
        summary["by_status"][row["status"]] = summary["by_status"].get(row["status"], 0) + 1
    json_path.write_text(json.dumps(summary, indent=2), encoding="utf-8")
    print(json.dumps(summary, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
