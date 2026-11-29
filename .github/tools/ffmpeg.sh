#!/usr/bin/env bash
# Puts ffmpeg and ffprobe on PATH for the desktop tests. A package server can time out, so the install is retried.
set -euo pipefail

install_ffmpeg() {
  case "${RUNNER_OS:?}" in
    Linux) sudo apt-get update -qq && sudo apt-get install -y -qq ffmpeg ;;
    Windows) choco install ffmpeg -y --no-progress ;;
    *) echo "::error::No ffmpeg installer for $RUNNER_OS"; exit 1 ;;
  esac
}

if ! command -v ffmpeg >/dev/null 2>&1; then
  for attempt in 1 2 3; do
    if install_ffmpeg; then break; fi
    [ "$attempt" -lt 3 ] || exit 1
    echo "::warning::installing ffmpeg failed (attempt $attempt of 3); retrying"
    sleep $((attempt * 20))
  done
fi
ffmpeg -version | sed -n 1p
