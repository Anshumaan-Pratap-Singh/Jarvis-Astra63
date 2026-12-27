#!/usr/bin/env bash
# Starts each of these APKs for the first time and sees whether it is still there half a minute later.
# Usage: arm-start.sh PACKAGE APK...
set -euo pipefail
package=$1; shift
. "$(dirname "$0")/emulator-lib.sh"
bad=0
for apk in "$@"; do
  name=$(basename "$apk" .apk)
  echo "== $name"
  adb uninstall "$package" > /dev/null 2>&1 || true
  adb install "$apk" | tail -1
  adb logcat -b all -c || true
  adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity" | grep -E 'Status|TotalTime'
  sleep 25
  peek "$name" 0
  if adb shell pidof "$package" > /dev/null && ! adb logcat -d -b crash | grep -q "$package"; then echo "It runs."; else echo "It died."; bad=1; adb logcat -d -b crash | tail -60; fi
done
exit "$bad"
