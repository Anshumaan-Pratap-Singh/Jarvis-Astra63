"""Writes the quiet noise of a room for ever: numbers of 16 bits, one after another."""
import random
import struct
import sys

while True:
    sys.stdout.buffer.write(struct.pack("<1600h", *(random.randint(-20, 20) for _ in range(1600))))
