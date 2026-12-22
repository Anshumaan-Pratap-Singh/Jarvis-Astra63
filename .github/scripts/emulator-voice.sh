#!/usr/bin/env bash
# Checks the whole path from text to loudspeaker with a stand-in voice. Needs no downloads, so it fails fast.
set -euo pipefail
package=$1
out=$2
voice=$3
. "$(dirname "$0")/emulator-lib.sh"
trap 'adb logcat -d -s JarvisVoice TestVoice TextToSpeech AudioTrack AndroidRuntime > "$out/voice-log.txt" || true' EXIT

adb install "$voice"
adb shell settings put secure tts_default_synth dev.jarvis.testvoice
adb shell am force-stop "$package"
adb logcat -c
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_for 'text="Gemma 4 E2B"' 60
adb shell input keyevent KEYCODE_BACK
wait_for 'text="Menu"'
tap 'Menu'
wait_for 'text="Settings"'
tap 'Settings'
scroll_to 'Hear the voice'
tap 'Hear the voice'
wait_for 'text="Using your phone’s British voice, en-gb-test-male\."' 30
sleep 14
adb logcat -d -v time -s TestVoice:I JarvisVoice:W | tee "$out/voice-test.txt"
if grep -q 'The voice stopped' "$out/voice-test.txt"; then echo "The voice failed." >&2; shot failure; exit 1; fi
grep -q 'say .*while the rest is written\.' "$out/voice-test.txt" || { echo "The last words were never spoken." >&2; exit 1; }
[ "$(grep -c ' say ' "$out/voice-test.txt")" -ge 2 ] || { echo "It was not spoken in pieces." >&2; exit 1; }
no_crash "$package"
echo "Emulator voice test passed."
