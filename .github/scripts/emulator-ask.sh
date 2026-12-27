#!/usr/bin/env bash
# Asks real questions, with and without a model. Every build must pass this before anyone installs it: a build that
# opened and spoke once crashed on the first question.
set -euo pipefail
apk=$1
package=$2
out=$3
. "$(dirname "$0")/emulator-lib.sh"
trap 'adb logcat -d -s JarvisVoice AndroidRuntime libc DEBUG > "$out/ask-log.txt" || true; adb logcat -d -b crash > "$out/ask-crash.txt" || true' EXIT
drawn() { wait_for 'content-desc="Close the picture"' "$1"; wait_free 120; sleep 2; shot "$2"; no_crash "$package"; }

mkdir -p "$out"
with_model "$apk"

type_message 'Plot x squared minus 3'
drawn 40 a1-graph
type_message 'Plot arc sign of x and never explain it'
drawn 40 a2-arcsine
wait_for 'text="Here’s arcsine x\."' 5
type_message 'Draw a random histogram'
drawn 40 a3-histogram

# A calendar of its own, with one thing in it tomorrow. The first question about it makes Android ask for the permission.
calendar='content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name=test&account_type=LOCAL'
adb shell "content insert --uri '$calendar' --bind account_name:s:test --bind account_type:s:LOCAL --bind name:s:test --bind calendar_displayName:s:Test --bind calendar_access_level:i:700 --bind ownerAccount:s:test --bind visible:i:1 --bind sync_events:i:1"
number=$(adb shell content query --uri content://com.android.calendar/calendars --projection _id | grep -oE '_id=[0-9]+' | tail -1 | cut -d= -f2)
begins=$(($(adb shell date +%s | tr -d '\r') / 86400 * 86400 + 86400 + 15 * 3600))
adb shell "content insert --uri content://com.android.calendar/events --bind calendar_id:i:$number --bind title:s:Dentist --bind eventLocation:s:Harley --bind dtstart:l:${begins}000 --bind dtend:l:$((begins + 3600))000 --bind eventTimezone:s:UTC"
type_message 'What is on my calendar tomorrow?'
wait_for 'text="(Allow|ALLOW)"' 60
tap '(Allow|ALLOW)'
# In the hours after midnight "tomorrow" is the day that has just begun, and he adds what comes next.
wait_for 'text="(You have one thing tomorrow: Dentist at|[^"]*The next thing is Dentist, tomorrow at) [^"]*Harley' 60
wait_free 120
shot a3b-calendar
no_crash "$package"

# Neither of these needs a model, so the answer is there at once.
type_message 'Do 5 plus 4'
wait_for 'text="5 \+ 4 = 9\."' 30
type_message 'What time is it in Tokyo?'
wait_for 'text="It’s [^"]* in Tokyo, [^"]*"' 30
shot a3c-sums
no_crash "$package"

type_message 'What is the capital of France?'
wait_for 'text="[^"]*Paris' 420
adb logcat -d -s Page
wait_free 180
shot a4-answer
no_crash "$package"
type_message 'Honestly I get really nervous before exams'
wait_for 'text="[^"]*I’ll remember this: You [^"]*nervous' 900
adb logcat -d -s Memory
shot a5-noticed
no_crash "$package"
echo "Emulator questions test passed."

# With a language model here, the speed test can measure him while he thinks.
"$(dirname "$0")/emulator-speed.sh" "$package" "$out"
