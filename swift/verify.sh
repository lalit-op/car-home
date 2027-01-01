#!/usr/bin/env bash
set -euo pipefail
tools="${ANDROID_HOME:?}/build-tools/35.0.0"
for apk in app/build/outputs/apk/{debug,release}/*.apk; do
  size=$(stat -c%s "$apk")
  echo "$apk · $size bytes" | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
  ((size < 2000000))
  "$tools/aapt" dump badging "$apk" | grep -Fx "sdkVersion:'26'"
  if [[ "$apk" != *-unsigned.apk ]]; then
    "$tools/apksigner" verify --verbose "$apk"
  fi
done
