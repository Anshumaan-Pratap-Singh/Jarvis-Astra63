import { createHash } from "node:crypto";
import { mkdir, readFile, rename, writeFile } from "node:fs/promises";
import { FOLDER } from "./meaning.js";

// Runs after `npm install`. The model is too large for the repository, so it is fetched, and must be exactly this one.
const FROM = "https://huggingface.co/onnx-community/embeddinggemma-2-ONNX/resolve/daa72c51243991dfcaf9f9137d2c573d8f7790c0/";
const FILES = [
  ["onnx/model_q4.onnx", "model_q4.onnx", "f9eeba97acddf139b8ee2ddf04bc30dceafa88de93fadf74d7644e0d61a477a9"],
  ["onnx/model_q4.onnx_data", "model_q4.onnx_data", "c3975f2d1ab7a1878ae31a7d7a9b7804a827aff3800b60dfceafce21cac3df49"],
  // Only its list of pieces is needed, which is a tenth of the file.
  ["tokenizer.json", "vocabulary.json", "4d777ef5bdc1aa36227abdfb77c3e49e7b9c892d16e1b6bda41c393504828be4", vocabularyIn],
];
const hash = (bytes) => createHash("sha256").update(bytes).digest("hex");

await mkdir(FOLDER, { recursive: true });
for (const [from, name, wanted, change] of FILES) {
  const place = FOLDER + name;
  const here = await readFile(place).catch(() => null);
  if (here && (change || hash(here) === wanted)) continue;
  // Without the model the server still finds things by their words, so a failure here must not stop it from being set up.
  try {
    const reply = await fetch(FROM + from);
    if (!reply.ok) throw new Error(`status ${reply.status}`);
    const bytes = Buffer.from(await reply.arrayBuffer());
    if (hash(bytes) !== wanted) throw new Error("not the expected file");
    await writeFile(`${place}.part`, change ? change(bytes) : bytes);
    await rename(`${place}.part`, place);
    console.log("Fetched", name);
  } catch (error) {
    console.warn(`Couldn't fetch ${name} (${error.message}), so search by meaning will be off.`);
  }
}

/** The pieces in the order of their numbers. */
function vocabularyIn(bytes) {
  const { vocab } = JSON.parse(bytes).model;
  return JSON.stringify(Object.keys(vocab).sort((one, other) => vocab[one] - vocab[other]));
}
