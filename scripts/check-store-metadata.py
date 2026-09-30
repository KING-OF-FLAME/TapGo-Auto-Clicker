#!/usr/bin/env python3
"""Validates Play store metadata lengths and forbidden promotional claims for every fastlane locale."""
import pathlib
import re
import sys

LIMITS = {"title.txt": 30, "short_description.txt": 80, "full_description.txt": 4000}
FORBIDDEN = [r"\bbest\b", r"#\s?1\b", r"\bnumber one\b", r"\btop\b", r"\bfree download\b", r"₹", r"\$\d", r"\bsale\b",
             r"\bdiscount\b", r"\bguarantee", r"\brank"]

root = pathlib.Path(__file__).resolve().parent.parent / "fastlane" / "metadata" / "android"
errors = 0
for locale in sorted(p for p in root.iterdir() if p.is_dir()):
    for name, limit in LIMITS.items():
        f = locale / name
        if not f.exists():
            print(f"{locale.name}/{name}: missing"); errors += 1; continue
        text = f.read_text(encoding="utf-8").rstrip("\n")
        n = len(text)
        status = "OK" if n <= limit else "TOO LONG"
        print(f"{locale.name}/{name}: {n}/{limit} {status}")
        if n > limit:
            errors += 1
        for pat in FORBIDDEN:
            if re.search(pat, text, re.IGNORECASE):
                print(f"  forbidden/promotional pattern {pat!r} in {locale.name}/{name}"); errors += 1
    for cl in (locale / "changelogs").glob("*.txt"):
        n = len(cl.read_text(encoding="utf-8").rstrip("\n"))
        if n > 500:
            print(f"{locale.name}/changelogs/{cl.name}: {n}/500 TOO LONG"); errors += 1
sys.exit(1 if errors else 0)
