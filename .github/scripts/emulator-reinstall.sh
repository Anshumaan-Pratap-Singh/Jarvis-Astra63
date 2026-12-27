#!/usr/bin/env bash
# Deletes Jarvis and installs him again. His memories and notes have to come back from Android's backup by themselves.
# Runs after emulator-notes.sh, which has left some. Android's own test transport stands in for the owner's Google account.
set -euo pipefail
apk=$1
package=$2
out=$3
here=$(dirname "$0")
. "$here/emulator-lib.sh"
trap 'adb logcat -d -s AndroidRuntime Memory BackupManagerService PFTBT BackupRestoreController LocalTransport > "$out/reinstall-log.txt" || true' EXIT

to_chat
# Leaving Jarvis writes down what is new.
adb shell input keyevent KEYCODE_HOME; sleep 8
adb shell bmgr enable true
adb shell bmgr transport com.android.localtransport/.LocalTransport
adb shell bmgr autorestore true
back_up() { # whether the phone can encrypt it
  adb shell settings put secure backup_local_transport_parameters "is_encrypted=$1"
  adb shell bmgr backupnow "$package" | tee "$out/backup-$1.txt"
}
again() {
  adb uninstall "$package"
  adb install "$apk"
  adb logcat -b all -c
  adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity"
  wait_for 'text="Hello, I’m Saraswati\."' 60
  sleep 45; shot "$1"
  open_menu; open_page 'Memories'
  if dump | grep -q 'text="List"'; then tap 'List'; sleep 2; fi
  shot "$1-memories"
}

back_up true
grep -q "$package with result: Success" "$out/backup-true.txt" || { echo "Android made no backup." >&2; exit 1; }
again r1-back
tap 'Tasks'; wait_for 'text="[^"]*(C|c)all the bank' 30; shot r2-tasks; go_back
no_crash "$package"

# On a phone that can't encrypt the backup, nothing may leave it.
to_chat; adb shell input keyevent KEYCODE_HOME; sleep 8
adb shell bmgr wipe com.android.localtransport/.LocalTransport "$package"
back_up false
again r3-without
if dump | grep -qi 'bank\|Sourdough'; then echo "It was backed up without encryption." >&2; exit 1; fi
no_crash "$package"
echo "Emulator reinstall test passed."
