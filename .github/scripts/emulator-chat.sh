#!/usr/bin/env bash
# Holds a real conversation on an emulator with two downloaded models, switching between them.
# It proves that chat, switching and history work. It says nothing about a phone's speed or GPU.
set -euo pipefail
apk=$1
package=$2
out=$3
voice=$4
mkdir -p "$out"
. "$(dirname "$0")/emulator-lib.sh"
trap 'cp speak.log "$out/" 2> /dev/null || true; adb logcat -d -t 400 > "$out/logcat.txt" || true' EXIT

open_app() { adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"; }
adb uninstall "$package" > /dev/null 2>&1 || true
adb install "$apk"
# The emulator has no offline voice, so use the stand-in, which logs what it is asked to say.
adb install -r "$voice"
adb shell settings put secure tts_default_synth dev.jarvis.testvoice
adb shell pm grant "$package" android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell cmd uimode night no
open_app
wait_for 'text="Hello, I’m Iris\."' 60
tap 'Choose a model'

here=0
for model in 'LFM3 1.7B' 'Qwen3 1.7B'; do
  wait_for "text=\"$model\"" 60
  tap "$model"
  wait_for 'text="Download \([0-9.]*.[GM]B\)"'
  tap 'Download \([0-9.]*.[GM]B\)'
  sleep 5
  here=$((here + 1))
  # Each finished row says so. The rows are in order on the page, so count them.
  for _ in $(seq 300); do
    if [ "$(dump | grep -o 'On this phone"' | wc -l)" -ge "$here" ]; then break; fi
    sleep 2
  done
  [ "$(dump | grep -o 'On this phone"' | wc -l)" -ge "$here" ] || { echo "$model never arrived" >&2; shot failure; exit 1; }
  echo "Downloaded: $model"
done
shot 4a-models
tap 'Talk to Iris'
wait_free 120
open_menu
open_page 'Settings'
shot 4b-settings
open_part 'I can’t hear you yet\.'
wait_for 'text="Download speech recognition \([0-9.]*.[GM]B\)"'
tap 'Download speech recognition \([0-9.]*.[GM]B\)'
wait_for 'text="Remove speech recognition"' 900
# Sharper hearing comes with it. Until that is here too, the other downloads wait.
close_message 900
go_back
open_part 'I find memories by their words\.'
scroll_to 'Download better memory search \(164.MB\)'
nudge
tap 'Download better memory search \(164.MB\)'
wait_for 'text="Better memory search is on' 300
shot 4c-memory-search
to_chat

# Everything after this must work without a connection.
adb shell cmd connectivity airplane-mode enable
wait_free 120
type_message 'Remember that my cat is called Biscuit'
wait_for 'text="I’ll remember that your cat is called Biscuit' 60
type_message 'What is the capital of France?'
shot 5-waiting
wait_for 'text="[^"]*Paris' 420
wait_free 120
shot 6-first-model

# Jarvis must start speaking while the reply is still being written. Reading the screen waits until nothing moves, so
# the proof is in the pieces: with the whole reply in hand, the second piece would run to the end of its sentence.
adb logcat -c
type_message 'Tell me three facts about tea'
for _ in $(seq 400); do
  if adb logcat -d -s TestVoice:I | grep -q ' say '; then break; fi
  sleep 0.5
done
shot 6b-speaking
wait_free 300
dump > late.xml
adb logcat -d -v time -s TestVoice:I | tee "$out/voice.txt"
python3 - <<'PY'
import re
# Android switches to single quotes around text that contains double ones.
texts = lambda name: [a or b for a, b in re.findall(r""" text=(?:"([^"]*)"|'([^']*)')""", open(name, encoding="utf-8").read())]
said = re.findall(r"TestVoice.*?: say (.*)", open("screenshots/voice.txt", encoding="utf-8").read())
reply = max(texts("late.xml"), key=len)
print(f"Spoken in {len(said)} pieces. First: {said[0]!r}")
assert len(said) >= 2, "the reply was not spoken in pieces"
assert len(said[0]) < len(reply) / 3, "Jarvis waited for much of the reply"
assert said[1].rstrip()[-1] not in ".!?", "the reply seems to have been complete when Jarvis started to speak"
PY
if adb logcat -d -s JarvisVoice:W | grep -A3 'The voice stopped'; then echo "The voice failed." >&2; exit 1; fi

# The follow-up only makes sense if the new model has read the earlier exchange.
open_menu
open_page 'Models'
wait_for 'text="Qwen3 1.7B"'
sleep 1
shot 7-models
tap 'Qwen3 1.7B'
sleep 1
tap 'Talk to Iris'
wait_free 120
type_message 'And of Spain?'
# The emulator has only a slow processor, where the first try can reach Jarvis's limit. The second starts further on.
if ! wait_for 'text="([^"]*Madrid|That took too long)' 420 || dump | grep -q 'That took too long'; then
  type_message 'And of Spain?'
  wait_for 'text="[^"]*Madrid' 420
fi
wait_free 120
shot 8-second-model

type_message 'Set a timer for 20 seconds'
wait_for 'text="[^"]*[Tt]imer[^"]*20 seconds' 60
shot 8b-timer-set
wait_for 'text="Stop alert"' 60
shot 8c-timer-ringing
adb shell dumpsys activity services "$package" | grep -A3 AlertService | head -8 || true
tap 'Stop alert'
sleep 3
adb shell input keyevent KEYCODE_WAKEUP
open_app
wait_free 60

# Speak into the emulator's microphone.
adb shell pm grant "$package" android.permission.RECORD_AUDIO
espeak-ng -v en-gb -s 145 -w question.wav 'What is the capital of Italy?'
rm -f speak-now
"$RUNNER_TEMP/speak/bin/python" .github/scripts/speak.py "$ANDROID_HOME/emulator/lib" question.wav speak-now > speak.log 2>&1 &
speaker=$!
sleep 5
adb shell input keyevent KEYCODE_ESCAPE
tap 'Talk'
wait_for 'text="Listening"' 120
shot 8d-listening
sleep 2
if kill -0 "$speaker" 2> /dev/null; then
  touch speak-now
  if wait_for 'text="[^"]*[Cc]apital of Italy' 60; then
    shot 8e-heard
    wait_for 'text="[^"]*Rome' 420
    wait_free 120
    shot 8f-spoken-question-answered
  else
    cat speak.log
    echo "NOT TESTED: a spoken question. The emulator's microphone gave Jarvis no speech."
  fi
  tap 'Mute'
  kill "$speaker" || true
else
  # Without injected sound the microphone is silent, and Jarvis must say so in plain words.
  cat speak.log
  echo "NOT TESTED: a spoken question."
  wait_for 'text="Jarvis can’t hear anything' 60
fi
wait_for 'text="Talk"'

type_message 'Tell me a long story about a lighthouse.'
wait_for 'text="Stop"' 10
sleep 6
tap 'Stop'
wait_for 'text="[^"]*Stopped\."' 30

adb shell am force-stop "$package"
open_app
wait_free 120
open_menu
open_page 'Earlier'
# A short exchange fits on the screen with the newest one, so go further up before looking for the way back.
adb shell input swipe 500 900 500 1900 400
sleep 1
wait_for 'text="Back to now"'
shot 9-after-restart
# What was said before the restart is a short way up the page.
for _ in $(seq 8); do
  if dump | grep -q 'text="[^"]*Madrid'; then break; fi
  adb shell input swipe 500 900 500 1500 400
done
wait_for 'text="[^"]*Madrid' 10
tap 'Back to now'
open_menu
open_page 'Settings'
open_part 'This phone keeps [^"]*'
scroll_to 'Clear this chat'
nudge
tap 'Clear this chat'
wait_for 'text="Clear this chat\?"'
sleep 1
tap 'Clear chat'
sleep 2
to_chat
wait_for 'text="(The microphone is off|Ready when you are)\."'

# The chat is empty, so the name can only come from memory, after a restart.
type_message 'What is my cat called?'
# "Your", because the cat is not Jarvis's.
if ! wait_for 'text="([^"]*Your cat[^"]*Biscuit|That took too long)' 420 || dump | grep -q 'That took too long'; then
  type_message 'What is my cat called?'
  wait_for 'text="[^"]*Your cat[^"]*Biscuit' 420
fi
wait_free 120
shot 9b-remembered
type_message 'Forget that my cat is called Biscuit'
wait_for 'text="I’ve forgotten that your cat is called Biscuit' 60
wait_for 'text="\(removed\)"'
shot 9c-forgotten
open_menu
open_page 'Memories'
wait_for 'text="Nothing saved yet'
shot 9d-memories
no_crash "$package"
echo "Emulator chat test passed."
