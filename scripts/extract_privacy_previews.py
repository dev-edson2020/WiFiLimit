"""Decode bounded synthetic screenshot chunks captured by the UI test."""
from __future__ import annotations

import base64
import hashlib
import re
import struct
import sys
from pathlib import Path

EXPECTED = {f"privacy-{screen}-{theme}" for screen in ("delete", "confirm") for theme in ("dark", "light")}
PATTERN = re.compile(r"^WFLPNG (privacy-(?:delete|confirm)-(?:dark|light)) (\d+) (\d+) ([a-f0-9]{64}) ([A-Za-z0-9+/=]+)$")

def extract(log: str, destination: Path) -> None:
    groups = {}
    for line in log.splitlines():
        match = PATTERN.fullmatch(line.strip())
        if not match:
            continue
        name, index, count, digest, payload = match.groups()
        index, count = int(index), int(count)
        if not (0 <= index < count <= 1000 and len(payload) <= 2800):
            raise ValueError("Invalid preview chunk bounds")
        group = groups.setdefault(name, (count, digest, {}))
        if group[:2] != (count, digest) or index in group[2]:
            raise ValueError("Conflicting or repeated preview chunks")
        group[2][index] = payload
    if set(groups) != EXPECTED:
        raise ValueError("Missing synthetic preview")
    valid = {}
    for name, (count, digest, seq) in groups.items():
        if set(seq) != set(range(count)):
            raise ValueError("Missing preview chunks")
        png = base64.b64decode("".join(seq[i] for i in range(count)), validate=True)
        if not (1000 <= len(png) <= 2_000_000 and hashlib.sha256(png).hexdigest() == digest):
            raise ValueError("Invalid PNG size or SHA-256")
        if png[:8] != b"\x89PNG\r\n\x1a\n" or png[12:16] != b"IHDR" or not png.endswith(b"IEND\xaeB`\x82"):
            raise ValueError("Invalid PNG envelope")
        w,h = struct.unpack(">II",png[16:24])
        if not (200 <= w <= 4096 and 100 <= h <= 4096):
            raise ValueError("Invalid rendered dimensions")
        valid[name] = png
        print(name, w, h, len(png))
    destination.mkdir(parents=True, exist_ok=False)
    for name, png in valid.items():
        (destination/f"{name}.png").write_bytes(png)

if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: extract_privacy_previews.py LOG NEW_DIRECTORY")
    extract(Path(sys.argv[1]).read_text(encoding="utf-8"),Path(sys.argv[2]))
