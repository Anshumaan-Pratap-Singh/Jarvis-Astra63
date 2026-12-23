#!/usr/bin/env bash
# Says "Hey Iris" to the app that emulator-chat.sh left installed, while another app is on the screen, and waits for the
# spoken answer. The voice is a robot's, so this says nothing about how well Jarvis hears a person, or about the battery.
set -euo pipefail
package=$1
out=$2
. "$(dirname "$0")/emulator-lib.sh"
trap 'cp call.log "$out/" 2> /dev/null || true; adb logcat -d -s JarvisCalls JarvisVoice TestVoice AndroidRuntime ActivityManager > "$out/call-log.txt" || true; adb shell dumpsys battery reset || true' EXIT

open_app() { adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"; }
notes() { adb shell dumpsys notification --noredact | grep -A60 "pkg=$package" | grep -oE 'android\.(title|text|bigText)=.*' || true; }
wait_note() {
  local deadline=$((SECONDS + ${2:-30}))
  while ((SECONDS < deadline)); do
    if notes | grep -q "$1"; then echo "Notification: $1"; return 0; fi
    sleep 1
  done
  echo "Never saw the notification: $1" >&2; notes >&2; shot failure-call; return 1
}

adb shell am force-stop "$package"
adb shell cmd connectivity airplane-mode disable
adb shell pm grant "$package" android.permission.RECORD_AUDIO
adb shell pm grant "$package" android.permission.POST_NOTIFICATIONS
adb logcat -c
open_app
wait_free 120
open_menu
open_page 'Settings'
open_part 'I don’t listen for my name\.'
tap 'Listen for my name \(6.MB\)'
wait_for 'text="Screen on or charging"' 120
shot c1-settings
to_chat
# Being called works without a connection.
adb shell cmd connectivity airplane-mode enable
wait_for 'text="Say “Hey Iris”"' 60
shot c2-waits

espeak-ng -v en-gb -s 150 -w call.wav 'Hey Iris. What is the capital of Italy?'
rm -f call-now
"$RUNNER_TEMP/speak/bin/python" .github/scripts/speak.py "$ANDROID_HOME/emulator/lib" call.wav call-now 1 > call.log 2>&1 &
speaker=$!
trap 'kill "$speaker" 2> /dev/null || true; cp call.log "$out/" 2> /dev/null || true; adb logcat -d -s JarvisCalls JarvisVoice TestVoice AndroidRuntime ActivityManager > "$out/call-log.txt" || true; adb shell dumpsys battery reset || true' EXIT
sleep 5

adb shell input keyevent KEYCODE_HOME
wait_note 'Say “Hey Iris”'
adb shell dumpsys activity services "$package" | grep -A25 CallService | grep -E 'isForeground|foregroundServiceType|types=' | head -3
kill -0 "$speaker"
called=
for _ in 1 2 3; do
  touch call-now
  if wait_note 'Iris is busy' 20; then called=yes; break; fi
done
[ -n "$called" ] || { cat call.log; echo "Iris never noticed that she was called." >&2; exit 1; }
shot c3-called-from-home
wait_note 'Rome' 420
adb logcat -d -s TestVoice:I | grep -q 'say .*Rome' || { echo "The answer was not spoken." >&2; exit 1; }
adb shell input keyevent KEYCODE_HOME
# Nobody goes on talking, so she waits to be called again.
wait_note 'Say “Hey Iris”' 60

# In a pocket the microphone is off.
adb shell dumpsys battery unplug
adb shell input keyevent KEYCODE_SLEEP
wait_note 'I’m not listening' 20
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
wait_note 'Say “Hey Iris”' 20
adb shell dumpsys battery reset

open_app
wait_for 'text="[^"]*Rome' 30
shot c4-answer-in-the-chat
open_menu
open_page 'Settings'
open_part 'I listen for my name\.'
tap 'Don’t listen'
sleep 3
if adb shell dumpsys activity services "$package" | grep -q 'CallService'; then echo "It still listens after being switched off." >&2; exit 1; fi
no_crash "$package"
echo "Emulator call test passed."
