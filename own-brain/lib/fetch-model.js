import { createHash } from "node:crypto";
import { mkdir, readFile, rename, writeFile } from "node:fs/promises";
import { FOLDER } from "./meaning.js";

// Runs after `npm install`. The model is too large for the repository, so it is fetched, and must be exactly this one.
const FROM = "https://huggingface.co/onnx-community/embeddinggemma-2-ONNX/resolve/daa72c51243991dfcaf9f9137d2c573d8f7790c0/";
const FILES = [
  ["onnx/model_q4.onnx", "model_quick.onnx", "f9eeba97acddf139b8ee2ddf04bc30dceafa88de93fadf74d7644e0d61a477a9", quicker],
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
    const bytes = await fetched(FROM + from);
    if (hash(bytes) !== wanted) throw new Error("not the expected file");
    await writeFile(`${place}.part`, change ? change(bytes) : bytes);
    await rename(`${place}.part`, place);
    console.log("Fetched", name);
  } catch (error) {
    console.warn(`Couldn't fetch ${name} (${error.message}), so search by meaning will be off.`);
  }
}

/** The place that has the model sometimes turns a build away because others are asking too, so it is asked again. */
async function fetched(address) {
  for (let turn = 1; ; turn++) {
    try {
      const reply = await fetch(address);
      if (!reply.ok) throw new Error(`status ${reply.status}`);
      return Buffer.from(await reply.arrayBuffer());
    } catch (error) {
      if (turn === 5) throw error;
      await new Promise((done) => setTimeout(done, turn * 5_000));
    }
  }
}

/** The pieces in the order of their numbers. */
function vocabularyIn(bytes) {
  const { vocab } = JSON.parse(bytes).model;
  return JSON.stringify(Object.keys(vocab).sort((one, other) => vocab[one] - vocab[other]));
}

/**
 * The same model, told to multiply with whole numbers. A question takes about half as long, and lands in the same place
 * to within a hundredth. The file is a protocol buffer: the graph is field 7 of it, a node is field 1 of that, its kind is
 * field 4 and a setting is field 5.
 */
function quicker(bytes) {
  const setting = Buffer.concat([field(1, Buffer.from("accuracy_level")), Buffer.from([0x18, 4, 0xa0, 0x01, 2])]);
  const node = (one) => (fieldsOf(one).some(([number, inside]) => number === 4 && String(inside) === "MatMulNBits") ? Buffer.concat([one, field(5, setting)]) : one);
  const within = (all, wanted, work) => Buffer.concat(fieldsOf(all).map(([number, inside, whole]) => (number === wanted ? field(number, work(inside)) : whole)));
  return within(bytes, 7, (graph) => within(graph, 1, node));
}

/** Every field as its number, what is inside it when it has a length, and all of its bytes. */
function fieldsOf(bytes) {
  const fields = [];
  let at = 0;
  const number = () => {
    let value = 0, shift = 1;
    for (;;) {
      const byte = bytes[at++];
      value += (byte & 127) * shift;
      if (byte < 128) return value;
      shift *= 128;
    }
  };
  while (at < bytes.length) {
    const start = at;
    const tag = number();
    const kind = tag % 8;
    let inside = null;
    if (kind === 2) {
      const length = number();
      inside = bytes.subarray(at, at + length);
      at += length;
    } else if (kind === 0) number();
    else at += kind === 1 ? 8 : 4;
    fields.push([Math.floor(tag / 8), inside, bytes.subarray(start, at)]);
  }
  return fields;
}

function field(number, inside) {
  const length = [];
  for (let left = inside.length; ; left = Math.floor(left / 128)) {
    if (left < 128) {
      length.push(left);
      break;
    }
    length.push((left % 128) + 128);
  }
  return Buffer.concat([Buffer.from([number * 8 + 2, ...length]), inside]);
}
