#!/usr/bin/env python3
"""Verify owner-supplied authorized direct PS4 PKG URLs.

Input: catalog/authorized-links.txt
Format: game_id|https://host/path/package.pkg
Output: catalog/downloads.txt and catalog/link-validation.tsv
"""
import os
import re
import sys
import urllib.request
import urllib.error
from urllib.parse import urlparse

INPUT = "catalog/authorized-links.txt"
OUTPUT = "catalog/downloads.txt"
REPORT = "catalog/link-validation.tsv"
HEADERS = {"User-Agent": "APEX-STORE-Link-Validator/1.0", "Range": "bytes=0-15"}

def verify(url):
    parsed = urlparse(url)
    if parsed.scheme != "https" or not parsed.hostname:
        return False, "URL must be HTTPS"
    request = urllib.request.Request(url, headers=HEADERS)
    try:
        with urllib.request.urlopen(request, timeout=25) as response:
            magic = response.read(4)
            if magic == b"\\x7fCNT":
                return True, "Direct PS4 PKG header verified"
            return False, "Response is not a raw PS4 PKG (header mismatch)"
    except Exception as exc:
        return False, f"Request failed: {type(exc).__name__}: {exc}"

def main():
    os.makedirs("catalog", exist_ok=True)
    entries = []
    if os.path.exists(INPUT):
        with open(INPUT, encoding="utf-8") as stream:
            for number, raw in enumerate(stream, 1):
                line = raw.strip()
                if not line or line.startswith("#"):
                    continue
                if "|" not in line:
                    print(f"Line {number}: skipped (expected game_id|URL)", file=sys.stderr)
                    continue
                game_id, url = (part.strip() for part in line.split("|", 1))
                if not re.fullmatch(r"[a-zA-Z0-9][a-zA-Z0-9._-]{0,95}", game_id):
                    print(f"Line {number}: skipped (invalid game_id)", file=sys.stderr)
                    continue
                entries.append((game_id, url))
    else:
        open(INPUT, "a", encoding="utf-8").close()

    verified = []
    report = ["game_id\\turl\\tstatus\\tnote"]
    seen = set()
    for game_id, url in entries:
        key = (game_id, url)
        if key in seen:
            continue
        seen.add(key)
        ok, note = verify(url)
        status = "VERIFIED" if ok else "REJECTED"
        report.append("\\t".join((game_id, url.replace("\\t", " "), status, note.replace("\\t", " "))))
        if ok:
            verified.append((game_id, url))
        print(f"{game_id}: {status} — {note}")

    with open(OUTPUT, "w", encoding="utf-8") as stream:
        stream.write("# Direct PS4 PKG URLs verified from catalog/authorized-links.txt\\n")
        for game_id, url in verified:
            stream.write(f"{game_id}|{url}\\n")
    with open(REPORT, "w", encoding="utf-8") as stream:
        stream.write("\\n".join(report) + "\\n")
    print(f"Validation complete: {len(verified)}/{len(seen)} direct PKG links verified.")
    return 0

if __name__ == "__main__":
    sys.exit(main())
