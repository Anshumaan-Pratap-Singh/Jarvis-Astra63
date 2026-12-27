#!/usr/bin/env bash
# Uses the notes as the owner would: tasks, tables and numbers by asking, a sketch, the words in a picture, and passages
# that are marked in a PDF with text and in one that was scanned.
set -euo pipefail
apk=$1
package=$2
out=$3
here=$(dirname "$0")
. "$here/emulator-lib.sh"
trap 'adb logcat -d -s AndroidRuntime libc DEBUG > "$out/notes-log.txt" || true; adb logcat -d -b crash > "$out/notes-crash.txt" || true' EXIT
# Draws a finger over a part of something. The numbers are parts of its width and height.
draw() { # what x1 y1 x2 y2
  local bounds
  bounds=$(dump | grep -oE "<node[^>]* content-desc=\"$1\"[^>]*>" | head -1 | grep -oE 'bounds="[^"]*"' | grep -oE '[0-9]+' | tr '\n' ' ')
  [[ -n $bounds ]] || { echo "Nothing to draw on: $1" >&2; shot failure; return 1; }
  adb shell input swipe $(python3 -c "
import sys
a, b, c, d, *p = map(float, sys.argv[1:])
print(*(round(v) for v in (a + (c - a) * p[0], b + (d - b) * p[1], a + (c - a) * p[2], b + (d - b) * p[3])))" $bounds "$2" "$3" "$4" "$5") 700
  sleep 1
}
# The same on a page of A4 that lies in the middle of its place.
mark() { # what x1 y1 x2 y2
  local bounds
  bounds=$(dump | grep -oE "<node[^>]* content-desc=\"$1\"[^>]*>" | head -1 | grep -oE 'bounds="[^"]*"' | grep -oE '[0-9]+' | tr '\n' ' ')
  [[ -n $bounds ]] || { echo "No page: $1" >&2; shot failure; return 1; }
  adb shell input swipe $(python3 -c "
import sys
a, b, c, d, *p = map(float, sys.argv[1:])
w = min(c - a, (d - b) * 595 / 842)
h = w * 842 / 595
x, y = (a + c - w) / 2, (b + d - h) / 2
print(*(round(v) for v in (x + w * p[0], y + h * p[1], x + w * p[2], y + h * p[3])))" $bounds "$2" "$3" "$4" "$5") 900
  sleep 1
}
add_file() { # name
  tap 'Write a note'; sleep 2
  scroll_to 'Add a PDF or a picture instead'; tap 'Add a PDF or a picture instead'
  sleep 4
  # The picker begins with what is recent, and that isn't always there yet.
  if ! dump | grep -q "text=\"$1\""; then tap 'Show roots'; sleep 2; tap 'Downloads'; fi
  wait_for "text=\"$1\"" 60; sleep 2; tap "$1"; sleep 2
}
# Pushes a row to the left, one that holds the second, until the first is on screen.
sideways_to() { # what beside
  local at
  scroll_to "$2"
  at=$(place "$2") || return 1
  for _ in $(seq 12); do
    if dump | grep -qE "text=\"$1\""; then return 0; fi
    adb shell input swipe 900 "${at#* }" 350 "${at#* }" 500
    sleep 1
  done
  echo "Never pushed to: $1" >&2; shot failure; return 1
}
says() { wait_for "text=\"$1" "${2:-60}"; }

adb push "$here/notes/receipt.png" "$here/notes/limits.pdf" /sdcard/Download/
adb shell content call --uri content://media --method scan_volume --arg external_primary > /dev/null || true
with_model "$apk"

type_message 'Log my weight as 74 kg yesterday'
says '[^"]*Logged: weight, 74 kg'
type_message 'Log my weight as 72.4 kg'
says '[^"]*Before that it was 74 kg'
type_message 'Show me a chart of my weight'
says '[^"]*It went from 74 kg'
shot n1-chart
type_message 'Add a task to call the bank tomorrow'
says '[^"]*(C|c)all the bank'
type_message 'Make a table of my open tasks'
says '[^"]*Call the bank'
shot n2-table
type_message 'Give me a rundown of my week'
says '[^"]*Your rundown of'
shot n3-rundown
no_crash "$package"

open_menu; open_page 'Memories'
# The cells need a moment to gather into a brain.
if dump | grep -q 'text="List"'; then sleep 12; shot n4-brain; tap 'List'; sleep 2; fi
shot n4-memories
# Said after midnight and before four, "tomorrow" is the day that has just begun.
tap 'Tasks'; if [ "$(adb shell date +%H | tr -d '\r')" -lt 4 ]; then says 'Due (today|tomorrow)'; else says 'Due tomorrow'; fi; shot n5-tasks; go_back
sideways_to 'Calendar' 'Tasks'; tap 'Calendar'; sleep 2; shot n6-calendar; go_back

tap 'Write a note'; sleep 2
sideways_to 'Sketch' 'Bold'; tap 'Sketch'
wait_for 'content-desc="Drawing area"'
draw 'Drawing area' 0.2 0.2 0.7 0.4
tap 'Arrow'; draw 'Drawing area' 0.2 0.6 0.8 0.6
tap 'Box'; draw 'Drawing area' 0.3 0.7 0.6 0.9
shot n7-sketch
tap 'Save sketch'; sleep 2
wait_for 'content-desc="Sketch"'
shot n8-sketch-in-a-note
scroll_to 'Save note'; tap 'Save note'
says 'Noted\.' 120
no_crash "$package"

add_file receipt.png
says 'Read the words in it[^"]*'; tap 'Read the words in it[^"]*'
says '[^"]*Sourdough' 400
shot n9-picture
tap 'Save picture'
says 'Added the picture\.'
no_crash "$package"

add_file limits.pdf
says 'Added limits\.pdf\.'
scroll_to '(limits|[^"]*A sequence has[^"]*)'; tap '(limits|[^"]*A sequence has[^"]*)'; sleep 2
scroll_to 'Read and mark it'; tap 'Read and mark it'
wait_for 'content-desc="Page 1 of 2"' 60; sleep 3
# "sequence has at most" is in the second line, whose letters stand 162 points below the top.
mark 'Page 1 of 2' 0.2 0.187 0.5 0.187
says 'sequence has at[^"]*' 20
shot n10-marked
tap 'Keep this passage'; sleep 2
tap 'Next page'
wait_for 'content-desc="Page 2 of 2"' 60; sleep 3
mark 'Page 2 of 2' 0.07 0.2 0.75 0.31
says '[^"]*ferry leaves at 07:45[^"]*' 60
shot n11-scanned
tap 'Keep this passage'; sleep 2
tap 'Page before'; sleep 3
shot n12-kept
tap 'Back'; sleep 2
says '[^"]*sequence has at'
no_crash "$package"
echo "Emulator notes test passed."
