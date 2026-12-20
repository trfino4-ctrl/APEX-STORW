#!/usr/bin/env python3
"""Run LibOrbisPkg PKG validation and fail on any reported bad/unverifiable check.

Some packaged PkgTool.Core builds return status 1 after printing a complete,
successful validation report. The report is authoritative here: every check
must be [OK], with no [ERROR] or [WARN] lines, and key structural checks must
be present.
"""
from __future__ import annotations

import os
import subprocess
import sys
from pathlib import Path


def main() -> int:
    if len(sys.argv) != 2:
        print("Usage: validate_pkg.py <package.pkg>", file=sys.stderr)
        return 2

    package = Path(sys.argv[1])
    toolchain = os.environ.get("OO_PS4_TOOLCHAIN")
    if not toolchain:
        print("OO_PS4_TOOLCHAIN is not set", file=sys.stderr)
        return 2

    pkgtool = Path(toolchain) / "bin" / "linux" / "PkgTool.Core"
    if not package.is_file() or package.stat().st_size == 0:
        print(f"PKG missing or empty: {package}", file=sys.stderr)
        return 2
    if not pkgtool.is_file():
        print(f"PkgTool.Core missing: {pkgtool}", file=sys.stderr)
        return 2

    proc = subprocess.run(
        [str(pkgtool), "pkg_validate", "--verbose", str(package)],
        text=True,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        check=False,
    )
    report = proc.stdout or ""
    print(report, end="" if report.endswith("\n") else "\n")

    lines = report.splitlines()
    ok_lines = [line for line in lines if line.startswith("[OK]")]
    bad_lines = [
        line for line in lines
        if line.startswith("[ERROR]") or line.startswith("[WARN]")
    ]
    required_checks = (
        "PKG Size",
        "Content Digest",
        "PFS Image Digest",
        "PKG Header Signature",
        "Debug RIF Signature",
    )
    missing = [name for name in required_checks if not any(name in line for line in ok_lines)]

    if bad_lines:
        print("PKG validation reported errors or unverifiable checks:", file=sys.stderr)
        print("\n".join(bad_lines), file=sys.stderr)
        return 1
    if len(ok_lines) < 20:
        print(f"Too few successful PKG checks: {len(ok_lines)} (expected at least 20)", file=sys.stderr)
        return 1
    if missing:
        print("Required PKG checks were not reported as successful: " + ", ".join(missing), file=sys.stderr)
        return 1

    print(f"PKG validation passed: {len(ok_lines)} checks reported [OK]; no [ERROR]/[WARN].")
    if proc.returncode != 0:
        print(f"Note: PkgTool.Core returned {proc.returncode} after a fully successful report; the report checks passed.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
