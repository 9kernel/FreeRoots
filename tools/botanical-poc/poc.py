#!/usr/bin/env python3
"""Opt-in, offline-after-fetch BioCLIP experiment. No app integration or bundled weights."""
import argparse
import csv
import hashlib
import json
import os
from pathlib import Path
import resource
import tempfile
import time
import urllib.request

MODELS = {
    "bioclip2": ("imageomics/bioclip-2", "2957b322090f9cb17ae72c71981c7218a28d81e0",
                 1710517724, "b7b2bf6fbc95799e42630e394cf95803892ab447c1a8ab629dbc82fbeaf7dfef"),
    "bioclip25": ("imageomics/bioclip-2.5-vith14", "6e3d04e3d6522012c88181085c5ae666e14c45cd",
                  3944517804, "ac2e37c2f89ef8e6b889176a9a3f418970ad9db15a218bd29e3321e95c46ae97"),
}
CONFIG_HASHES = {
    "bioclip2": "1bf947e96e943fe50efd5c3e26c37f843a2fa3c358967719a68c8a6d17ce68c8",
    "bioclip25": "4c131846348300c77b5bee06690b0e94ee85ca9ce9a30a853b36084d00dcd25c",
}
TAXON_FIELDS = ("taxon_id", "scientific", "family", "genus", "synonyms", "common",
                "distribution", "source", "license", "version")


def digest(path):
    value = hashlib.sha256()
    with Path(path).open("rb") as source:
        for block in iter(lambda: source.read(1024 * 1024), b""):
            value.update(block)
    return value.hexdigest()


def verify(path, size, sha):
    path = Path(path)
    if path.stat().st_size != size or digest(path) != sha:
        raise ValueError("Model size or SHA-256 does not match the pinned manifest")


def fetch(args):
    repo, rev, size, sha = MODELS[args.model]
    target = Path(args.directory)
    target.mkdir(parents=True, exist_ok=True)
    weights = target / "open_clip_model.safetensors"
    if weights.exists():
        verify(weights, size, sha)
    else:
        partial = target / "weights.part"
        try:
            url = f"https://huggingface.co/{repo}/resolve/{rev}/open_clip_model.safetensors"
            with urllib.request.urlopen(url, timeout=60) as response, partial.open("wb") as output:
                total = 0
                while block := response.read(1024 * 1024):
                    total += len(block)
                    if total > size:
                        raise ValueError("Download exceeds pinned size")
                    output.write(block)
            verify(partial, size, sha)
            partial.replace(weights)
        finally:
            partial.unlink(missing_ok=True)
    url = f"https://huggingface.co/{repo}/resolve/{rev}/open_clip_config.json"
    with urllib.request.urlopen(url, timeout=60) as response:
        config = response.read(65537)
    if len(config) > 65536 or hashlib.sha256(config).hexdigest() != CONFIG_HASHES[args.model] or "model_cfg" not in json.loads(config):
        raise ValueError("Invalid model configuration")
    (target / "open_clip_config.json").write_bytes(config)
    (target / "model.json").write_text(json.dumps({"model": args.model, "repo": repo, "revision": rev,
        "size": size, "sha256": sha, "config_sha256": digest(target / "open_clip_config.json")}, indent=2))
    print("Verified weights and pinned configuration in", target)


def read_taxa(path):
    with Path(path).open(encoding="utf-8", newline="") as source:
        rows = list(csv.DictReader(source, delimiter="\t"))
    if not rows or not set(TAXON_FIELDS).issubset(rows[0]):
        raise ValueError("Catalog must contain all documented columns")
    ids = set()
    for row in rows:
        if any(not row[key].strip() for key in ("taxon_id", "scientific", "source", "license", "version")):
            raise ValueError("Missing taxon identity or attribution")
        if row["taxon_id"] in ids:
            raise ValueError("Duplicate taxon ID")
        ids.add(row["taxon_id"])
    return rows


def catalog(args):
    rows = read_taxa(args.input)
    with Path(args.output).open("w", encoding="utf-8", newline="") as target:
        writer = csv.DictWriter(target, fieldnames=TAXON_FIELDS, delimiter="\t", extrasaction="ignore")
        writer.writeheader()
        writer.writerows(sorted(rows, key=lambda row: row["taxon_id"]))
    print(f"{len(rows)} taxa; SHA-256 {digest(args.output)}")


