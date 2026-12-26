#!/usr/bin/env python3
"""Non-interactive batch unpack wrapper for PAK ULTRA MASTER PRO."""
from __future__ import annotations
import csv
import sys
from pathlib import Path
from pak_engine import TencentPakFile

def unpack_one(pak_path: Path, output_root: Path) -> tuple[int, int]:
    output_dir = output_root / pak_path.stem
    output_dir.mkdir(parents=True, exist_ok=True)
    print(f"\n=== {pak_path.name} ({pak_path.stat().st_size:,} bytes) ===")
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
    print(f"Result: extracted={success}, failed/raw-dumped={failed}")
    print(f"Output directory: {output_dir}")
    return success, failed

def main() -> int:
    source_dir = Path("input")
    pak_files = sorted(p for p in source_dir.iterdir()
                       if p.is_file() and p.suffix.lower() == ".pak")
    if not pak_files:
        print(f"No .pak files found in {source_dir}")
        return 2
    output_root = Path("output")
    output_root.mkdir(parents=True, exist_ok=True)
    total_success = total_failed = processed = errors = 0
    for pak_path in pak_files:
        try:
            success, failed = unpack_one(pak_path, output_root)
            total_success += success
            total_failed += failed
            processed += 1
        except Exception as exc:
            errors += 1
            print(f"FAILED {pak_path.name}: {type(exc).__name__}: {exc}", file=sys.stderr)
    print(f"\nBATCH SUMMARY: files={processed}/{len(pak_files)}, extracted={total_success}, failed/raw-dumped={total_failed}, errors={errors}")
    return 0 if processed == len(pak_files) and total_failed == 0 and errors == 0 else 3

if __name__ == "__main__":
    raise SystemExit(main())
