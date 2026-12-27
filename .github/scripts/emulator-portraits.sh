#!/usr/bin/env bash
# Has films made of a drawing and of himself, in the app and with the voices that emulator-voices.sh left installed.
# They need no model for images. How long they take here says nothing about a phone.
set -euo pipefail
apk=$1
package=$2
out=$3
. "$(dirname "$0")/emulator-lib.sh"
trap 'adb logcat -d -s AndroidRuntime libc DEBUG Face MediaCodec MPEG4Writer MediaPlayer JarvisVoice > "$out/portraits-log.txt"; adb logcat -d -s JarvisVoice | tail -40 || true' EXIT

# Asks for a film, waits until it runs, looks at it and saves it.
filmed() {
  type_message "$1"
  wait_run "$3"
  sleep 4; shot "$2"; peek "$2" 0
  wait_for 'content-desc="Play the film"' 90
  no_crash "$package"
  tap 'Save to photos'
  wait_for 'text="Saved"' 30
}

adb shell am force-stop "$package"
with_model "$apk"
# While the app makes none (MAKES_IMAGES in Resting.kt), it has to say so and make nothing.
if ! grep -q 'MAKES_IMAGES = true' "$(dirname "$0")/../../app/src/main/java/dev/jarvis/astra63/images/Resting.kt"; then
  type_message 'Make a video of the graph of x squared minus 3'
  wait_for 'text="I don’t make videos at the moment[^"]*"' 60
  type_message 'Draw the graph of x squared minus 3'
  wait_free 120
  shot v1-graph
  no_crash "$package"
  echo "Emulator portraits test passed: it makes no films, and says so."
  exit 0
fi
open_menu
open_page 'Settings'
open_part 'I speak with [^"]*'
scroll_to 'Iris'
tap 'Iris'
sleep 2
to_chat

filmed 'Make a video of the graph of x squared minus 3' v1-graph 600
filmed 'Make a video of yourself saying know thyself, my friend, for it is the work of a lifetime' v2-saying 900
# What he says about it comes from the language model.
filmed 'Make a 10 second video of yourself talking about the rain' v3-talking 1200
adb pull /sdcard/Movies/Saraswati "$out/portraits"
[[ $(find "$out/portraits" -name '*.mp4' -size +200k | wc -l) == 3 ]] || { echo "The films were not saved." >&2; ls -la "$out/portraits" >&2; exit 1; }
open_menu
open_page 'Settings'
open_part 'I’m drawn by [^"]*'
scroll_to 'The last film took [^"]*'
dump | grep -oE 'text="The last film took[^"]*"'
echo "Emulator portraits test passed."
