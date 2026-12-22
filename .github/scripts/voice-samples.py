"""Reads one passage with several free offline voices, and times each one. Run by voices.yml, never by the app."""
import json
import os
import subprocess
import sys
import tarfile
import time
import urllib.request

import sherpa_onnx as so
import soundfile

BASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/"
OUT = "voice-samples"
TEXT = (
    "Good evening. It’s been a long day, so let’s keep this simple. Rain is likely until about nine, and then it should clear. "
    "You have one thing left on your list, and it can wait until tomorrow. Shall I set an alarm for half past seven?"
)
KOKORO = ["af_alloy", "af_aoede", "af_bella", "af_heart", "af_jessica", "af_kore", "af_nicole", "af_nova", "af_river", "af_sarah", "af_sky",
          "am_adam", "am_echo", "am_eric", "am_fenrir", "am_liam", "am_michael", "am_onyx", "am_puck", "am_santa",
          "bf_alice", "bf_emma", "bf_isabella", "bf_lily", "bm_daniel", "bm_fable", "bm_george", "bm_lewis"]
PICKED = ["af_heart", "af_bella", "af_nicole", "bf_emma", "am_michael", "bm_george", "bm_fable"]


def fetch(name):
    if not os.path.isdir(name):
        file = name + ".tar.bz2"
        urllib.request.urlretrieve(BASE + file, file)
        with tarfile.open(file) as archive:
            archive.extractall(".", filter="data")
        os.remove(file)
    return name


def size(folder, files):
    return round(sum(os.path.getsize(os.path.join(folder, f)) for f in files) / 1e6)


def engine(threads, **model):
    config = so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(num_threads=threads, provider="cpu", **model))
    if not config.validate():
        sys.exit("The model's files are not as expected.")
    return so.OfflineTts(config)


def supertonic(threads):
    d = fetch("sherpa-onnx-supertonic-3-tts-int8-2026-05-11")
    files = dict(
        duration_predictor="duration_predictor.int8.onnx", text_encoder="text_encoder.int8.onnx", vector_estimator="vector_estimator.int8.onnx",
        vocoder="vocoder.int8.onnx", tts_json="tts.json", unicode_indexer="unicode_indexer.bin", voice_style="voice.bin",
    )
    return engine(threads, supertonic=so.OfflineTtsSupertonicModelConfig(**{k: f"{d}/{v}" for k, v in files.items()})), size(d, files.values())


def kokoro(threads):
    d = fetch("kokoro-multi-lang-v1_0")
    config = so.OfflineTtsKokoroModelConfig(model=f"{d}/model.onnx", voices=f"{d}/voices.bin", tokens=f"{d}/tokens.txt", lexicon=f"{d}/lexicon-gb-en.txt")
    return engine(threads, kokoro=config), size(d, ["model.onnx", "voices.bin"])


def say(tts, name, sid, steps=None, speed=1.0, keep=True):
    how = so.GenerationConfig()
    how.sid, how.speed = sid, speed
    if steps:
        how.num_steps = steps
        how.extra["lang"] = "en"
    started = time.perf_counter()
    audio = tts.generate(TEXT, how)
    took = time.perf_counter() - started
    seconds = len(audio.samples) / audio.sample_rate
    if keep:
        soundfile.write(f"{OUT}/{name}.wav", audio.samples, audio.sample_rate)
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", f"{OUT}/{name}.wav", "-af", "loudnorm=I=-18:TP=-2", "-ar", "44100", "-b:a", "96k", f"{OUT}/{name}.mp3"], check=True)
        os.remove(f"{OUT}/{name}.wav")
    return {"voice": name, "seconds": round(seconds, 1), "work_per_second_of_speech": round(took / seconds, 3)}


os.makedirs(OUT, exist_ok=True)
results = {"processor": subprocess.run(["lscpu"], capture_output=True, text=True).stdout.split("Model name:")[1].split("\n")[0].strip(), "timing": [], "voices": []}
for label, make, steps in (("supertonic", supertonic, 5), ("supertonic-8-steps", supertonic, 8), ("kokoro", kokoro, None)):
    for threads in (1, 2):
        tts, megabytes = make(threads)
        say(tts, "warm-up", 3, steps, keep=False)
        timing = say(tts, label, 3, steps, keep=False)
        results["timing"].append({"engine": label, "threads": threads, "megabytes": megabytes, "work_per_second_of_speech": timing["work_per_second_of_speech"]})
tts, _ = supertonic(2)
for sid in range(10):
    results["voices"].append(say(tts, f"supertonic-{'F' if sid < 5 else 'M'}{sid % 5 + 1}", sid, 8))
tts, _ = kokoro(2)
for voice in PICKED:
    results["voices"].append(say(tts, f"kokoro-{voice}", KOKORO.index(voice), speed=0.95))
with open(f"{OUT}/results.json", "w") as f:
    json.dump(results, f, indent=1)
print(json.dumps(results, indent=1))
