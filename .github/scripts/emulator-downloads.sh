#!/usr/bin/env bash
# Closes the app during a real download, ends it, and checks that the download goes on without it both times.
set -euo pipefail
apk=$1
package=$2
out=$3
mkdir -p "$out"

. "$(dirname "$0")/emulator-lib.sh"

adb uninstall "$package" > /dev/null 2>&1 || true
adb install "$apk"
adb shell pm grant "$package" android.permission.POST_NOTIFICATIONS
adb logcat -c

# What the notification says, such as 12. Nothing without one.
percent() { adb shell dumpsys notification --noredact | grep -A60 "pkg=$package" | grep -oE 'android.text=String \([0-9]+ %' | head -1 | grep -oE '[0-9]+' || true; }
goes_on() {
  local first now deadline=$((SECONDS + ${1:-90}))
  first=$(percent)
  while ((SECONDS < deadline)); do
    now=$(percent)
    if [[ -n $now ]] && ((now > ${first:-0})); then echo "It went on: ${first:-nothing} to $now %"; return 0; fi
    # A fast connection may finish it between two looks.
    if adb shell dumpsys notification --noredact | grep -q 'is ready'; then echo "It has finished."; return 0; fi
    sleep 2
  done
  echo "The download stood still at ${now:-nothing} %" >&2
  # The settings come first and are long. What says why the job waits comes after them.
  adb shell dumpsys jobscheduler "$package" | sed -n '/Registered [0-9]* jobs/,$p' | grep -E -A45 "JOB #|Pending|Active jobs|Job history|$package" | head -150 >&2
  adb shell dumpsys activity exit-info "$package" | head -30 >&2
  return 1
}

adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_for 'text="Choose a model"' 60
tap 'Choose a model'
wait_for 'text="Gemma 4 E4B"' 20
tap 'Gemma 4 E4B'
sleep 1
label=$(dump | grep -oE 'text="Download \([^"]*' | head -1 | sed 's/text="//; s/[().]/\\&/g')
tap "$label"
wait_for 'text="[1-9][0-9]*%"' 120
shot 7-before-closing

# Swiped away from the recent apps.
adb shell input keyevent KEYCODE_HOME
sleep 1
task=$(adb shell am stack list | grep "$package" | grep -oE 'taskId=[0-9]+' | head -1 | cut -d= -f2)
adb shell am stack remove "$task"
sleep 3
if adb shell am stack list | grep -q "$package"; then echo "It wasn't closed." >&2; exit 1; fi
goes_on 90
adb shell cmd statusbar expand-notifications; sleep 2; shot 7a-closed; adb shell cmd statusbar collapse

# Android ends the whole process, as it does when memory runs out.
before=$(adb shell pidof "$package")
adb shell su 0 kill -9 "$before"
sleep 2
goes_on 180
after=$(adb shell pidof "$package")
[[ $before != "$after" ]] || { echo "It was never ended." >&2; exit 1; }

# The owner opens it, sees how far it is, and can still stop it.
adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
wait_for 'text="Choose a model"' 60
tap 'Choose a model'
wait_for 'text="Pause download"' 60
shot 7b-opened-again
tap 'Pause download'
wait_for 'text="Resume download"' 30
if adb shell dumpsys jobscheduler "$package" | grep -q 'DownloadJob' && [[ -n $(percent) ]]; then echo "It goes on after the owner stopped it." >&2; exit 1; fi

no_crash "$package"
echo "Downloads go on without the app."
