#!/usr/bin/env bash
# Downloads what makes images in the app that emulator-ask.sh left installed, has two made by the real model, and saves
# one to the phone's photos. How long that takes here says nothing about a phone.
set -euo pipefail
package=$1
out=$2
. "$(dirname "$0")/emulator-lib.sh"
trap 'adb logcat -d -s AndroidRuntime libc DEBUG litert tflite lowmemorykiller > "$out/images-log.txt" || true' EXIT
made() { wait_for 'content-desc="Save to photos"' "$1"; wait_free 60; sleep 2; shot "$2"; no_crash "$package"; }

adb shell am force-stop "$package"
adb logcat -c
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_free 120
# Until it is here, he says how to get it.
type_message 'Make me an image of a fox'
wait_for 'text="[^"]*open Settings, and then “Making images”' 30
open_menu
open_page 'Settings'
open_part 'I can’t make images yet\.'
scroll_to 'Download image making \([0-9.]+.GB\)'
nudge
tap 'Download image making \([0-9.]+.GB\)'
close_message 900
to_chat

type_message 'Make me an image of a lighthouse in a storm'
made 900 i1-lighthouse
tap 'Save to photos'
wait_for 'text="Saved"' 30
adb pull /sdcard/Pictures/Jarvis "$out/saved"
[[ $(find "$out/saved" -name '*.jpg' -size +20k | wc -l) == 1 ]] || { echo "No image was saved." >&2; exit 1; }
type_message 'Make it night'
# The one before stays until there is something new to see.
sleep 5
made 900 i2-night
# A stopped one says nothing about the time, so this is about the one before.
type_message 'Another one'
sleep 12
tap 'Stop'
wait_free 60
shot i3-stopped
no_crash "$package"
open_menu
open_page 'Settings'
open_part 'I’m drawn by [^"]*'
scroll_to 'The last image took [^"]*'
dump | grep -oE 'text="The last image took[^"]*"'
adb shell dumpsys meminfo "$package" | grep -E 'TOTAL PSS|Native Heap' | head -3
to_chat
echo "Emulator images test passed."
