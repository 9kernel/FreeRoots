#!/usr/bin/env python3
"""Produce a CycloneDX runtime inventory and query the public OSV vulnerability index."""
import argparse
import json
from pathlib import Path
from urllib.parse import quote
from urllib.request import Request, urlopen

root = Path(__file__).resolve().parents[1]
output = root / "dist/security-reports"
output.mkdir(parents=True, exist_ok=True)
lines = (root / "app/build/reports/dependencies/runtime.tsv").read_text().splitlines()

def write(name, document):
    (output / name).write_text(json.dumps(document, indent=2, ensure_ascii=False) + "\n")

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fail-on-findings", action="store_true")
    args = parser.parse_args()
    components = []
    for line in lines:
        group, name, version = line.split("\t")
        purl = f"pkg:maven/{quote(group, safe='')}/{quote(name, safe='')}@{quote(version, safe='')}"
        components.append({"type": "library", "group": group, "name": name, "version": version,
                           "purl": purl, "bom-ref": purl})
    write("sbom.cdx.json", {"bomFormat": "CycloneDX", "specVersion": "1.5", "version": 1,
          "metadata": {"component": {"type": "application", "name": "FreeRoots", "version": "0.1.0"}},
          "components": components})
    query = [{"package": {"ecosystem": "Maven", "name": item["group"] + ":" + item["name"]},
              "version": item["version"]} for item in components]
    try:
        request = Request("https://api.osv.dev/v1/querybatch", json.dumps({"queries": query}).encode(),
                          {"Content-Type": "application/json", "User-Agent": "FreeRoots-build/0.1"})
        with urlopen(request, timeout=30) as response:
            result = json.load(response)
        if len(result["results"]) != len(query):
            raise ValueError("OSV response omitted packages")
        findings = [{"module": item["purl"], "advisories": outcome["vulns"]} for item, outcome in
                    zip(components, result["results"]) if outcome.get("vulns")]
        write("osv.json", {"status": "completed", "scanned": len(components), "findings": findings})
        print(f"OSV scanned {len(components)} Maven components. {len(findings)} matching components.")
        return int(args.fail_on_findings and bool(findings))
    except (OSError, ValueError, KeyError) as error:
        write("osv.json", {"status": "unavailable", "error": str(error), "components": len(components)})
        print("OSV request failed:", error)
        return 2

if __name__ == "__main__":
    raise SystemExit(main())
