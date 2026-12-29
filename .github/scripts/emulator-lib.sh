# Shared helpers. Expects $out to name the screenshot folder, if there are to be any.
[[ -z ${out:-} ]] || mkdir -p "$out"
# What is on the screen now, or nothing when it never rests. The old answer has to go first, or it would be read again.
dump() {
  local try screen
  for try in 1 2 3; do
    adb shell 'rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml' >/dev/null 2>&1 || true
    screen=$(adb exec-out cat /sdcard/ui.xml 2>/dev/null) || true
    if [[ $screen == *'<node'* ]]; then printf '%s\n' "$screen" || true; return 0; fi
  done
  return 0
}
shot() { adb exec-out screencap -p > "$out/$1.png"; }
# The character is drawn on a layer that the list of views knows nothing about, so look at the picture itself.
peek() {
  if adb exec-out screencap | python3 "$(dirname "$0")/peek.py" "$@"; then return 0; fi
  # Whether he is only late says a lot about why.
  sleep 15; adb exec-out screencap | python3 "$(dirname "$0")/peek.py" "$1-later" 0 || true
  { adb logcat -d -s Face; adb shell dumpsys SurfaceFlinger --list | grep -i 'jarvis\|Character'; } >&2 || true
  return 1
}
wait_for() {
  local deadline=$((SECONDS + ${2:-30}))
  while ((SECONDS < deadline)); do
    if dump | grep -qE "$1"; then echo "Saw: $1"; return 0; fi
    sleep 1
  done
  echo "Never saw: $1" >&2; shot failure; peek failure 0 || true; dump > "$out/failure.xml"
  echo "On the screen:" >&2; grep -oE '(text|content-desc)="[^"]+"' "$out/failure.xml" | tail -40 >&2 || true
  echo "Lately:" >&2; { adb logcat -d -s nativeloader | grep -v InitDefault | tail -8; adb logcat -d -b crash | grep -E 'signal|Abort|name:|FATAL|Exception|#0[0-9] ' | tail -25; adb logcat -d -s Page Memory | tail -30; adb logcat -d -s Face ActivityManager AndroidRuntime | grep -i 'jarvis\|Face' | tail -15; } >&2 || true
  return 1
}
# Where the middle of something with these words is, either on screen or as its label for a screen reader.
place() {
  local bounds screen try
  # One look can come while the screen is being built.
  for try in 1 2 3; do
    screen=$(dump)
    bounds=$(grep -oE "<node[^>]* (text|content-desc)=\"$1\"[^>]*>" <<< "$screen" | head -1 | grep -oE 'bounds="[^"]*"' | grep -oE '[0-9]+' | tr '\n' ' ') || true
    read -r x1 y1 x2 y2 <<< "$bounds" || true
    [[ -n $y2 ]] && break
    echo "Not there yet: $1" >&2
    sleep 1
  done
  if [[ -z $y2 ]]; then echo "Nothing to tap: $1. On the screen:" >&2; grep -oE '(text|content-desc)="[^"]+"' <<< "$screen" | tail -40 >&2 || true; shot failure; peek failure 0 >&2 || true; return 1; fi
  echo $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
}
tap() {
  local at
  at=$(place "$1") || return 1
  adb shell input tap $at
}

# Installs the app afresh and gives it a real language model.
with_model() {
  adb install -r "$1"
  adb logcat -b all -c
  adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
  wait_for 'text="Hello, I’m Saraswati\."' 60
  # An emulator that has only just started builds the screen anew once, 3 to 30 seconds after the app opens, and a touch
  # at that moment is lost. So let that pass first.
  sleep 45; adb logcat -d -s Face; peek home
  tap 'Choose a model'
  wait_for 'text="LFM3 1.7B"' 60
  tap 'LFM3 1.7B'
  wait_for 'text="Download \(989.MB\)"'
  tap 'Download \(989.MB\)'
  wait_for 'text="On this phone"' 600
  tap 'Talk to me'
  wait_free 180
}

