"""Checks that the single files on Hugging Face are the ones in sherpa-onnx's release, and prints what the app must verify."""
import hashlib
import os
import tarfile
import time
import urllib.request

import sherpa_onnx as so

NAME = "sherpa-onnx-supertonic-3-tts-int8-2026-05-11"
HF = f"https://huggingface.co/csukuangfj2/{NAME}/resolve/cca5a0e6c96e1d2c720986bf7e75fcc81dee3ae4/"
FILES = ["vector_estimator.int8.onnx", "text_encoder.int8.onnx", "vocoder.int8.onnx", "duration_predictor.int8.onnx", "voice.bin", "unicode_indexer.bin", "tts.json"]

urllib.request.urlretrieve(f"https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/{NAME}.tar.bz2", "a.tar.bz2")
with tarfile.open("a.tar.bz2") as archive:
    archive.extractall(".", filter="data")
print(open(f"{NAME}/LICENSE").read()[:1200])
for name in FILES:
    urllib.request.urlretrieve(HF + name, "one")
    theirs, ours = (hashlib.sha256(open(p, "rb").read()).hexdigest() for p in ("one", f"{NAME}/{name}"))
    print(name, os.path.getsize("one"), theirs, "same" if theirs == ours else "DIFFERENT")

d = NAME
model = so.OfflineTtsSupertonicModelConfig(
    duration_predictor=f"{d}/duration_predictor.int8.onnx", text_encoder=f"{d}/text_encoder.int8.onnx", vector_estimator=f"{d}/vector_estimator.int8.onnx",
    vocoder=f"{d}/vocoder.int8.onnx", tts_json=f"{d}/tts.json", unicode_indexer=f"{d}/unicode_indexer.bin", voice_style=f"{d}/voice.bin",
)
started = time.perf_counter()
tts = so.OfflineTts(so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(supertonic=model, num_threads=2, provider="cpu")))
print(f"loads in {time.perf_counter() - started:.1f} s, {tts.sample_rate} Hz, {tts.num_speakers} speakers")
for text in ("Sure.", "Rain is likely until about nine,", "It costs £4.50, or 20% less on 3rd May at 7:30 p.m.", "Dr Smith’s café — “naïve” π ≈ 3.14, x² + y², 25°C.",
             "Rain is likely until about nine, and then it should clear. You have one thing left on your list, and it can wait until tomorrow."):
    for steps in (3, 5, 8):
        how = so.GenerationConfig()
        how.sid, how.num_steps = 9, steps
        how.extra["lang"] = "en"
        parts, started = [], time.perf_counter()
        audio = tts.generate(text, how, lambda samples, progress: parts.append((round(time.perf_counter() - started, 2), len(samples))) or 1)
        took, loud = time.perf_counter() - started, [i for i, s in enumerate(audio.samples) if abs(s) > 0.01]
        print(f"{steps} steps, {took:.2f} s for {len(audio.samples) / audio.sample_rate:.2f} s, silence before {loud[0] / audio.sample_rate:.2f} after "
              f"{(len(audio.samples) - loud[-1]) / audio.sample_rate:.2f}, parts {parts}: {text}")
