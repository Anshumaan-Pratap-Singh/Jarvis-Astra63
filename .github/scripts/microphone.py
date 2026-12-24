"""The emulator's microphone: the quiet noise of a room, because Jarvis reports a microphone that is perfectly silent, and
every recording (WAV, 16 bits, one channel) that is put into FOLDER, which is removed as soon as it begins.
Something must be listening when this starts, or the emulator never passes the sound on. After that apps may come and go,
and they hear it up to eight seconds late.
Usage: microphone.py PROTO FOLDER, where PROTO is the emulator's own emulator_controller.proto. Needs grpcio-tools."""
import array
import importlib
import pathlib
import random
import subprocess
import sys
import tempfile
import time
import wave

import grpc

RATE = 16_000
STEP = RATE // 50  # A fiftieth of a second at a time.

proto, folder = map(pathlib.Path, sys.argv[1:])
made = tempfile.mkdtemp()
subprocess.run([sys.executable, "-m", "grpc_tools.protoc", f"-I{proto.parent}", f"--python_out={made}", f"--grpc_python_out={made}", proto.name], check=True)
sys.path.insert(0, made)
messages = importlib.import_module(proto.stem + "_pb2")
services = importlib.import_module(proto.stem + "_pb2_grpc")


def read(path):
    with wave.open(str(path)) as file:
        assert (file.getnchannels(), file.getsampwidth()) == (1, 2), "Only 16 bits and one channel"
        rate, sound = file.getframerate(), array.array("h", file.readframes(file.getnframes()))
    # The emulator doubles what it is given.
    return [sound[at * rate // RATE] // 2 for at in range(len(sound) * RATE // rate)]


def samples():
    """A step at a time, no faster than a room would give them, so that a recording is never far behind the noise."""
    due = time.monotonic()
    recording = []
    while True:
        if not recording:
            for path in sorted(folder.glob("*.wav"))[:1]:
                recording = read(path)
                path.unlink()
                print(f"{time.strftime('%X')} {path.name}, {len(recording) / RATE:.1f} s", flush=True)
        step, recording = recording[:STEP], recording[STEP:]
        yield [one + random.randint(-20, 20) for one in step + [0] * (STEP - len(step))]
        due = max(due + STEP / RATE, time.monotonic() - 1)
        time.sleep(max(0.0, due - time.monotonic()))


form = messages.AudioFormat(samplingRate=RATE, channels=messages.AudioFormat.Mono, format=messages.AudioFormat.AUD_FMT_S16)
with grpc.insecure_channel("localhost:8554") as channel:
    services.EmulatorControllerStub(channel).injectAudio(
        messages.AudioPacket(format=form, audio=array.array("h", step).tobytes()) for step in samples()
    )
