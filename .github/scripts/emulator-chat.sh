#!/usr/bin/env bash
# Holds a real conversation on an emulator with two downloaded models, switching between them.
# It proves that chat, switching and history work. It says nothing about a phone's speed or GPU.
set -euo pipefail
apk=$1
package=$2
out=$3
mkdir -p "$out"
. "$(dirname "$0")/emulator-lib.sh"
trap 'adb logcat -d -t 400 > "$out/logcat.txt" || true' EXIT

open_app() { adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"; }
adb uninstall "$package" > /dev/null 2>&1 || true
adb install "$apk"
adb logcat -c
adb shell cmd uimode night no
open_app

for model in 'LFM3 1.7B' 'Qwen3 1.7B'; do
  wait_for "text=\"$model\"" 60
  tap "$model"
  wait_for "text=\"Download $model\""
  tap "Download $model"
  wait_for 'text="Ready for offline use\."' 600
done
# Everything after this must work without a connection.
adb shell cmd connectivity airplane-mode enable
tap 'Open chat'
wait_for 'text="LFM3 1.7B ▾"' 30
type_message 'What is the capital of France?'
shot 5-waiting
wait_for 'text="[^"]*Paris' 420
wait_for 'text="Send"' 120
shot 6-first-model

# The follow-up only makes sense if the new model has read the earlier exchange.
tap 'LFM3 1.7B ▾'
wait_for 'text="Qwen3 1.7B"'
shot 7-model-menu
tap 'Qwen3 1.7B'
wait_for 'text="Qwen3 1.7B ▾"'
type_message 'And of Spain?'
wait_for 'text="[^"]*Madrid' 420
wait_for 'text="Send"' 120
shot 8-second-model

type_message 'Tell me a long story about a lighthouse.'
wait_for 'text="Stop"' 10
sleep 6
tap 'Stop'
wait_for 'text="[^"]*Stopped\."' 30

adb shell am force-stop "$package"
open_app
wait_for 'text="[^"]*Madrid' 60
shot 9-after-restart
tap 'Menu'
wait_for 'text="Clear chat"'
tap 'Clear chat'
wait_for 'text="Clear this chat\?"'
tap 'Clear chat'
wait_for 'text="Ask Jarvis anything\."'
no_crash "$package"
echo "Emulator chat test passed."
