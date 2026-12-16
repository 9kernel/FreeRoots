#!/usr/bin/env python3
"""Build Android resources from the checked-in English and Brazilian Portuguese catalog."""
from pathlib import Path
import csv
from xml.sax.saxutils import escape

root = Path(__file__).resolve().parents[1]
res = root / "app/src/main/res"
with (root / "translations/strings.tsv").open(encoding="utf-8") as file:
    rows = list(csv.reader(file, delimiter="\t"))
for qualifier, index in (("values", 1), ("values-pt-rBR", 2)):
    target = res / qualifier / "strings.xml"
    target.parent.mkdir(exist_ok=True)
    strings = [f'    <string name="{row[0]}">{escape(row[index]).replace(chr(39), chr(92) + chr(39))}</string>' for row in rows]
    target.write_text("<resources>\n" + "\n".join(strings) + "\n</resources>\n", encoding="utf-8")
