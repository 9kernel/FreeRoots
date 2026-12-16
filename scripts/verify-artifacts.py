#!/usr/bin/env python3
"""Inspect packaged Android ELF segment alignment and report release artifact lengths."""
from pathlib import Path
import re
import subprocess
import tempfile
import zipfile

root = Path(__file__).resolve().parents[1]
dist = root / "dist"
path = dist / "freeroots-release.apk"
report = dist / "security-reports" / "elf-alignment.md"
report.parent.mkdir(parents=True, exist_ok=True)
rows = []
with tempfile.TemporaryDirectory(prefix="freeroots-elf-") as scratch:
    local = Path(scratch) / "library.so"
    with zipfile.ZipFile(path) as apk:
        for item in sorted(apk.namelist()):
            if not item.startswith("lib/") or not item.endswith(".so"):
                continue
            local.write_bytes(apk.read(item))
            headers = subprocess.check_output(["readelf", "-lW", str(local)], text=True)
            alignments = [int(line.split()[-1], 16) for line in headers.splitlines() if re.match(r"\s*LOAD\s", line)]
            if not alignments:
                raise ValueError(f"No ELF load segments in {item}")
            rows.append((item, min(alignments)))
lines = ["# Native ELF load alignment", "", "16 KiB compatibility is checked for arm64-v8a and x86_64. The retained 32-bit libraries target Android devices with 4 KiB pages.", "", "| Library | Minimum PT_LOAD alignment |", "|---|---:|"]
lines += [f"| `{name}` | {value} B |" for name, value in rows]
report.write_text("\n".join(lines) + "\n")
for path in sorted(dist.glob("*.a*")):
    print(path.name, path.stat().st_size)
native64 = [(name, value) for name, value in rows if name.split("/")[1] in {"arm64-v8a", "x86_64"}]
if not native64 or any(value < 16384 for _, value in native64):
    raise SystemExit("One or more packaged libraries lack 16 KiB ELF alignment")
