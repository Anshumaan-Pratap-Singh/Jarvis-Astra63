"""Reads a raw screen from `adb exec-out screencap`, prints a small copy that can be read back from the log, and fails
when nobody stands on the stage: the character is a layer of the screen of his own, which no list of views shows.
Usage: peek.py NAME [LEAST], where LEAST is how many different colours his place must have."""
import base64, struct, sys, zlib

raw = sys.stdin.buffer.read()
wide, high = struct.unpack("<II", raw[:8])
start = len(raw) - wide * high * 4
step = 5
small = bytearray()
for y in range(0, high - step, step):
    line = raw[start + y * wide * 4:start + (y + 1) * wide * 4]
    for x in range(0, wide - step, step):
        small += line[x * 4:x * 4 + 3]
across = len(range(0, wide - step, step))
print(f"PEEK {sys.argv[1]} {across} {base64.b64encode(zlib.compress(bytes(small), 9)).decode()}")
colours = set()
for y in range(high // 8, high * 4 // 10, 4):
    for x in range(wide // 4, wide * 3 // 4, 4):
        at = start + (y * wide + x) * 4
        colours.add(tuple(part >> 4 for part in raw[at:at + 3]))
least = int(sys.argv[2]) if len(sys.argv) > 2 else 40
print(f"{len(colours)} colours where the character stands")
sys.exit(0 if len(colours) >= least else f"Nobody stands on the stage: only {len(colours)} colours")
