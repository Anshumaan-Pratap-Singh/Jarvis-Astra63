#!/usr/bin/env bash
# Downloads the British voice and tries it. The emulator has no suitable graphics chip, so this proves that Jarvis
# says why the voice can't be used and carries on with the phone's voice. How it sounds needs a real phone.
set -euo pipefail
package=$1
out=$2
. "$(dirname "$0")/emulator-lib.sh"
trap 'adb logcat -d -s JarvisVoice TestVoice AndroidRuntime libc DEBUG > "$out/british-log.txt" || true' EXIT

adb shell am force-stop "$package"
adb logcat -c
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_for 'text="Gemma 4 E2B"' 60
adb shell input keyevent KEYCODE_BACK
wait_for 'text="Menu"'
tap 'Menu'
wait_for 'text="Settings"'
tap 'Settings'
scroll_to 'Download the British voice \([0-9]+ MB\)'
tap 'Download the British voice \([0-9]+ MB\)'
wait_for 'text="Remove the British voice"' 300
shot british-ready
tap 'Hear the voice'
wait_for 'text="Using [^"]*"' 400
dump | grep -oE 'text="Using [^"]*"'
shot british-tried
adb logcat -d -s JarvisVoice:I
sleep 10
# Only the voice's own process may crash.
adb logcat -d -b crash > "$out/british-crash.txt"
if grep -E '>>> |Process: ' "$out/british-crash.txt" | grep -v ':voice'; then echo "The app crashed." >&2; exit 1; fi
adb logcat -b crash -c
echo "Emulator British voice test passed."
