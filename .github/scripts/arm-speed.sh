#!/usr/bin/env bash
# Asks a few questions with the downloaded voices and prints the speed report from the settings. It is a server's
# processor and no phone's, so only compare the numbers of one build with those of another.
# The language model and the voices have to be there already.
set -euo pipefail
package=$1
out=$2
. "$(dirname "$0")/emulator-lib.sh"

adb shell am force-stop "$package"
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity" | grep TotalTime
wait_free 120
open_menu
open_page 'Settings'
open_part '(I|We all) speak with [^"]*'
scroll_to 'Our own'
tap 'Our own'
sleep 5
to_chat
adb logcat -c
for question in 'What is the capital of France?' 'Why is the sky blue?' 'Tell me three facts about tea'; do
  type_message "$question"
  asked=$(adb shell date +%T.%N | cut -c1-12)
  sleep 25
  wait_free 180
  adb shell dumpsys audio | python3 "$(dirname "$0")/first-sound.py" "$asked"
done
# The questions above stood there for a few seconds, so the answer was already begun. These are sent at the moment they are there.
for question in 'Why is the sea salty?' 'How do bees make honey?' 'What makes people yawn?'; do
  if ! dump | grep -q 'content-desc="Stop writing"'; then tap 'Write'; fi
  tap 'Message'
  # The button is only there once something is written.
  first=${question%% *} rest=${question#* }
  adb shell input text "$first"
  wait_for 'text="Send"'
  send=$(place 'Send')
  asked=$(adb shell "cmd input text '%s${rest// /%s}'; date +%T.%N; cmd input tap $send" | grep -oE '^[0-9:]{8}\.[0-9]{3}')
  sleep 25
  wait_free 180
  dump | grep -oF "text=\"$question\"" || echo "It was not sent as a whole."
  echo -n 'Sent at once: '
  adb shell dumpsys audio | python3 "$(dirname "$0")/first-sound.py" "$asked"
done
open_menu
open_page 'Settings'
open_part 'I’m drawn by [^"]*'
for part in 'Last speech: ' 'From your tap on Send ' 'Language model: ' 'Character: '; do scroll_to "$part[^\"]*"; dump | grep -oE "text=\"$part[^\"]*\""; done
adb logcat -d -s JarvisVoice Page
no_crash "$package"

# He argues as two people. Each has to say something, and all of it has to be heard.
to_chat
adb logcat -c
type_message 'Let Plato and Brahma argue about tea or coffee'
asked=$(adb shell date +%T.%N | cut -c1-12)
sleep 30
wait_free 420
adb shell dumpsys audio | python3 "$(dirname "$0")/first-sound.py" "$asked" | tee "$out/debate-sound.txt"
grep -q 'The first sound came' "$out/debate-sound.txt" || { echo "Nothing was heard of the debate." >&2; exit 1; }
dump > "$out/debate.xml"
for name in Plato Brahma; do
  grep -qE "text=\"([^\"]*[^A-Za-z])?$name: " "$out/debate.xml" || { echo "$name said nothing." >&2; grep -oE 'text="[^"]+"' "$out/debate.xml" >&2; exit 1; }
done
if adb logcat -d -s JarvisVoice:W | grep -A3 'The voice stopped'; then echo "The debate wasn't spoken." >&2; exit 1; fi
no_crash "$package"
echo "ARM debate test passed."
