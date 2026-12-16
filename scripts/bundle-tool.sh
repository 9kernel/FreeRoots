#!/usr/bin/env bash
set -euo pipefail
bundle_version=1.18.2
bundle_directory="$HOME/.local/lib/freeroots-bundletool"
bundle_path="$bundle_directory/bundletool-all-$bundle_version.jar"
bundle_sha=378b5434cd1378bef6b2bc527b8c7f0ff2584b273830335bce54d6d0813c8584
mkdir -p "$bundle_directory"
if [[ ! -f "$bundle_path" ]]; then
  bundle_temp=$(mktemp "$bundle_directory/download.XXXXXX")
  trap 'rm -f "$bundle_temp"' EXIT
  curl --fail --location --retry 3 --silent --show-error \
    "https://github.com/google/bundletool/releases/download/$bundle_version/bundletool-all-$bundle_version.jar" -o "$bundle_temp"
  printf '%s  %s\n' "$bundle_sha" "$bundle_temp" | sha256sum --check --status
  mv "$bundle_temp" "$bundle_path"
fi
printf '%s  %s\n' "$bundle_sha" "$bundle_path" | sha256sum --check --status
printf '%s\n' "$bundle_path"