# Drags the page until the text is on screen: first towards the end, and then back to the start, because a page that was
# still being built at the first look may have gone past it.
scroll_to() {
  local n
  for n in $(seq 50); do
    if dump | grep -qE "(text|content-desc)=\"$1\""; then return 0; fi
    if ((n <= 25)); then adb shell input swipe 500 1500 500 900 400; else adb shell input swipe 500 900 500 1500 400; fi
  done
  echo "Never scrolled to: $1. On the screen:" >&2; dump | grep -oE '(text|content-desc)="[^"]+"' | tail -40 >&2 || true
  shot failure; return 1
}
# Moves what was just found away from the bottom edge, where a message can lie on top of it.
nudge() { adb shell input swipe 500 1500 500 1050 400; sleep 1; }
# Jarvis keeps what it said at the bottom of the settings until it is closed.
close_message() { wait_for 'content-desc="Close this message"' "${1:-30}"; tap 'Close this message'; sleep 1; }
# Jarvis is free again once the wide button no longer says Stop.
wait_free() { wait_for 'text="(Talk|Mute)"' "${1:-120}"; }
type_message() {
  wait_free 60
  if ! dump | grep -q 'text="Send"\|content-desc="Stop writing"'; then tap 'Write'; fi
  wait_for 'content-desc="Message"'
  local words part try
  words=$(sed 's/[][\\.*^$+?(){}|]/\\&/g' <<< "$1")
  for try in 1 2 3; do
    tap 'Message'
    # Word by word, because Android drops keys that a busy emulator hasn't got round to for a while.
    for part in $1; do adb shell input text "$part%s"; sleep 0.7; done
    # It is still typing when the command returns. Now and then its keyboard adds a space or loses a word.
    if wait_for "text=\" *$words *\"" 40; then break; fi
    ((try < 3)) || return 1
    adb shell input keycombination 113 29; adb shell input keyevent KEYCODE_DEL; sleep 1
  done
  wait_for 'text="Send"'
  tap 'Send'
}
# Sheets slide in, so let them settle before tapping what is on them.
open_menu() { tap 'Menu'; wait_for 'content-desc="Settings(, [^"]*)?"'; sleep 1; }
# A picture in the menu is called by its name, and by how things stand there.
open_page() { tap "$1(, [^\"]*)?"; sleep 2; }
# Each setting is a sentence that the character says, and opens where it stands. Its label for a screen reader is the sentence.
open_part() { scroll_to "$1"; tap "$1"; sleep 2; }
go_back() { adb shell input keyevent KEYCODE_BACK; sleep 2; }
# Back to the character from wherever this is. Only there is a way to the menu.
to_chat() {
  local try
  for try in 1 2 3 4; do
    if dump | grep -q 'text="Menu"'; then return 0; fi
    go_back
  done
  echo "Never got back to the chat" >&2; shot failure; return 1
}
no_crash() {
  if adb logcat -d -b crash | grep -q "$1"; then adb logcat -d -b crash > "$out/crash.txt"; echo "The app crashed." >&2; tail -90 "$out/crash.txt" | cut -c1-300 >&2; return 1; fi
}

# Whether a film runs. Android lists what is on the screen only while it rests, so the loudspeaker is asked.
runs() { adb shell dumpsys audio | grep -E 'state:started.*CONTENT_TYPE_MOVIE' > /dev/null; }
wait_run() {
  local deadline=$((SECONDS + $1))
  while ((SECONDS < deadline)); do
    if runs; then echo "The film runs."; return 0; fi
    if ((SECONDS % 30 < 2)) && dump | grep -q 'no voice on this phone'; then break; fi
    sleep 1
  done
  echo "No film ever ran." >&2; shot failure; peek failure 0 || true; adb shell dumpsys audio | grep -E 'state:.*MediaPlayer|MediaPlayer.*state:' | tail -5 >&2 || true; no_crash "$package"; return 1
}

# The emulator stops taking sound when nothing has listened for a while. Then its microphone begins again, for apps that listen from then on.
restart_microphone() {
  local tools=${ANDROID_HOME:?} python=${RUNNER_TEMP:?}/python/bin/python recorder
  pkill -f microphone.py || true
  rm -f "$MICROPHONE"/*
  adb root > /dev/null && adb wait-for-device
  adb shell tinycap /data/local/tmp/room.wav -D 0 -d 0 -c 1 -r 16000 -b 16 -T 8 > /dev/null &
  recorder=$!
  sleep 2
  nohup "$python" .github/scripts/microphone.py "$tools/emulator/lib/emulator_controller.proto" "$MICROPHONE" >> microphone.log 2>&1 &
  wait "$recorder" || true
  adb unroot > /dev/null && adb wait-for-device
}

# Plays a recording into the emulator's microphone, through microphone.py. Apps hear it up to eight seconds later.
play() {
  local try
  for try in 1 2 3; do
    cp "$1" "$MICROPHONE/next" && mv "$MICROPHONE/next" "$MICROPHONE/$(basename "$1")"
    sleep 8
    if [ ! -e "$MICROPHONE/$(basename "$1")" ]; then return 0; fi
    echo "The microphone has stopped, so it begins again."
    restart_microphone
    # Whoever listened before still hears the old one.
    if dump | grep -q 'text="Mute"'; then end_talk; tap 'Talk'; wait_for 'text="Listening"' 60; fi
  done
  echo "The microphone has stopped for good." >&2; cat microphone.log >&2; return 1
}

# Jarvis goes on listening after a restart, so a test that failed while he did would spoil the next one.
end_talk() { if dump | grep -q 'text="Mute"'; then tap 'Mute'; wait_for 'text="Talk"' 30; fi; }
