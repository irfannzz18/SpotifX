#!/usr/bin/env bash
set -euo pipefail
gradle --no-daemon clean assembleDebug
printf '\nAPK: app/build/outputs/apk/debug/app-debug.apk\n'
