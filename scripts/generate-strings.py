#!/usr/bin/env python3
"""Build Android resources from the checked-in English and Brazilian Portuguese catalog."""
from pathlib import Path
import csv
from xml.sax.saxutils import escape

root = Path(__file__).resolve().parents[1]
res = root / "app/src/main/res"
with (root / "translations/strings.tsv").open(encoding="utf-8") as file:
    rows = list(csv.reader(file, delimiter="\t"))
fallback = set((root / "translations/fallback-keys.txt").read_text(encoding="utf-8").split())
for qualifier, index in (("values", 1), ("values-pt-rBR", 2)):
    target = res / qualifier / "strings.xml"
    target.parent.mkdir(exist_ok=True)
    strings = []
    for row in rows:
        # Only explicitly listed keys use Android's default-language fallback.
        fallback_attribute = ' tools:ignore="MissingTranslation"' if index == 1 and row[0] in fallback else ""
        value = escape(row[index]).replace(chr(39), chr(92) + chr(39))
        strings.append(f'    <string name="{row[0]}"{fallback_attribute}>{value}</string>')
    namespace = ' xmlns:tools="http://schemas.android.com/tools"' if index == 1 else ""
    target.write_text(f"<resources{namespace}>\n" + "\n".join(strings) + "\n</resources>\n", encoding="utf-8")
