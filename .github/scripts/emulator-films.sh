#!/usr/bin/env bash
# Has two films made by the real models in the app that emulator-images.sh left installed: one from an image, and one with a
# story that the language model writes and the phone's voice tells. How long that takes here says nothing about a phone.
set -euo pipefail
package=$1
out=$2
. "$(dirname "$0")/emulator-lib.sh"
trap 'adb logcat -d -s AndroidRuntime libc DEBUG litert MediaCodec MPEG4Writer MediaPlayer JarvisVoice lowmemorykiller > "$out/films-log.txt" || true' EXIT
made() { wait_for 'content-desc="(Play|Pause) the film"' "$1"; shot "$2"; no_crash "$package"; }

adb shell am force-stop "$package"
adb logcat -c
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_free 120
type_message 'Make me an image of a lighthouse in a storm'
wait_for 'content-desc="Save to photos"' 900
wait_free 60
type_message 'Animate it'
wait_for 'text="(Filming|Putting it together)"' 900
shot f1-coming
made 1800 f2-alive
# It runs by itself once he has said that it is there.
wait_for 'content-desc="Pause the film"' 30
shot f3-running
wait_for 'content-desc="Play the film"' 60
tap 'Save to photos'
wait_for 'text="Saved"' 30

type_message 'Make a 12 second film about a lonely robot'
wait_for 'text="Scene 1 of [2-6]"' 900
shot f4-scene
made 3000 f5-story
wait_for 'content-desc="Play the film"' 120
tap 'Save to photos'
wait_for 'text="Saved"' 30
adb pull /sdcard/Movies/Jarvis "$out/films"
[[ $(find "$out/films" -name '*.mp4' -size +200k | wc -l) == 2 ]] || { echo "The films were not saved." >&2; ls -la "$out/films" >&2; exit 1; }
tap 'Play the film'
wait_for 'content-desc="Pause the film"' 15
tap 'Pause the film'
wait_for 'content-desc="Play the film"' 15
no_crash "$package"
open_menu
open_page 'Settings'
open_part 'I’m drawn by [^"]*'
scroll_to 'The last film took [^"]*'
dump | grep -oE 'text="The last film took[^"]*"'
to_chat
echo "Emulator films test passed."
