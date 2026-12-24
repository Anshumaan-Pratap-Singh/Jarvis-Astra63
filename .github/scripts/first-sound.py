"""Reads `adb shell dumpsys audio` and says how long after a moment the next sound began.
Usage: first-sound.py HH:MM:SS.mmm"""
import re, sys


def ms(text):
    hours, minutes, seconds, rest = re.match(r"(\d+):(\d+):(\d+)[:.](\d{3})", text).groups()
    return ((int(hours) * 60 + int(minutes)) * 60 + int(seconds)) * 1000 + int(rest)


asked = ms(sys.argv[1])
report = sys.stdin.read()
starts = [ms(time) for time in re.findall(r"\d\d-\d\d (\S+) player piid:\d+ event:started", report)]
after = [start - asked for start in starts if start > asked]
if after:
    print(f"The first sound came {min(after) / 1000:.2f} s after the question.")
else:
    print("No sound after the question. The last events:")
    print("\n".join([line for line in report.splitlines() if "piid:" in line][-12:]))