def load_model(directory):
    import open_clip
    import torch
    directory = Path(directory)
    manifest = json.loads((directory / "model.json").read_text())
    repo, revision, size, sha = MODELS[manifest["model"]]
    if (manifest["repo"], manifest["revision"], manifest["size"], manifest["sha256"]) != (repo, revision, size, sha):
        raise ValueError("Model manifest differs from the pinned source")
    verify(directory / "open_clip_model.safetensors", size, sha)
    if digest(directory / "open_clip_config.json") != CONFIG_HASHES[manifest["model"]]:
        raise ValueError("Configuration changed since fetch")
    config = json.loads((directory / "open_clip_config.json").read_text())["model_cfg"]
    # Registration lets OpenCLIP load the exact architecture from the pinned configuration.
    with tempfile.TemporaryDirectory() as temp:
        name = "freeroots_poc_" + manifest["model"]
        Path(temp, name + ".json").write_text(json.dumps(config))
        open_clip.add_model_config(Path(temp))
        model = open_clip.create_model(name, pretrained=str(directory / "open_clip_model.safetensors"))
        tokenizer = open_clip.get_tokenizer(name)
    return model.eval(), tokenizer, manifest


def convert(args):
    import torch
    model, _, manifest = load_model(args.directory)
    class Visual(torch.nn.Module):
        def __init__(self, clip):
            super().__init__()
            self.clip = clip

        def forward(self, image):
            return self.clip.encode_image(image, normalize=True)

    with torch.inference_mode():
        torch.onnx.export(Visual(model).eval(), torch.zeros(1, 3, 224, 224), args.output,
            input_names=["image"], output_names=["embedding"], opset_version=17,
            dynamic_axes={"image": {0: "batch"}, "embedding": {0: "batch"}}, dynamo=False)
    print("Visual ONNX exported for", manifest["revision"], "SHA-256", digest(args.output))


def quantize(args):
    from onnxruntime.quantization import QuantType, quantize_dynamic
    quantize_dynamic(args.input, args.output, weight_type=QuantType.QInt8, per_channel=True)
    print("Quantized ONNX SHA-256", digest(args.output))


def embed(args):
    import numpy as np
    import torch
    rows = read_taxa(args.catalog)
    model, tokenizer, manifest = load_model(args.directory)
    vectors = []
    with torch.inference_mode():
        for start in range(0, len(rows), args.batch):
            names = [args.prompt.format(name=row["scientific"]) for row in rows[start:start + args.batch]]
            vectors.append(model.encode_text(tokenizer(names), normalize=True).cpu().numpy())
    np.savez(args.output, vectors=np.concatenate(vectors).astype("float32"),
        ids=np.array([row["taxon_id"] for row in rows]), revision=manifest["revision"],
        catalog_sha256=digest(args.catalog), prompt=args.prompt)
    print("Taxonomic embeddings SHA-256", digest(args.output))


