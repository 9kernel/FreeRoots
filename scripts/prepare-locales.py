#!/usr/bin/env python3
"""Finalize generated catalogs and update the Android language pickers."""
import csv
from pathlib import Path
import re
from xml.etree import ElementTree as ET
from xml.sax.saxutils import escape

root = Path(__file__).resolve().parents[1]
res = root / "app/src/main/res"
tags = (root / "translations/locales.txt").read_text().split()
format_arg = re.compile(r"%\d+\$[dsf]")
with (root / "translations/strings.tsv").open() as file:
    source = {row[0]: row[1] for row in csv.reader(file, delimiter="\t")}
overrides = {
    "ar": {"home": "الرئيسية", "agenda": "المواعيد", "stats": "الإحصاءات", "total": "الإجمالي", "alive": "حية",
           "bearing": "السمت · %1$s°", "menu": "القائمة", "add_tree": "تسجيل غرس جديد"},
    "he": {"home": "בית", "agenda": "לוח משימות", "stats": "סטטיסטיקה", "total": "סך הכול", "menu": "תפריט"},
    "pt-PT": {"home": "Início", "trees": "Árvores", "routes": "Percursos", "agenda": "Agenda", "menu": "Menu",
              "settings": "Definições", "backup": "Cópia de segurança e restauro", "add_tree": "Nova plantação",
              "backup_never": "Nenhuma cópia de segurança registada", "dashboard_intro": "O seu caderno de campo",
              "backup_create": "Criar cópia de segurança", "backup_restore": "Combinar uma cópia de segurança"},
    "de": {"home": "Start", "trees": "Bäume", "map": "Karte", "routes": "Routen", "agenda": "Termine", "menu": "Menü"},
    "fr": {"home": "Accueil", "trees": "Arbres", "map": "Carte", "routes": "Parcours", "agenda": "Agenda"},
    "zh-Hant": {"home": "首頁", "trees": "樹木", "map": "地圖", "routes": "路線", "agenda": "行程", "menu": "選單"}
}

def normalized(text, english):
    if format_arg.search(english):
        pieces = re.split(r"(%\d+\$[dsf])", text)
        text = "".join(part if format_arg.fullmatch(part) else re.sub(r"\b\d+\s*%", "", part).replace("%", "")
                       for part in pieces)
    return text.replace("...", "…")

categories = {line.split()[0]: line.split()[1:] for line in (root / "translations/plural-categories.tsv").read_text().splitlines()}
for tag in tags:
    qualifier_tag = {"he": "iw", "id": "in"}.get(tag, tag)
    suffix = "" if tag == "en" else "-pt-rBR" if tag == "pt-BR" else (
        "-" + qualifier_tag if len(qualifier_tag) == 2 else "-b+" + qualifier_tag.replace("-", "+"))
    folder = res / ("values" + suffix)
    legacy = res / ("values-" + tag)
    if folder != legacy and not (folder / "strings.xml").exists() and (legacy / "strings.xml").exists():
        legacy.rename(folder)
    path = folder / "strings.xml"
    nodes = list(ET.parse(path).getroot())
    if tag not in {"en", "pt-BR"}:
        for node in nodes:
            key = node.get("name")
            node.text = normalized(overrides.get(tag, {}).get(key, node.text or ""), source[key])
        content = '\n'.join(f'    <string name="{node.get("name")}">{escape(node.text or "")}</string>' for node in nodes)
        path.write_text("<resources>\n    <!-- Machine translation. Human review pending. -->\n" + content + "\n</resources>\n")
    lookup = {node.get("name"): node.text or "" for node in nodes}
    if tag == "en":
        forms = {"one": "%1$d seedling · %2$s", "other": lookup["batch_summary"]}
    elif tag in {"pt-BR", "pt-PT"}:
        forms = {"one": "%1$d muda · %2$s" if tag == "pt-BR" else "%1$d planta jovem · %2$s", "many": lookup["batch_summary"], "other": lookup["batch_summary"]}
    else:
        forms = {quantity: lookup["batch_summary"] for quantity in categories[tag]}
    content = "\n".join(f'        <item quantity="{quantity}">{escape(text)}</item>' for quantity, text in forms.items())
    path = folder / "plurals.xml"
    path.write_text('<resources>\n    <plurals name="batch_plants">\n' + content + '\n    </plurals>\n</resources>\n')

(res / "values/languages.xml").write_text('<resources>\n    <string-array name="supported_languages" translatable="false">\n' +
    "".join(f'        <item>{tag}</item>\n' for tag in tags) + "    </string-array>\n</resources>\n")
(res / "xml/locales.xml").write_text('<locale-config xmlns:android="http://schemas.android.com/apk/res/android">\n' +
    "".join(f'    <locale android:name="{tag}"/>\n' for tag in tags) + "</locale-config>\n")
