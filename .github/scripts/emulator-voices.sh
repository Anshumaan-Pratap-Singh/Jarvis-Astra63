#!/usr/bin/env bash
# Downloads the extra voices, speaks with one, and goes back to the phone's own voice without removing them.
# How they sound and how fast they are needs a real phone.
set -euo pipefail
apk=$1
package=$2
out=$3
. "$(dirname "$0")/emulator-lib.sh"
trap 'adb logcat -d -s JarvisVoice TestVoice AndroidRuntime libc DEBUG > "$out/voices-log.txt" || true' EXIT

# This build runs on the emulator's own processor. The owner's would have to be translated, which is far too slow.
adb install -r "$apk"
adb shell am force-stop "$package"
adb logcat -c
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_for 'text="Hello, I’m Iris\."' 60
open_menu
open_page 'Settings'
open_part 'I speak with [^"]*'
scroll_to 'Download the characters’ voices \([0-9]+.MB\)'
nudge
tap 'Download the characters’ voices \([0-9]+.MB\)'
close_message 300
scroll_to 'Remove the extra voices'
shot voices-ready
wait_for 'text="Iris is a calm woman' 5
tap 'One for all'
wait_for 'text="A warm, soft-spoken man\."|text="Your phone’s own voice\."' 30
tap 'Arthur'
# What is said about it comes below the last button.
nudge
wait_for 'text="Using [^"]*"' 90
dump | grep -oE 'text="Using [^"]*"'
shot voices-arthur
wait_for 'text="Using Arthur, in [58] steps\.' 5
sleep 20
adb logcat -d -s JarvisVoice:V | tee "$out/voices-arthur.txt"
if grep -q 'The voice stopped' "$out/voices-arthur.txt"; then echo "The voice failed." >&2; exit 1; fi
tap 'Clara'
sleep 15
tap 'Jarvis'
wait_for 'text="Using your phone’s own voice' 60
sleep 12
go_back
open_part 'I’m drawn by [^"]*'
scroll_to 'Last speech: [^"]*'
dump | grep -oE 'text="(Last speech|Screen updates)[^"]*"'
no_crash "$package"
echo "Emulator voices test passed."
