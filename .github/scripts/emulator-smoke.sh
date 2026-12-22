#!/usr/bin/env bash
# Launches the APK on an emulator, exercises the model picker and a real download, and saves screenshots.
# This is emulator evidence only: it says nothing about speed or the GPU on a phone.
set -euo pipefail
apk=$1
package=$2
out=$3
mkdir -p "$out"

dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true; adb exec-out cat /sdcard/ui.xml 2>/dev/null || true; }
shot() { adb exec-out screencap -p > "$out/$1.png"; }
wait_for() {
  for _ in $(seq 1 "${2:-30}"); do
    if dump | grep -qE "$1"; then return 0; fi
    sleep 1
  done
  echo "Never saw: $1" >&2; shot failure; dump > "$out/failure.xml"; return 1
}
tap() {
  local bounds
  bounds=$(dump | grep -oE "<node[^>]*text=\"$1\"[^>]*>" | head -1 | grep -oE 'bounds="[^"]*"' | grep -oE '[0-9]+' | tr '\n' ' ') || true
  read -r x1 y1 x2 y2 <<< "$bounds"
  adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
}

adb install "$apk"
adb logcat -c
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_for 'text="Gemma 4 E2B"' 60
for name in 'Jarvis Test' 'LFM3 1.7B' 'Qwen3 1.7B' 'Gemma 4 E4B'; do wait_for "text=\"$name\"" 5; done
shot 1-light

tap 'LFM3 1.7B'
wait_for 'text="Download LFM3 1.7B"'
tap 'Download LFM3 1.7B'
wait_for 'text="[^"]*[1-9][0-9]*% downloaded"' 90
shot 2-downloading
tap 'Pause download'
wait_for 'text="Resume LFM3 1.7B"'

# Chat must explain itself when no model is installed, and lead back to the downloads.
adb shell input keyevent KEYCODE_BACK
wait_for 'text="Download a model to start\."'
shot 2b-chat-without-a-model
tap 'Choose a model ▾'
wait_for 'text="Download or test models"'
tap 'Download or test models'
wait_for 'text="Resume LFM3 1.7B"'

# The choice and the partial file must survive a restart.
adb shell am force-stop "$package"
adb shell cmd uimode night yes
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_for 'text="Resume LFM3 1.7B"' 60
shot 3-dark-resumable

tap 'Delete LFM3 1.7B'
wait_for 'text="Delete LFM3 1.7B\?"'
shot 4-delete-dialog
tap 'Delete'
wait_for 'text="LFM3 1.7B deleted\."'

if adb logcat -d -b crash | grep -q "$package"; then adb logcat -d -b crash > "$out/crash.txt"; exit 1; fi
echo "Emulator smoke test passed."
