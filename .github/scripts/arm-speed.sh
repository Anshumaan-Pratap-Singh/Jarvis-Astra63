#!/usr/bin/env bash
# Asks a few questions with the characters' own voices and prints the speed report from the settings. It is a server's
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
open_menu
open_page 'Settings'
open_part 'I’m drawn by [^"]*'
for part in 'Last speech: ' 'Language model: ' 'Character: '; do scroll_to "$part[^\"]*"; dump | grep -oE "text=\"$part[^\"]*\""; done
adb logcat -d -s JarvisVoice Page
no_crash "$package"
