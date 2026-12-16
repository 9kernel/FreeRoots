#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/local-env.sh
scripts/validate-translations.sh
exec ./gradlew lint detekt "$@"
