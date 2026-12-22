"""Compares speech recognisers on real British recordings and on sentences that Jarvis gets wrong. Never run by the app."""
import csv
import io
import os
import re
import sys
import tarfile
import time
import urllib.request
import zipfile

import numpy as np
import sherpa_onnx as so
import soundfile

GH = "https://github.com/k2-fsa/sherpa-onnx/releases/download/"
SPOKEN = [
    "Could you plot arcsine of x?", "Draw the graph of arctan x again.", "Plot sine of x and cosine of x.", "Plot x cubed minus three x.",
    "What's the weather in Coventry tomorrow?", "Tell me about Andrew Wiles's work on elliptic curves.", "Draw a random histogram.",
    "Set a timer for fifteen minutes.", "Remind me to email my tutor at half past nine.", "What is a Cauchy sequence?", "Explain the epsilon delta definition of a limit.",
    "Who wrote Frankenstein?", "Draw a binomial distribution with n equals ten and p equals a half.", "Stop.", "Yes, go ahead.", "Show me a pendulum swinging.",
    "Remember that my probability lecture is on Thursday.", "Differentiate e to the two x.", "Is the harmonic series convergent?", "Never explain it unless I ask you to.",
]


def fetch(tag, name):
    if not os.path.isdir(name):
        with tarfile.open(fileobj=io.BytesIO(urllib.request.urlopen(f"{GH}{tag}/{name}.tar.bz2").read())) as archive:
            archive.extractall(".", filter="data")
    return name


def resample(samples, rate):
    if rate == 16000:
        return samples.astype(np.float32)
    n = int(len(samples) * 16000 / rate)
    spectrum = np.fft.rfft(samples)[: n // 2 + 1]
    return (np.fft.irfft(spectrum, n) * n / len(samples)).astype(np.float32)


def words(text):
    text = text.lower().replace("’", "'")
    for a, b in (("arc sine", "arcsine"), ("arc sin", "arcsine"), ("arcsin", "arcsine"), ("arc tan", "arctan"), ("15", "fifteen"), ("3x", "three x"), ("30", "thirty"), ("10", "ten"), ("2x", "two x")):
        text = re.sub(rf"\b{a}\b", b, text)
    return re.sub(r"[^a-z0-9' ]", " ", text).split()


def errors(said, heard):
    row = list(range(len(heard) + 1))
    for i, a in enumerate(said, 1):
        last, row[0] = row[0], i
        for j, b in enumerate(heard, 1):
            last, row[j] = row[j], min(row[j] + 1, row[j - 1] + 1, last + (a != b))
    return row[-1]


# Real people from the Midlands and the south of England (OpenSLR 83, CC BY-SA 4.0).
clips = []
for name in ("midlands_english_male", "midlands_english_female"):
    try:
        archive = zipfile.ZipFile(io.BytesIO(urllib.request.urlopen(f"https://www.openslr.org/resources/83/{name}.zip", timeout=300).read()))
        lines = list(csv.reader(io.StringIO(archive.read("line_index.csv").decode()), skipinitialspace=True))
        for _, file, text in lines[:: max(1, len(lines) // 60)][:60]:
            samples, rate = soundfile.read(io.BytesIO(archive.read(file + ".wav")))
            clips.append(("people", text, resample(samples, rate)))
    except Exception as problem:
        print("No recordings of", name, problem)

d = fetch("tts-models", "sherpa-onnx-supertonic-3-tts-int8-2026-05-11")
tts = so.OfflineTts(so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(num_threads=4, supertonic=so.OfflineTtsSupertonicModelConfig(
    duration_predictor=f"{d}/duration_predictor.int8.onnx", text_encoder=f"{d}/text_encoder.int8.onnx", vector_estimator=f"{d}/vector_estimator.int8.onnx",
    vocoder=f"{d}/vocoder.int8.onnx", tts_json=f"{d}/tts.json", unicode_indexer=f"{d}/unicode_indexer.bin", voice_style=f"{d}/voice.bin"))))
chance = np.random.default_rng(1)
for text in SPOKEN:
    for speaker in (1, 6, 7):
        how = so.GenerationConfig()
        how.sid, how.num_steps = speaker, 8
        how.extra["lang"] = "en"
        audio = tts.generate(text, how)
        samples = resample(np.array(audio.samples), audio.sample_rate)
        clips.append(("jarvis", text, samples))
        noise = chance.normal(size=len(samples)) * np.sqrt(np.mean(samples**2)) * 10 ** (-10 / 20)
        clips.append(("jarvis, noisy", text, (samples + noise).astype(np.float32)))

x = fetch("asr-models", "sherpa-onnx-x-asr-480ms-streaming-zipformer-transducer-zh-en-punct-int8-2026-06-05")
now = so.OnlineRecognizer.from_transducer(tokens=f"{x}/tokens.txt", encoder=f"{x}/encoder.int8.onnx", decoder=f"{x}/decoder.onnx", joiner=f"{x}/joiner.int8.onnx", num_threads=2, model_type="zipformer2")


def streaming(samples):
    stream = now.create_stream()
    stream.accept_waveform(16000, np.concatenate([np.zeros(6400, np.float32), samples, np.zeros(25600, np.float32)]))
    stream.input_finished()
    while now.is_ready(stream):
        now.decode_stream(stream)
    return now.get_result(stream)


def careful(name):
    p = fetch("asr-models", name)
    print(name, {f: round(os.path.getsize(f"{p}/{f}") / 1e6, 1) for f in os.listdir(p) if os.path.isfile(f"{p}/{f}")})
    model = so.OfflineRecognizer.from_transducer(encoder=f"{p}/encoder.int8.onnx", decoder=f"{p}/decoder.int8.onnx", joiner=f"{p}/joiner.int8.onnx", tokens=f"{p}/tokens.txt", num_threads=3, model_type="nemo_transducer")

    def run(samples):
        stream = model.create_stream()
        stream.accept_waveform(16000, np.concatenate([np.zeros(8000, np.float32), samples, np.zeros(4000, np.float32)]))
        model.decode_stream(stream)
        return stream.result.text

    return run


engines = {"now": lambda: streaming}
for name in ("sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8", "sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8", "sherpa-onnx-nemo-parakeet-unified-en-0.6b-int8-non-streaming"):
    engines[name] = lambda name=name: careful(name)
for name, make in engines.items():
    try:
        hear = make()
        hear(clips[0][2])
        totals, took, length, wrong = {}, 0.0, 0.0, []
        for kind, text, samples in clips:
            started = time.perf_counter()
            heard = hear(samples)
            took += time.perf_counter() - started
            length += len(samples) / 16000
            bad, all_ = totals.get(kind, (0, 0))
            e = errors(words(text), words(heard))
            totals[kind] = (bad + e, all_ + len(words(text)))
            if e and kind == "jarvis":
                wrong.append(f"{text} -> {heard}")
        print("\n##", name, {k: f"{100 * a / b:.1f}% of {b} words wrong" for k, (a, b) in totals.items()}, f"{took / length:.3f} s of work per second")
        print("\n".join(wrong[:25]))
    except Exception as problem:
        print("\n##", name, "failed:", problem)
sys.stdout.flush()
