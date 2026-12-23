#!/usr/bin/env bash
# Launches the APK on an emulator, exercises the model picker and a real download, and saves screenshots.
# This is emulator evidence only: it says nothing about speed or the GPU on a phone.
set -euo pipefail
apk=$1
package=$2
out=$3
mkdir -p "$out"

. "$(dirname "$0")/emulator-lib.sh"

adb uninstall "$package" > /dev/null 2>&1 || true
adb install "$apk"
adb logcat -c
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
# The first screen must say hello and lead to a download.
wait_for 'text="Hello, I’m Iris\."' 60
wait_for 'text="Choose a model"' 5
sleep 8
shot 1a-welcome
adb logcat -d -s Face
peek iris
for name in Plato Brahma; do tap "$name"; sleep 10; shot "1a-$name"; peek "$name"; done
tap 'Menu'; wait_for 'text="Settings"'; tap 'Settings'; sleep 3; adb shell input keyevent KEYCODE_BACK; sleep 5
peek back-again
tap 'Iris'; sleep 1
tap 'Choose a model'
for name in 'Gemma 4 E2B' 'LFM3 1.7B' 'Qwen3 1.7B' 'Gemma 4 E4B'; do wait_for "text=\"$name\"" 20; done
sleep 1
shot 1-light

tap 'LFM3 1.7B'
wait_for 'text="Download \(989.MB\)"'
tap 'Download \(989.MB\)'
wait_for 'text="[1-9][0-9]*%"' 90
shot 2-downloading
tap 'Pause download'
wait_for 'text="Resume download"'

# Chat must explain itself when no model is installed, and lead back to the downloads.
adb shell input keyevent KEYCODE_BACK
wait_for 'text="Hello, I’m Iris\."'
shot 2b-chat-without-a-model
tap 'Choose a model'
wait_for 'text="Resume download"'

# The choice and the partial file must survive a restart.
adb shell am force-stop "$package"
adb shell cmd uimode night yes
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_for 'text="Hello, I’m Iris\."' 60
tap 'Choose a model'
wait_for 'text="Resume download"' 60
wait_for 'text="[^"]*[1-9][0-9]*% downloaded"'
shot 3-dark-resumable

tap 'Delete what’s here'
wait_for 'text="Delete LFM3 1.7B\?"'
sleep 1
shot 4-delete-question
tap 'Delete'
wait_for 'text="LFM3 1.7B deleted\."'

no_crash "$package"
echo "Emulator smoke test passed."
