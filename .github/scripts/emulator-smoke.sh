#!/usr/bin/env bash
# Launches the APK on an emulator, exercises the model picker and a real download, and saves screenshots.
# This is emulator evidence only: it says nothing about speed or the GPU on a phone.
set -euo pipefail
apk=$1
package=$2
out=$3
mkdir -p "$out"

. "$(dirname "$0")/emulator-lib.sh"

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

no_crash "$package"
echo "Emulator smoke test passed."
