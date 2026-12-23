import { readFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";

/**
 * Places text so that similar meanings sit close together. It runs right here, so nothing is sent to anyone else.
 *
 * The model is bge-small-en-v1.5 (MIT), which only knows English. Other languages are still found by their words.
 */
export const MODEL = "bge-small-en-v1.5/q8";
export const FOLDER = fileURLToPath(new URL("../model/", import.meta.url));

/** What the model was taught to expect before a question. */
const ASKING = "Represent this sentence for searching relevant passages: ";
const MOST_TOKENS = 192;

let made;

/** The model, or null when it isn't here. Search by words works without it. */
export function meaning() {
  made ??= start().catch((error) => {
    console.error("No search by meaning:", error?.code ?? error?.name);
    return null;
  });
  return made;
}

async function start() {
  const [ort, model, vocabulary] = await Promise.all([import("onnxruntime-web"), readFile(`${FOLDER}model.onnx`), readFile(`${FOLDER}vocab.txt`, "utf8")]);
  ort.env.wasm.numThreads = 1;
  const session = await ort.InferenceSession.create(model);
  const pieces = new Map(vocabulary.split("\n").map((piece, at) => [piece, at]));
  const place = async (text) => {
    const ids = tokens(text, pieces);
    const tensor = (numbers) => new ort.Tensor("int64", BigInt64Array.from(numbers, BigInt), [1, ids.length]);
    const { last_hidden_state: { data, dims } } = await session.run({ input_ids: tensor(ids), attention_mask: tensor(ids.map(() => 1)), token_type_ids: tensor(ids.map(() => 0)) });
    // The first token stands for the whole text.
    return packed(data.slice(0, dims[2]));
  };
  return { ask: (question) => place(ASKING + question), place };
}

/** One signed byte for each number, which is a quarter of the space with no visible change in the order. */
function packed(numbers) {
  const largest = Math.max(...numbers.map(Math.abs)) || 1;
  return Int8Array.from(numbers, (number) => Math.round((number / largest) * 127));
}

/** From -1 to 1. */
export function closeness(one, other) {
  let product = 0, ones = 0, others = 0;
  for (let at = 0; at < one.length; at++) {
    product += one[at] * other[at];
    ones += one[at] * one[at];
    others += other[at] * other[at];
  }
  return ones && others ? product / Math.sqrt(ones * others) : -1;
}

/** WordPiece, as BERT cuts its text. */
export function tokens(text, pieces) {
  const plain = text.replace(/[\u0000\ufffd]/g, "").toLowerCase().normalize("NFD").replace(/\p{Mn}/gu, "");
  const ids = [];
  for (const word of plain.match(/[\p{P}\p{S}]|\p{Script=Han}|[^\s\p{P}\p{S}\p{Script=Han}]+/gu) ?? []) {
    const found = [];
    for (let from = 0; from < word.length;) {
      let to = word.length;
      while (to > from && !pieces.has((from ? "##" : "") + word.slice(from, to))) to--;
      if (to === from) {
        found.splice(0, found.length, pieces.get("[UNK]"));
        break;
      }
      found.push(pieces.get((from ? "##" : "") + word.slice(from, to)));
      from = to;
    }
    ids.push(...found);
    if (ids.length > MOST_TOKENS) break;
  }
  return [pieces.get("[CLS]"), ...ids.slice(0, MOST_TOKENS), pieces.get("[SEP]")];
}

const PART = 450;
const MOST_PARTS = 400;

/** A long text in the parts that are searched by themselves, cut between sentences where possible. */
export function partsOf(text) {
  const parts = [];
  let rest = text.replace(/[ \t]+/g, " ").trim();
  while (rest.length > PART && parts.length < MOST_PARTS - 1) {
    const start = rest.slice(0, PART);
    const cut = [start.lastIndexOf("\n\n"), start.lastIndexOf(". ") + 1, start.lastIndexOf("\n"), start.lastIndexOf(" ")].find((at) => at > PART / 3) ?? PART;
    parts.push(rest.slice(0, cut).trim());
    rest = rest.slice(cut).trim();
  }
  return [...parts, rest.slice(0, PART)].filter(Boolean);
}
