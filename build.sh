#!/usr/bin/env bash
# Build Minimal Editör without Android Studio.
# Usage:
#   ./build.sh                 -> debug APK
#   ./build.sh assembleRelease -> release APK (signed when MINIMAL_EDITOR_* vars are set)
#   ./build.sh bundleRelease   -> Play Store AAB
# Requires JDK 17+ and ANDROID_HOME (or local.properties with sdk.dir).
set -euo pipefail
cd "$(dirname "$0")"

TASK="${1:-assembleDebug}"
ARGS=("$TASK" --console=plain)

# On Termux, the Android SDK build-tools binaries are x86_64 and cannot run on the phone.
# Use the native Termux aapt2 for resource linking instead.
if [ -z "${AAPT2_OVERRIDE:-}" ] && [ -n "${PREFIX:-}" ] && [ -x "${PREFIX}/bin/aapt2" ]; then
  AAPT2_OVERRIDE="${PREFIX}/bin/aapt2"
fi
if [ -n "${AAPT2_OVERRIDE:-}" ]; then
  ARGS+=("-Pandroid.aapt2FromMavenOverride=${AAPT2_OVERRIDE}")
fi

if [ -z "${ANDROID_HOME:-}" ] && [ ! -f local.properties ]; then
  echo "Hata: ANDROID_HOME ayarlayın veya local.properties dosyasına sdk.dir yazın." >&2
  exit 1
fi

./gradlew "${ARGS[@]}"

APK_DIR="app/build/outputs/apk"
if [ -f "$APK_DIR/debug/app-debug.apk" ] && [[ "$TASK" == *Debug* || "$TASK" == *debug* ]]; then
  cp "$APK_DIR/debug/app-debug.apk" MinimalEditor-debug.apk
  echo "Hazır: MinimalEditor-debug.apk"
fi
if [[ "$TASK" == *Release* || "$TASK" == *release* ]]; then
  if [ -f "$APK_DIR/release/app-release.apk" ]; then
    cp "$APK_DIR/release/app-release.apk" MinimalEditor-release.apk
    echo "Hazır: MinimalEditor-release.apk"
  elif [ -f "$APK_DIR/release/app-release-unsigned.apk" ]; then
    cp "$APK_DIR/release/app-release-unsigned.apk" MinimalEditor-release-unsigned.apk
    echo "Hazır (imzasız): MinimalEditor-release-unsigned.apk"
  fi
fi