def benchmark(args):
    import numpy as np
    import onnxruntime as ort
    from PIL import Image, ImageOps
    rows = read_taxa(args.catalog)
    with np.load(args.embeddings, allow_pickle=False) as index:
        if str(index["catalog_sha256"]) != digest(args.catalog) or str(index["revision"]) != MODELS[args.model][1]:
            raise ValueError("Catalog or model revision does not match embeddings")
        ids = index["ids"].tolist()
        vectors = index["vectors"]
    if ids != [row["taxon_id"] for row in rows] or not np.isfinite(vectors).all():
        raise ValueError("Invalid embedding index")
    with Path(args.images).open(encoding="utf-8", newline="") as source:
        images = list(csv.DictReader(source, delimiter="\t"))
    required = {"path", "taxon_id", "region", "source", "license", "observation_id"}
    if not images or not required.issubset(images[0]) or any(not all(row[k] for k in required) for row in images):
        raise ValueError("Image manifest needs labels and attribution")
    started = time.perf_counter()
    session = ort.InferenceSession(args.model_file, providers=["CPUExecutionProvider"])
    init_ms = (time.perf_counter() - started) * 1000
    mean = np.array([0.48145466, 0.4578275, 0.40821073], dtype=np.float32)
    std = np.array([0.26862954, 0.26130258, 0.27577711], dtype=np.float32)
    results = []
    for row in images:
        path = Path(args.images).parent / row["path"]
        with Image.open(path) as image:
            image = ImageOps.exif_transpose(image).convert("RGB")
            w, h = image.size
            scale = 224 / min(w, h)
            image = image.resize((round(w * scale), round(h * scale)), Image.Resampling.BICUBIC)
            x, y = (image.width - 224) // 2, (image.height - 224) // 2
            image = image.crop((x, y, x + 224, y + 224))
            tensor = ((np.asarray(image, dtype=np.float32) / 255 - mean) / std).transpose(2, 0, 1)[None]
        started = time.perf_counter()
        embedding = session.run(None, {session.get_inputs()[0].name: tensor})[0][0]
        ms = (time.perf_counter() - started) * 1000
        if embedding.shape != vectors.shape[1:] or not np.isfinite(embedding).all():
            raise ValueError("Invalid visual output")
        scores = vectors @ (embedding / max(float(np.linalg.norm(embedding)), 1e-12))
        ranked = [ids[i] for i in np.argsort(-scores)[:5]]
        results.append({"observation_id": row["observation_id"], "region": row["region"],
            "known": row["taxon_id"] in ids, "top1": ranked[0] == row["taxon_id"],
            "top5": row["taxon_id"] in ranked, "latency_ms": ms})
    def summary(items):
        included = [r for r in items if r["known"]]
        return {"images": len(items), "known": len(included),
            "top1": sum(r["top1"] for r in included) / len(included) if included else None,
            "top5": sum(r["top5"] for r in included) / len(included) if included else None}
    report = {"revision": MODELS[args.model][1], "model_sha256": digest(args.model_file),
        "catalog_sha256": digest(args.catalog), "initialization_ms": init_ms,
        "latency_ms": [r["latency_ms"] for r in results],
        "peak_rss_platform_units": resource.getrusage(resource.RUSAGE_SELF).ru_maxrss,
        "overall": summary(results), "regions": {r: summary([x for x in results if x["region"] == r])
            for r in sorted({x["region"] for x in results})}, "results": results}
    Path(args.output).write_text(json.dumps(report, indent=2))
    print(json.dumps(report["overall"]))


def compare(args):
    import statistics
    before = json.loads(Path(args.before).read_text())
    after = json.loads(Path(args.after).read_text())
    keys = ("revision", "catalog_sha256")
    if any(before[key] != after[key] for key in keys):
        raise ValueError("Reports use different models or catalogs")
    observations = lambda report: [(r["observation_id"], r["region"], r["known"]) for r in report["results"]]
    if observations(before) != observations(after):
        raise ValueError("Reports use different observations or ordering")
    print(json.dumps({"before": before["overall"], "after": after["overall"],
        "before_median_ms": statistics.median(before["latency_ms"]),
        "after_median_ms": statistics.median(after["latency_ms"]),
        "before_peak_rss": before["peak_rss_platform_units"],
        "after_peak_rss": after["peak_rss_platform_units"]}, indent=2))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    for command, fn, arguments in [
        ("fetch", fetch, ["model", "directory"]), ("catalog", catalog, ["input", "output"]),
        ("convert", convert, ["directory", "output"]), ("quantize", quantize, ["input", "output"]),
        ("embed", embed, ["directory", "catalog", "output"]),
        ("benchmark", benchmark, ["model", "model_file", "catalog", "embeddings", "images", "output"]),
        ("compare", compare, ["before", "after"])]:
        p = sub.add_parser(command)
        for name in arguments:
            p.add_argument(name, choices=MODELS if name == "model" else None)
        if command == "embed":
            p.add_argument("--batch", type=int, default=8)
            p.add_argument("--prompt", default="a photo of {name}")
        p.set_defaults(fn=fn)
    args = parser.parse_args()
    if getattr(args, "batch", 1) < 1:
        parser.error("batch must be positive")
    args.fn(args)


if __name__ == "__main__":
    main()
