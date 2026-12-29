#!/usr/bin/env python3
"""Sanitize device serial and host profile paths inside a QA run directory.

Only text artifacts under <run>/logs and <run>/results are rewritten (UTF-8). Author-written
reports, charts, screenshots and PDFs are left untouched. No network access is used.
"""

from __future__ import annotations

import argparse
from pathlib import Path

TEXT_SUFFIXES = {".log", ".txt", ".json", ".jsonl", ".csv", ".xml", ".tsv"}


def decode(raw: bytes) -> str:
    if raw[:2] in (b"\xff\xfe", b"\xfe\xff"):
        return raw.decode("utf-16", errors="replace")
    if raw[:3] == b"\xef\xbb\xbf":
        return raw[3:].decode("utf-8", errors="replace")
    try:
        return raw.decode("utf-8")
    except UnicodeDecodeError:
        return raw.decode("utf-8", errors="replace")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--run-dir", type=Path, required=True)
    parser.add_argument("--serial", required=True)
    args = parser.parse_args()
    ser = args.serial.strip()
    home = Path.home()
    replacements = []
    if ser:
        replacements.append((ser, "<DEVICE>"))
    for variant in {str(home), str(home).replace("\\", "/")}:
        if variant:
            replacements.append((variant, "<USERPROFILE>"))
    if home.name:
        replacements.append((home.name, "<USER>"))

    changed = 0
    scanned = 0
    for sub in ("logs", "results"):
        root = args.run_dir / sub
        if not root.is_dir():
            continue
        for path in sorted(root.rglob("*")):
            if not path.is_file() or path.suffix.lower() not in TEXT_SUFFIXES:
                continue
            scanned += 1
            raw = path.read_bytes()
            text = decode(raw)
            new = text
            for old, new_value in replacements:
                if old in new:
                    new = new.replace(old, new_value)
            if new != text:
                path.write_text(new, encoding="utf-8")
                changed += 1
    print(f"Scanned {scanned} text artifacts under logs/ and results/; sanitized {changed}.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
