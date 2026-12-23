import { readFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";

/**
 * Places text so that similar meanings sit close together. It runs right here, so nothing is sent to anyone else.
 *
 * The model is EmbeddingGemma 2, text only (Apache-2.0), in four bits. The phone uses the same one.
 */
export const MODEL = "embeddinggemma-2-text-270m/q4";
export const FOLDER = fileURLToPath(new URL("../model/", import.meta.url));

/** What the model was taught to expect before a question and before a text. */
const ASKING = "task: search result | query: ";
const TOLD = "title: none | text: ";
const MOST_TOKENS = 192;

/** The first numbers carry the most, and these few lose next to nothing. */
const NUMBERS = 256;
const NOT_TEXT = 512;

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
  const [{ default: ort }, vocabulary] = await Promise.all([import("onnxruntime-node"), readFile(`${FOLDER}vocabulary.json`, "utf8")]);
  const session = await ort.InferenceSession.create(`${FOLDER}model_q4.onnx`, { intraOpNumThreads: 1, interOpNumThreads: 1 });
  const pieces = new Map(JSON.parse(vocabulary).map((piece, at) => [piece, at]));
  const nothing = () => new ort.Tensor("float32", new Float32Array(0), [0, NOT_TEXT]);
  const place = async (text) => {
    const ids = tokens(text, pieces);
    const tensor = (numbers) => new ort.Tensor("int64", BigInt64Array.from(numbers, BigInt), [1, ids.length]);
    const { sentence_embedding: { data } } = await session.run(
      { input_ids: tensor(ids), attention_mask: tensor(ids.map(() => 1)), image_features: nothing(), video_features: nothing(), audio_features: nothing() },
      ["sentence_embedding"],
    );
    return packed(data.slice(0, NUMBERS));
  };
  return { ask: (question) => place(ASKING + question), place: (text) => place(TOLD + text) };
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

/** Byte pair encoding: the two neighbours that make the most common piece are joined first, and common pieces have low numbers. */
export function tokens(text, pieces) {
  const ids = [];
  const plain = text.replace(/\s+/g, " ").trim().replaceAll(" ", "▁");
  // No piece has a space inside, so each word can be cut by itself.
  for (const word of plain.match(/▁*[^▁]+/g) ?? []) {
    const parts = [...word];
    for (;;) {
      let best = Infinity, at = -1;
      for (let one = 0; one + 1 < parts.length; one++) {
        const id = pieces.get(parts[one] + parts[one + 1]) ?? Infinity;
        if (id < best) [best, at] = [id, one];
      }
      if (at < 0) break;
      parts.splice(at, 2, parts[at] + parts[at + 1]);
    }
    for (const part of parts) {
      const id = pieces.get(part);
      if (id !== undefined) ids.push(id);
      else for (const byte of Buffer.from(part)) ids.push(pieces.get(`<0x${byte.toString(16).toUpperCase().padStart(2, "0")}>`));
    }
    if (ids.length > MOST_TOKENS) break;
  }
  return [pieces.get("<bos>"), ...ids.slice(0, MOST_TOKENS), pieces.get("<eos>")];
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
