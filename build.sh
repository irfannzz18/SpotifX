#!/usr/bin/env bash
set -euo pipefail

if ! command -v gradle >/dev/null 2>&1; then
  echo "Gradle 8.9 or newer is required. Install Gradle and Android SDK Platform 35." >&2
  exit 1
fi

gradle --no-daemon clean assembleDebug
printf '\nAPK: app/build/outputs/apk/debug/app-debug.apk\n'
