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
adb install -r "$apk"
adb logcat -b all -c
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_for 'text="Hello, I’m Iris\."' 60
sleep 8; adb logcat -d -s Face; peek iris
tap 'Choose a model'
wait_for 'text="LFM3 1.7B"' 60
tap 'LFM3 1.7B'
wait_for 'text="Download \(989.MB\)"'
tap 'Download \(989.MB\)'
wait_for 'text="On this phone"' 600
tap 'Talk to Jarvis'
wait_free 180

type_message 'Plot x squared minus 3'
drawn 40 a1-graph
type_message 'Plot arc sign of x and never explain it'
drawn 40 a2-arcsine
wait_for 'text="Here’s arcsine x\."' 5
type_message 'Draw a random histogram'
drawn 40 a3-histogram
type_message 'What is the capital of France?'
wait_for 'text="[^"]*Paris' 420
wait_free 180
shot a4-answer
no_crash "$package"
type_message 'Honestly I get really nervous before exams'
wait_for 'text="[^"]*I’ll remember this: You [^"]*nervous' 600
shot a5-noticed
no_crash "$package"
echo "Emulator questions test passed."
