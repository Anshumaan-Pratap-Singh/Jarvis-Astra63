#!/usr/bin/env bash
# Asks for pictures in the app that emulator-chat.sh left installed, with its real models. Everything is drawn by the
# phone, so the network stays off.
set -euo pipefail
package=$1
out=$2
. "$(dirname "$0")/emulator-lib.sh"
trap 'adb logcat -d -s JarvisVoice AndroidRuntime libc DEBUG > "$out/picture-log.txt" || true' EXIT
drawn() { wait_for 'content-desc="Close the picture"' "$1"; wait_free 300; sleep 2; shot "$2"; dump > "$out/$2.xml"; }

adb shell am force-stop "$package"
adb logcat -c
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_free 120
end_talk

# Read exactly, without a model.
type_message 'Plot x squared minus 3'
drawn 30 p1-graph
adb shell input swipe 300 1300 760 1300 1500
sleep 1
shot p2-traced
if cmp -s "$out/p1-graph.png" "$out/p2-traced.png"; then echo "A finger changed nothing." >&2; exit 1; fi
type_message 'Make it blue'
drawn 30 p3-blue

# Drawn by a model, then changed by asking. Both have to end with a picture.
type_message 'Show me a pendulum swinging'
drawn 420 p4-by-model
adb shell input keyevent KEYCODE_HOME
sleep 2
adb shell am start -n "$package/dev.jarvis.astra63.MainActivity"
wait_free 120
type_message 'Make it swing faster'
drawn 420 p5-changed

# It comes back with the chat after a restart.
adb shell am force-stop "$package"
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_free 120
type_message 'Chart Monday 3, Tuesday 5, Wednesday 4'
drawn 30 p6-bars
no_crash "$package"
echo "Emulator picture test passed."
