"""Feeds the emulator's microphone: quiet room noise, and a recording a few times whenever a marker file appears.

speak.py PROTO_FOLDER RECORDING.wav MARKER [TIMES]
"""
import random
import struct
import subprocess
import sys
import tempfile
import time
import wave
from pathlib import Path

import grpc

proto, recording, marker = Path(sys.argv[1]), sys.argv[2], Path(sys.argv[3])
times = int(sys.argv[4]) if len(sys.argv) > 4 else 3
stubs = tempfile.mkdtemp()
subprocess.run(
    [sys.executable, "-m", "grpc_tools.protoc", f"-I{proto}", f"--python_out={stubs}", f"--grpc_python_out={stubs}",
     "emulator_controller.proto"], check=True)
sys.path.insert(0, stubs)
import emulator_controller_pb2 as messages  # noqa: E402
import emulator_controller_pb2_grpc as service  # noqa: E402

with wave.open(recording) as file:
    assert file.getnchannels() == 1 and file.getsampwidth() == 2
    rate = file.getframerate()
    speech = file.readframes(file.getnframes())

step = rate // 50
layout = messages.AudioFormat(samplingRate=rate, channels=messages.AudioFormat.Mono, format=messages.AudioFormat.AUD_FMT_S16,
                              mode=messages.AudioFormat.MODE_REAL_TIME)


def noise():
    # A real microphone is never perfectly silent, and Jarvis reports one that is.
    return struct.pack(f"<{step}h", *(random.randint(-20, 20) for _ in range(step)))


def room():
    while True:
        while not marker.exists():
            yield noise()
        marker.unlink()
        for _ in range(times):
            print("Speaking.", flush=True)
            for start in range(0, len(speech), step * 2):
                yield speech[start:start + step * 2]
            for _ in range(12 * 50):
                yield noise()


def in_real_time(parts):
    # In the emulator's other mode the stream stalls after the first second.
    due = time.monotonic()
    for part in parts:
        yield messages.AudioPacket(format=layout, audio=part)
        due += 1 / 50
        time.sleep(max(0.0, due - time.monotonic()))


channel = grpc.insecure_channel("localhost:8554")
grpc.channel_ready_future(channel).result(timeout=30)
print("The microphone is connected.", flush=True)
service.EmulatorControllerStub(channel).injectAudio(in_real_time(room()))
