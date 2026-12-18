#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
if ! command -v gradle >/dev/null 2>&1; then
  echo "Gradle is not installed. Install Android Studio + JDK 17 + Android SDK 35, then use Android Studio's Build > Build APK(s), or install Gradle and rerun this script." >&2
  exit 2
fi
if [[ -z "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}" ]]; then
  echo "ANDROID_HOME or ANDROID_SDK_ROOT is not set. Configure the Android SDK first." >&2
  exit 2
fi
cd "$ROOT"
gradle :app:assembleDebug
printf '\nAPK: %s\n' "$ROOT/android/app/build/outputs/apk/debug/app-debug.apk"
