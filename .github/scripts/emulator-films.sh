#!/usr/bin/env bash
# Has two films made by the real models in the app that emulator-images.sh left installed: one from an image, and one with a
# story that the language model writes and the phone's voice tells. How long that takes here says nothing about a phone.
set -euo pipefail
package=$1
out=$2
. "$(dirname "$0")/emulator-lib.sh"
trap 'adb logcat -d -s AndroidRuntime libc DEBUG litert MediaCodec MPEG4Writer MediaPlayer JarvisVoice lowmemorykiller > "$out/films-log.txt" || true' EXIT
# Android lists what is on the screen only while it rests, so whether a film runs is asked of the loudspeaker.
runs() { adb shell dumpsys audio | grep -E 'state:started.*CONTENT_TYPE_MOVIE' > /dev/null; }
wait_run() {
  local deadline=$((SECONDS + $1))
  while ((SECONDS < deadline)); do if runs; then echo "The film runs."; return 0; fi; sleep 1; done
  echo "No film ever ran." >&2; shot failure; peek failure 0 || true; adb shell dumpsys audio | grep -E 'state:.*MediaPlayer|MediaPlayer.*state:' | tail -5 >&2 || true; no_crash "$package"; return 1
}

wait_note() {
  local deadline=$((SECONDS + $2))
  while ((SECONDS < deadline)); do if adb shell dumpsys notification --noredact | grep -q "$1"; then echo "Android says: $1"; return 0; fi; sleep 2; done
  echo "Android never said: $1" >&2; adb shell dumpsys notification --noredact | grep -E 'android.(title|text)=' | tail -20 >&2 || true; no_crash "$package"; return 1
}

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
# It runs by itself once he has said that it is there.
wait_run 1800
sleep 2; shot f2-alive
wait_for 'content-desc="Play the film"' 60
no_crash "$package"
tap 'Save to photos'
wait_for 'text="Saved"' 30

type_message 'Make a 12 second film about a lonely robot'
wait_for 'text="Scene 1 of [2-6]"' 900
shot f4-scene
# The rest is made while the owner looks at something else.
adb shell pm grant "$package" android.permission.POST_NOTIFICATIONS
adb shell input keyevent KEYCODE_HOME
wait_note 'is making your film' 60
adb shell input keyevent KEYCODE_SLEEP
wait_note 'Your film is ready' 3000
if adb shell dumpsys activity services "$package" | grep -q AwayService; then echo "It never let go of the phone." >&2; exit 1; fi
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_run 60
sleep 3; shot f5-story
wait_for 'content-desc="Play the film"' 120
no_crash "$package"
tap 'Save to photos'
wait_for 'text="Saved"' 30
adb pull /sdcard/Movies/Jarvis "$out/films"
[[ $(find "$out/films" -name '*.mp4' -size +200k | wc -l) == 2 ]] || { echo "The films were not saved." >&2; ls -la "$out/films" >&2; exit 1; }
tap 'Play the film'
wait_run 15
# The button is still where it was.
adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
sleep 2
if runs; then echo "The film can’t be paused." >&2; exit 1; fi
no_crash "$package"
open_menu
open_page 'Settings'
open_part 'I’m drawn by [^"]*'
scroll_to 'The last film took [^"]*'
dump | grep -oE 'text="The last film took[^"]*"'
to_chat
echo "Emulator films test passed."
