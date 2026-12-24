"""Times the characters' voices, as they were downloaded and with the quicker copy that the app makes (QuickVoice).

Usage: voice-speed.py FOLDER, filled by "measure voices FOLDER".
"""
import collections
import json
import os
import statistics
import sys
import time

import numpy as np
import onnxruntime
import sherpa_onnx

FOLDER = sys.argv[1]
SENTENCES = [
    "Here are three,",
    "It takes about four minutes to boil an egg.",
    "The Karush Kuhn Tucker conditions tell you when a point is the best one that all of the rules allow.",
]


def file(name):
    return next(os.path.join(FOLDER, one) for one in os.listdir(FOLDER) if one.endswith("-" + name))


def voice(estimator, threads):
    return sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(
        supertonic=sherpa_onnx.OfflineTtsSupertonicModelConfig(
            duration_predictor=file("duration_predictor.int8.onnx"), text_encoder=file("text_encoder.int8.onnx"), vector_estimator=estimator,
            vocoder=file("vocoder.int8.onnx"), tts_json=file("tts.json"), unicode_indexer=file("unicode_indexer.bin"), voice_style=file("voice.bin"),
        ), num_threads=threads)))


def say(engine, text):
    """How long it took, and how long it sounds, in seconds."""
    how = sherpa_onnx.GenerationConfig()
    how.sid, how.speed, how.num_steps, how.extra = 0, 1.0, 8, {"lang": "en", "seed": "7"}
    began = time.perf_counter()
    sound = engine.generate(text, how)
    return time.perf_counter() - began, len(sound.samples) / sound.sample_rate


def where(estimator, threads):
    """What one step of a sentence spends its time on, in milliseconds."""
    options = onnxruntime.SessionOptions()
    options.intra_op_num_threads, options.enable_profiling, options.log_severity_level = threads, True, 3
    options.profile_file_prefix = os.path.join(FOLDER, "profile")
    session = onnxruntime.InferenceSession(estimator, options)
    noise = np.random.default_rng(0)
    shapes = dict(noisy_latent=(1, 144, 46), text_emb=(1, 256, 48), style_ttl=(1, 50, 256))
    given = {name: noise.standard_normal(shape).astype(np.float32) * .3 for name, shape in shapes.items()}
    given |= dict(latent_mask=np.ones((1, 1, 46), np.float32), text_mask=np.ones((1, 1, 48), np.float32))
    given |= dict(current_step=np.array([1], np.float32), total_step=np.array([8], np.float32))
    runs = 12
    for _ in range(runs):
        session.run(None, given)
    spent = collections.Counter()
    with open(session.end_profiling()) as profile:
        for event in json.load(profile):
            if event.get("cat") == "Node" and event["name"].endswith("_kernel_time"):
                spent[event["args"]["op_name"]] += event["dur"] / 1000 / runs
    return sum(spent.values()), ", ".join(f"{name} {ms:.1f}" for name, ms in spent.most_common(8))


kinds = {"downloaded": file("vector_estimator.int8.onnx"), "quicker": os.path.join(FOLDER, "voice-quick.onnx")}
with open("/proc/cpuinfo") as cpu:
    features = set(next((line for line in cpu if line.startswith("Features")), "").split())
print("Instructions for whole numbers:", ", ".join(sorted(features & {"asimddp", "i8mm", "bf16", "asimdhp", "sve", "sve2"})) or "unknown")
print("\n| Threads | Speech | " + " | ".join(kinds) + " |\n|---|---|" + "---|" * len(kinds))
for threads in (1, 2, 3, 4):
    engines = [voice(estimator, threads) for estimator in kinds.values()]
    for text in SENTENCES:
        for engine in engines:
            say(engine, text)
        times = [statistics.median(say(engine, text)[0] for _ in range(5)) for engine in engines]
        print(f"| {threads} | {say(engines[0], text)[1]:.1f} s | " + " | ".join(f"{one:.2f} s" for one in times) + " |", flush=True)
print()
for threads in (1, 3):
    for name, estimator in kinds.items():
        whole, parts = where(estimator, threads)
        print(f"- One step, {name}, {threads} threads: {whole:.0f} ms. {parts}", flush=True)
