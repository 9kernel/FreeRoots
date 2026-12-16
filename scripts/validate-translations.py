#!/usr/bin/env python3
"""Validate Android locale resources and write their coverage."""
from collections import Counter
from pathlib import Path
import re
import sys
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
FORMAT = re.compile(r"%(?:\d+\$)?[dsf]")
QUANTITIES = {"zero", "one", "two", "few", "many", "other"}
errors = []

def read(path):
    try:
        nodes = list(ET.parse(path).getroot())
    except (FileNotFoundError, ET.ParseError) as exc:
        errors.append(str(exc))
        return {}
    catalog = {}
    for node in nodes:
        key = (node.tag, node.get("name"))
        if key in catalog:
            errors.append(f"{path}: duplicate {key}")
        if node.tag == "plurals":
            declared = [item.get("quantity") for item in node]
            if "other" not in declared or len(set(declared)) != len(declared) or set(declared) - QUANTITIES:
                errors.append(f"{path}: invalid plural quantities for {key}")
            content = next(iter(node.findall("item[@quantity='other']")), node).text or ""
            if any(Counter(FORMAT.findall(item.text or "")) != Counter(FORMAT.findall(content)) for item in node):
                errors.append(f"{path}: inconsistent plural placeholders for {key}")
        else:
            content = "".join(node.itertext())
        if not content.strip():
            errors.append(f"{path}: blank value for {key}")
        catalog[key] = content
    return catalog

def folder(tag):
    if tag == "en":
        return "values"
    if tag == "pt-BR":
        return "values-pt-rBR"
    tag = {"he": "iw", "id": "in"}.get(tag, tag)
    return "values-" + (tag if len(tag) == 2 else "b+" + tag.replace("-", "+"))

def main():
    base = read(RES / "values/strings.xml") | read(RES / "values/plurals.xml")
    fallback = {("string", key) for key in (ROOT / "translations/fallback-keys.txt").read_text().split()}
    if fallback - base.keys():
        errors.append(f"Unknown fallback resources: {sorted(fallback - base.keys())}")
    tags = (ROOT / "translations/locales.txt").read_text().split()
    available = {entry.text for entry in ET.parse(RES / "values/languages.xml").getroot()[0]}
    report = ["# Translation coverage", "", "Identical values include product names, symbols and shared terms.",
              "Machine-generated catalogs are awaiting human review.", "",
              "| Locale | Resources | Coverage | Identical to English | Status |", "|---|---:|---:|---:|---|"]
    for tag in tags:
        file = RES / folder(tag) / "strings.xml"
        catalog = (read(file) | read(file.with_name("plurals.xml"))) if file.exists() else {}
        found = base.keys() & catalog.keys()
        missing = base.keys() - found - fallback
        if tag in available and missing:
            errors.append(f"{tag}: missing {sorted(missing)}")
        if found and tag not in available:
            errors.append(f"{tag}: resources are absent from the picker")
        for key in found:
            actual = catalog[key].replace("%%", "")
            if Counter(FORMAT.findall(actual)) != Counter(FORMAT.findall(base[key])):
                errors.append(f"{tag}: incompatible format arguments for {key[1]}")
            if FORMAT.findall(base[key]) and "%" in FORMAT.sub("", actual):
                errors.append(f"{tag}: unexpected percent in {key[1]}")
        identical = sum(catalog[k] == base[k] for k in found)
        status = "source" if tag == "en" else "manually drafted" if tag == "pt-BR" else "machine" if found else "pending"
        report.append(f"| {tag} | {len(found)}/{len(base)} | {len(found) / len(base):.1%} | {identical} | {status} |")
    if 'android:supportsRtl="true"' not in (ROOT / "app/src/main/AndroidManifest.xml").read_text():
        errors.append("Manifest must enable RTL")
    for path in RES.glob("layout*/*.xml"):
        data = path.read_text()
        for literal in re.findall(r'android:(?:text|hint|contentDescription)="([^"]+)"', data):
            if not literal.startswith(("@", "?")):
                errors.append(f"{path}: unlocalized text {literal!r}")
        if re.search(r'android:(?:padding|layout_margin|drawable)(?:Left|Right)=', data):
            errors.append(f"{path}: use directional attributes")
    for path in (ROOT / "app/src/main/java").rglob("*.kt"):
        for line, text in enumerate(path.read_text().splitlines(), 1):
            if re.search(r'\b(?:setTitle|setMessage|toast|paragraph|heading|button|setContentDescription)\(\s*"[A-Za-z]', text):
                errors.append(f"{path}:{line}: verify exposed string literal")
    target = ROOT / "dist/translation-reports/COVERAGE.md"
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text("\n".join(report) + "\n", encoding="utf-8")
    print(f"{len(available)}/{len(tags)} locales exposed. Report written to {target.relative_to(ROOT)}")
    for error in errors:
        print(error, file=sys.stderr)
    return bool(errors)

if __name__ == "__main__":
    sys.exit(main())
