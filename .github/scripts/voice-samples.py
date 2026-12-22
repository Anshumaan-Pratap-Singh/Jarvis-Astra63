"""Prints the sizes and SHA-256 of the files that the app would download, and compares them with sherpa-onnx's release."""
import hashlib
import io
import os
import tarfile
import urllib.request

for repo, revision, name in (
    ("csukuangfj", "84b478d541cdbf0c296a7ab5f1e20a6f8f998114", "sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8"),
    ("csukuangfj2", "8c3a10fb13408c7a7054f6898958bf1c64a8d6c7", "sherpa-onnx-nemo-parakeet-unified-en-0.6b-int8-non-streaming"),
):
    data = urllib.request.urlopen(f"https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/{name}.tar.bz2").read()
    with tarfile.open(fileobj=io.BytesIO(data)) as archive:
        archive.extractall(".", filter="data")
    for file in ("encoder.int8.onnx", "decoder.int8.onnx", "joiner.int8.onnx", "tokens.txt"):
        url = f"https://huggingface.co/{repo}/{name}/resolve/{revision}/{file}"
        try:
            theirs = urllib.request.urlopen(url).read()
        except Exception as problem:
            print(url, problem)
            continue
        ours = open(f"{name}/{file}", "rb").read()
        print(name, file, len(theirs), hashlib.sha256(theirs).hexdigest(), "same" if theirs == ours else "DIFFERENT")
