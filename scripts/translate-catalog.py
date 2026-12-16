#!/usr/bin/env python3
"""Generate offline resource catalogs with a local MADLAD-400 CTranslate2 model."""
import argparse
import csv
from pathlib import Path
import re
from xml.etree import ElementTree as ET
from xml.sax.saxutils import escape
import ctranslate2
import sentencepiece

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
PLACEHOLDER = re.compile(r"(%\d+\$[dsf])")
MODELS = {"zh-Hans": ["zh"], "zh-Hant": ["zh_Hant"], "he": ["he", "iw"],
          "pt-PT": ["pt"], "nb": ["no", "nb"], "fil": ["fil", "tl"], "ku": ["ku", "kmr"], "pa": ["pa", "pan"]}

def qualifier(tag):
    tag = {"he": "iw", "id": "in"}.get(tag, tag)
    return "values-" + (tag if len(tag) == 2 else "b+" + tag.replace("-", "+"))

def xml_text(text):
    return escape(text.replace("\\", "\\\\").replace("'", "\\'").replace('"', '\\"'))

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("model", type=Path)
    parser.add_argument("--device", default="cuda")
    parser.add_argument("--only", nargs="*")
    parser.add_argument("--batch-size", type=int, default=24)
    parser.add_argument("--regenerate", action="store_true")
    args = parser.parse_args()
    model = args.model
    with (ROOT / "translations/strings.tsv").open() as source:
        records = list(csv.reader(source, delimiter="\t"))
    all_tags = (ROOT / "translations/locales.txt").read_text().split()
    tags = args.only if args.only is not None else all_tags
    sp = sentencepiece.SentencePieceProcessor(model_file=str(model / "spiece.model"))
    engine = ctranslate2.Translator(str(model), device=args.device, compute_type="int8_float16" if args.device == "cuda" else "int8",
                                  inter_threads=1, intra_threads=6)
    print("Model loaded", flush=True)
    for tag in tags:
        if tag in {"en", "pt-BR"}:
            continue
        mapped = next((item for item in MODELS.get(tag, [tag]) if sp.piece_to_id("<2" + item + ">") != sp.unk_id()), None)
        if mapped is None:
            print(f"{tag}: no model token", flush=True)
            continue
        directory = RES / qualifier(tag)
        target = directory / "strings.xml"
        existing = ({item.get("name"): item.text or "" for item in ET.parse(target).getroot()}
                    if target.exists() and not args.regenerate else {})
        if len(existing) == len(records):
            continue
        # Placeholders and typography are held outside the translation model.
        inputs = {}
        for key, source, _ in records:
            if key == "app_name" or key in existing:
                continue
            for part in PLACEHOLDER.split(source):
                stripped = part.strip()
                if stripped and not PLACEHOLDER.fullmatch(stripped) and any(char.isalpha() for char in stripped):
                    inputs[stripped] = None
        segments = list(inputs)
        for index in range(0, len(segments), args.batch_size):
            batch = segments[index:index + args.batch_size]
            tokenized = [sp.encode(f"<2{mapped}> {value}", out_type=str) + ["</s>"] for value in batch]
            output = engine.translate_batch(tokenized, beam_size=1, max_decoding_length=100)
            for item, hypothesis in zip(batch, output):
                words = sp.decode(hypothesis.hypotheses[0]).strip().replace("\n", " ")
                inputs[item] = words or item
        lines = ["<resources>", "    <!-- Machine translation generated locally. Human review pending. -->"]
        for key, source, _ in records:
            result = ""
            for part in PLACEHOLDER.split(source):
                stripped = part.strip()
                if stripped in inputs:
                    result += part[:len(part) - len(part.lstrip())] + inputs[stripped] + part[len(part.rstrip()):]
                else:
                    result += part
            if key in existing:
                result = existing[key]
                lines.append(f'    <string name="{key}">{escape(result)}</string>')
            else:
                lines.append(f'    <string name="{key}">{xml_text(result)}</string>')
        directory.mkdir(exist_ok=True)
        target.write_text("\n".join(lines + ["</resources>", ""]), encoding="utf-8")
        print(f"{tag}: {len(records)} entries via {mapped}", flush=True)

if __name__ == "__main__":
    main()
