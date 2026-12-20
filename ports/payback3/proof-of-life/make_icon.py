#!/usr/bin/env python3
"""Generate a small, dependency-free 512x512 icon for the diagnostic PKG."""
import struct
import sys
import zlib

SIZE = 512
OUT = sys.argv[1] if len(sys.argv) > 1 else "sce_sys/icon0.png"

def chunk(kind: bytes, data: bytes) -> bytes:
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

rows = []
for y in range(SIZE):
    row = bytearray([0])
    for x in range(SIZE):
        # Dark navy field with a restrained blue frame.
        edge = x < 12 or y < 12 or x >= SIZE - 12 or y >= SIZE - 12
        r, g, b = (0, 180, 255) if edge else (7, 12, 22)
        # Geometric A-like mark made from two diagonal strokes and a crossbar.
        in_left = 176 <= x <= 224 and 142 <= y <= 370 and (x - 176) * 2 >= (370 - y) and (224 - x) * 2 <= (370 - y) + 52
        in_right = 288 <= x <= 336 and 142 <= y <= 370 and (336 - x) * 2 >= (370 - y) and (x - 288) * 2 <= (370 - y) + 52
        in_bar = 194 <= x <= 318 and 278 <= y <= 322
        if in_left or in_right or in_bar:
            r, g, b = (224, 238, 250)
        row.extend((r, g, b, 255))
    rows.append(bytes(row))

png = b"\x89PNG\r\n\x1a\n"
png += chunk(b"IHDR", struct.pack(">2I5B", SIZE, SIZE, 8, 6, 0, 0, 0))
png += chunk(b"IDAT", zlib.compress(b"".join(rows), 9))
png += chunk(b"IEND", b"")
with open(OUT, "wb") as f:
    f.write(png)
