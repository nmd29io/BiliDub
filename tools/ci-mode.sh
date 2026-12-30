#!/usr/bin/env bash
# Select exactly one path for the current event. Inputs are data, never shell code.
set -euo pipefail
event=${1:?event required}
ref=${2:?ref required}
request=${3:-}
message=${4:-}
if [[ "$event" == workflow_dispatch ]]; then
  case "$request" in verify|build) printf '%s\n' "$request";; *) echo "Invalid CI mode" >&2; exit 1;; esac
elif [[ "$event" == push ]]; then
  if [[ "$ref" == refs/heads/review/v0.13.8-packages ]]; then
    echo verify
  elif [[ "$ref" == refs/heads/feature/unified-model-manager && "${message,,}" != *'[build-apk]'* ]]; then
    echo verify
  else
    echo build
  fi
else
  echo "Unsupported CI event" >&2
  exit 1
fi
