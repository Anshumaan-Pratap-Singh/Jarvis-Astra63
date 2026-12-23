import { createHash } from "node:crypto";
import { mkdir, readFile, rename, writeFile } from "node:fs/promises";
import { FOLDER } from "./meaning.js";

// Runs after `npm install`. The model is too large for the repository, so it is fetched, and must be exactly this one.
const FROM = "https://huggingface.co/Xenova/bge-small-en-v1.5/resolve/ea104dacec62c0de699686887e3f920caeb4f3e3/";
const FILES = [
  ["onnx/model_quantized.onnx", "model.onnx", "6c9c6101a956d62dfb5e7190c538226c0c5bb9cb27b651234b6df063ee7dbfe4"],
  ["vocab.txt", "vocab.txt", "07eced375cec144d27c900241f3e339478dec958f92fddbc551f295c992038a3"],
];
const hash = (bytes) => createHash("sha256").update(bytes).digest("hex");

await mkdir(FOLDER, { recursive: true });
for (const [from, name, wanted] of FILES) {
  const place = FOLDER + name;
  const here = await readFile(place).catch(() => null);
  if (here && hash(here) === wanted) continue;
  // Without the model the server still finds things by their words, so a failure here must not stop it from being set up.
  try {
    const reply = await fetch(FROM + from);
    if (!reply.ok) throw new Error(`status ${reply.status}`);
    const bytes = Buffer.from(await reply.arrayBuffer());
    if (hash(bytes) !== wanted) throw new Error("not the expected file");
    await writeFile(`${place}.part`, bytes);
    await rename(`${place}.part`, place);
    console.log("Fetched", name);
  } catch (error) {
    console.warn(`Couldn't fetch ${name} (${error.message}), so search by meaning will be off.`);
  }
}
