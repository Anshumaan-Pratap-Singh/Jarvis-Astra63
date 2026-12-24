#!/usr/bin/env bash
# Lets the three characters argue in the app that emulator-chat.sh left installed, with its real model. It proves that all
# of them can be drawn together and that each has his say. It says nothing about how smooth that is on a phone.
set -euo pipefail
package=$1
out=$2
. "$(dirname "$0")/emulator-lib.sh"
trap 'adb logcat -d -s Face JarvisVoice TestVoice AndroidRuntime libc DEBUG > "$out/debate-log.txt" || true' EXIT

adb shell am force-stop "$package"
adb logcat -c
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_free 120
end_talk
type_message 'Let Plato and Brahma argue about tea or coffee'
wait_for 'text="Stop"' 30
# The words change all the time, so the screen can hardly be read before the end. Pictures of it are taken instead.
for n in $(seq 60); do
  sleep 15
  shot "d1-debate-$n"
  if ((n % 4 == 1)); then peek "debate-$n"; fi
  no_crash "$package"
  if dump | grep -qE 'text="(Talk|Mute)"'; then break; fi
done
wait_free 60
dump > "$out/debate.xml"
shot d2-after
for name in Plato Brahma Iris; do
  grep -qE "text=\"([^\"]*[^A-Za-z])?$name: " "$out/debate.xml" || { echo "$name said nothing." >&2; grep -oE 'text="[^"]+"' "$out/debate.xml" >&2; exit 1; }
done
# Each turn is also heard.
adb logcat -d -s JarvisVoice:W TestVoice:I > "$out/debate-voice.txt"
if grep -A3 'The voice stopped' "$out/debate-voice.txt"; then echo "The debate wasn't spoken." >&2; exit 1; fi
said=$(grep -c ' say ' "$out/debate-voice.txt" || true)
((said >= 5)) || { echo "Only $said pieces of the debate were spoken." >&2; exit 1; }
no_crash "$package"
echo "Emulator debate test passed, with $said spoken pieces."
