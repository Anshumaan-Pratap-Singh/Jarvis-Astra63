#!/usr/bin/env bash
# Starts the APKs that phones get on a real ARM processor, in a container with Android 14. The emulator only translates ARM
# code, so a fault there may be the translator's, and one here is the app's. It has no graphics chip.
# Usage: arm-start.sh FOLDER APK...
set -euo pipefail
out=$1; shift
package=dev.jarvis.astra63.compare
mkdir -p "$out"
sudo apt-get update -qq
sudo apt-get install -y -qq adb > /dev/null
sudo apt-get install -y -qq "linux-modules-extra-$(uname -r)" > /dev/null 2>&1 || true
if ! sudo modprobe binder_linux devices=binder,hwbinder,vndbinder; then
  uname -r; grep -i 'binder\|ASHMEM' "/boot/config-$(uname -r)" || true; find /lib/modules -name '*binder*'; apt-cache search linux-modules-extra | tail -5; lsmod | head; exit 1
fi
docker run -d --name phone --privileged -p 5555:5555 redroid/redroid:14.0.0_64only-latest \
  androidboot.redroid_width=1080 androidboot.redroid_height=2400 androidboot.redroid_dpi=420 androidboot.redroid_gpu_mode=guest > /dev/null
export ANDROID_SERIAL=localhost:5555
for _ in $(seq 60); do
  adb connect "$ANDROID_SERIAL" > /dev/null 2>&1 || true
  if [ "$(adb shell getprop sys.boot_completed 2> /dev/null | tr -d '\r')" = 1 ]; then break; fi
  sleep 3
done
adb shell getprop ro.build.version.release || { docker logs phone 2>&1 | tail -20; sudo dmesg | tail -20; exit 1; }
adb shell getprop ro.product.cpu.abilist

bad=0
for apk in "$@"; do
  name=$(basename "$apk" .apk)
  echo "== $name"
  adb uninstall "$package" > /dev/null 2>&1 || true
  adb install "$apk" | tail -1
  adb logcat -b all -c || true
  adb shell am start -W -n "$package/dev.jarvis.astra63.MainActivity" | grep -E 'Status|TotalTime'
  sleep 25
  adb exec-out screencap -p > "$out/arm-$name.png" || true
  if adb shell pidof "$package" > /dev/null && ! adb logcat -d -b crash | grep -q "$package"; then echo "It runs."; else echo "It died."; bad=1; adb logcat -d -b crash | tail -60; fi
  adb logcat -d | grep -E 'nativeloader|Face|AndroidRuntime' | tail -20
done
exit "$bad"
