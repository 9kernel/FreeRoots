#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/local-env.sh
tasks=(test)
if [[ "${1:-}" == --connected ]]; then
  tasks+=(connectedDebugAndroidTest)
  shift
fi
exec ./gradlew "${tasks[@]}" "$@"
