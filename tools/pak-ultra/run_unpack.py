#!/usr/bin/env python3
"""Non-interactive unpack wrapper for PAK ULTRA MASTER PRO."""
from __future__ import annotations
import csv
import sys
from pathlib import Path
from pak_engine import TencentPakFile

def main() -> int:
    source_dir = Path("input")
    pak_files = sorted([*source_dir.glob("*.pak"), *source_dir.glob("*.PAK")])
    if len(pak_files) != 1:
        print(f"Expected exactly one .pak in {source_dir}; found {len(pak_files)}")
        return 2
    pak_path = pak_files[0]
    output_root = Path("output")
    output_dir = output_root / pak_path.stem
    output_dir.mkdir(parents=True, exist_ok=True)
    print(f"Input: {pak_path} ({pak_path.stat().st_size:,} bytes)")
    pak = TencentPakFile(pak_path)
    total = sum(len(entries) for entries in pak.index.values())
    print(f"PAK version: {pak.pak_info.version}")
    print(f"Mount point: {pak.mount_point}")
    print(f"Indexed entries: {total}")
    print("Encryption methods:", sorted({e.encryption_method for d in pak.index.values() for e in d.values()}))
    with (output_dir / "index.csv").open("w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["path"])
        for directory, entries in pak.index.items():
            for filename in entries:
                writer.writerow([str(Path(directory) / filename).replace("\\", "/")])
    success, failed = pak.unpack_all(output_dir, max_workers=12)
    print(f"Unpack result: extracted={success}, failed/raw-dumped={failed}")
    print(f"Output directory: {output_dir}")
    return 0 if success > 0 and failed == 0 else (3 if success == 0 else 0)

if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception as exc:
        print(f"UNPACK FAILED: {type(exc).__name__}: {exc}", file=sys.stderr)
        raise
