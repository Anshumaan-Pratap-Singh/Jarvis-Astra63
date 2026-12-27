#!/usr/bin/env bash
# Asks a question through the microphone with the characters' own voices, which say a word at once before the answer.
# Prints how long both took. It is a server's processor and no phone's.
# The language model and the hearing have to be there already.
set -euo pipefail
package=$1
out=$2
. "$(dirname "$0")/emulator-lib.sh"
trap 'adb logcat -d -s JarvisVoice Ears AndroidRuntime libc DEBUG > "$out/open-log.txt" || true' EXIT

adb shell am force-stop "$package"
adb shell cmd connectivity airplane-mode disable
adb shell pm grant "$package" android.permission.RECORD_AUDIO
adb logcat -c
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_free 120
end_talk
open_menu
open_page 'Settings'
open_part '(I|We all) speak with [^"]*'
scroll_to 'Download the characters’ voices \([0-9]+.MB\)'
nudge
tap 'Download the characters’ voices \([0-9]+.MB\)'
close_message 300
to_chat
# The words are made ahead, one after the other, and a busy emulator makes them no faster than they are said.
sleep 150
# A voice that can't keep up with speech isn't used, and the phone's own has no such words.
if adb logcat -d -s JarvisVoice | grep -q 'TooSlow'; then
  echo "::warning::This emulator is too slow for the characters' voices, so the word before the answer wasn't tested."
  exit 0
fi

espeak-ng -v en-gb -s 145 -w open.wav 'Name the capital of Italy.'
restart_microphone
tap 'Talk'
wait_for 'text="Listening"' 120
sleep 2
heard=
for _ in 1 2 3; do
  play open.wav
  if wait_for 'text="[^"]*[Cc]apital (o[fn] )?Italy' 25; then heard=yes; break; fi
done
[ -n "$heard" ] || { echo "Jarvis never heard the question." >&2; exit 1; }
# What he heard decides whether a word before the answer fits at all.
dump | grep -oE 'text="[^"]*[Cc]apital (o[fn] )?Italy[^"]*"' | head -1 || true
wait_for 'text="[^"]*Rome' 420
wait_free 120
end_talk
open_menu
open_page 'Settings'
open_part 'I’m drawn by [^"]*'
scroll_to 'From your last word[^"]*'
dump | grep -oE 'text="From your last word[^"]*"' | tee "$out/open.txt"
grep -q 'The word before that came after' "$out/open.txt" || { adb logcat -d -s JarvisVoice; echo "Nothing was said before the answer." >&2; exit 1; }
no_crash "$package"
echo "Emulator opening test passed."
