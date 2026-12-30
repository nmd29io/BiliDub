#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
check() { local expected=$1; shift; test "$(bash tools/ci-mode.sh "$@")" = "$expected"; }
check verify push refs/heads/feature/unified-model-manager '' "normal commit"
check build push refs/heads/feature/unified-model-manager '' $'approved\n[build-apk]'
check build push refs/heads/feature/unified-model-manager '' '[BUILD-APK]'
check verify push refs/heads/review/v0.13.8-packages '' '[build-apk]'
check build push refs/heads/main
check build push refs/tags/v0.13.40
check verify workflow_dispatch refs/heads/main verify
check build workflow_dispatch refs/heads/feature/unified-model-manager build
if bash tools/ci-mode.sh workflow_dispatch refs/heads/main wrong 2>/dev/null; then exit 1; fi
echo 'PASS mutually exclusive CI modes'
