# Shared helpers. Expects $out to name the screenshot folder.
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true; adb exec-out cat /sdcard/ui.xml 2>/dev/null || true; }
shot() { adb exec-out screencap -p > "$out/$1.png"; }
wait_for() {
  local deadline=$((SECONDS + ${2:-30}))
  while ((SECONDS < deadline)); do
    if dump | grep -qE "$1"; then echo "Saw: $1"; return 0; fi
    sleep 1
  done
  echo "Never saw: $1" >&2; shot failure; dump > "$out/failure.xml"; return 1
}
tap() {
  local bounds
  bounds=$(dump | grep -oE "<node[^>]* text=\"$1\"[^>]*>" | head -1 | grep -oE 'bounds="[^"]*"' | grep -oE '[0-9]+' | tr '\n' ' ') || true
  read -r x1 y1 x2 y2 <<< "$bounds"
  adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
}

# Drags the page up until the text is on screen.
scroll_to() {
  for _ in $(seq 12); do
    if dump | grep -qE "text=\"$1\""; then return 0; fi
    adb shell input swipe 500 1500 500 900 400
  done
  echo "Never scrolled to: $1" >&2; shot failure; return 1
}
type_message() { tap 'Message'; adb shell input text "${1// /%s}"; tap 'Send'; }
no_crash() {
  if adb logcat -d -b crash | grep -q "$1"; then adb logcat -d -b crash > "$out/crash.txt"; echo "The app crashed." >&2; return 1; fi
}
