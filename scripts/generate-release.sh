#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/local-env.sh
./gradlew assembleDebug assembleRelease bundleRelease "$@"
mkdir -p dist
cp app/build/outputs/apk/debug/app-debug.apk dist/freeroots-debug.apk
cp app/build/outputs/apk/release/app-release-unsigned.apk dist/freeroots-release.apk
bundletool=$(scripts/bundle-tool.sh)
temporary_bundle=$(mktemp -p dist freeroots-bundle.XXXXXX.aab)
trap 'rm -f "$temporary_bundle"' EXIT
java -cp "$bundletool" scripts/NormalizeBundle.java app/build/outputs/bundle/release/app-release.aab "$temporary_bundle"
mkdir -p dist/security-reports
java -jar "$bundletool" validate --bundle="$temporary_bundle" > dist/security-reports/bundletool.txt
chmod 0644 "$temporary_bundle"
mv "$temporary_bundle" dist/freeroots-release.aab
(
  cd dist
  sha256sum freeroots-debug.apk freeroots-release.apk freeroots-release.aab > SHA256SUMS
)
