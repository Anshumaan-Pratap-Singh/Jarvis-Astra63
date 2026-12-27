#!/usr/bin/env bash
# Lets the app run its own speed test and looks at the result. The numbers mean nothing on an emulator, which has no
# graphics chip. What counts is that every place is reached, measured and left again.
set -euo pipefail
package=$1
out=$2

. "$(dirname "$0")/emulator-lib.sh"

adb shell am force-stop "$package"
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
sleep 45
to_chat
open_menu
open_page 'Settings'
open_part 'I can measure how smoothly I run[^"]*'
nudge
tap 'Open the speed test'
wait_for 'text="Start"' 20
shot speed-1-before
tap 'Start'
sleep 12; shot speed-2-running
wait_for 'text="Test again"' 240
shot speed-3-result
dump | grep -oE 'text="[^"]+"' | tail -90
for place in Home Speaking Thinking Menu Pages Scrolling Memories; do dump | grep -q "text=\"$place\"" || { echo "Not measured: $place" >&2; exit 1; }; done
dump | grep -q 'text="Busiest: [^"]*%' || { echo "The numbers don't fit on one screen." >&2; exit 1; }
no_crash "$package"

# Stopping it half way leaves everything as it was.
tap 'Test again'
sleep 6
adb shell input keyevent KEYCODE_BACK
wait_for 'text="Start"' 20
to_chat
sleep 3; peek after-speed-test 0
no_crash "$package"
echo "Emulator speed test passed."
