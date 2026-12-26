#!/usr/bin/env bash
# Starts Android 14 in a container on an ARM machine, where the phones' own APK runs as it does on a phone. The emulator only
# translates ARM code, and a fault there can be the translator's. There is no graphics chip and no microphone here.
set -euo pipefail
sudo apt-get update -qq
sudo apt-get install -y -qq adb > /dev/null
sudo modprobe binder_linux devices=binder,hwbinder,vndbinder
docker run -d --name phone --privileged -p 5555:5555 redroid/redroid@sha256:0a611199ba2e0b5d60af39b3327a517f6407231f4352114ed3bd3cbfe2be69aa \
  androidboot.redroid_width=1080 androidboot.redroid_height=2400 androidboot.redroid_dpi=420 androidboot.redroid_gpu_mode=guest \
  androidboot.redroid_net_ndns=1 androidboot.redroid_net_dns1=8.8.8.8 > /dev/null
export ANDROID_SERIAL=localhost:5555
echo "ANDROID_SERIAL=$ANDROID_SERIAL" >> "$GITHUB_ENV"
for _ in $(seq 60); do
  adb connect "$ANDROID_SERIAL" > /dev/null 2>&1 || true
  if [ "$(adb shell getprop sys.boot_completed 2> /dev/null | tr -d '\r')" = 1 ]; then break; fi
  sleep 3
done
if ! adb shell 'echo "Android $(getprop ro.build.version.release) on $(getprop ro.product.cpu.abilist)"'; then docker logs phone 2>&1 | tail -20; exit 1; fi
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true || true
