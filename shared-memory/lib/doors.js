import { createHash } from "node:crypto";
import { answer } from "./mcp.js";
import { Refused } from "./memory.js";

// Vercel turns away anything over 4.5 MB.
const LARGEST_SYNC = 4_400_000;
const LARGEST_CALL = 64_000;

/** @param code The SHA-256 of the phone's key, as 64 hex digits. Without it, nobody gets in. */
export const ownerDoor = (request, memory, code) => open(request, async (hash, key) => {
  if (!/^[0-9a-f]{64}$/.test(code ?? "") || hash !== code) return refuse();
  const sent = await body(request, LARGEST_SYNC);
  const memories = await memory.forPhone(key);
  if (sent?.all) return Response.json(await memories.compare(checkedAll(sent)));
  if (sent?.give) return Response.json(await memories.take(checkedItems(sent.give, true)));
  if (sent?.place === true) return Response.json(await memories.placeAll());
  if (sent?.news === true) return Response.json(await memories.news());
  if (sent?.wipe !== true) return Response.json(await memories.sync(checkedSync(sent)));
  await memories.wipe();
  return Response.json({ added: [], keys: [] });
});

export const guestDoor = (request, memory) => open(request, async (hash, key) => {
  const caller = await memory.forGuest(key, hash);
  if (!caller) return refuse();
  // No session and no stream of its own, so only POST means anything.
  if (request.method !== "POST") return new Response(null, { status: 405, headers: { Allow: "POST" } });
  const reply = await answer(await body(request, LARGEST_CALL), caller);
  return reply ? Response.json(reply) : new Response(null, { status: 202 });
});

/** Everyone without the right key gets the same short refusal, whatever they ask for. */
async function open(request, enter) {
  try {
    const key = /^Bearer ([\w-]{43})$/.exec(request.headers.get("Authorization") ?? "")?.[1];
    return key ? await enter(hashOf(key), key) : refuse();
  } catch (error) {
    if (error instanceof Refused) return Response.json({ error: error.message }, { status: 400 });
    // Neither the reply nor the log gets the message, which could quote a memory.
    console.error("Failed:", error?.code ?? error?.name);
    return Response.json({ error: "Something went wrong." }, { status: 500 });
  }
}

const refuse = () => Response.json({ error: "This needs a key from Jarvis." }, { status: 401, headers: { "WWW-Authenticate": "Bearer" } });

/** Keys are 32 random bytes, so their plain hash can't be guessed back. */
const hashOf = (key) => createHash("sha256").update(key).digest("hex");

async function body(request, most) {
  const text = await request.text();
  if (Buffer.byteLength(text) > most) throw new Refused("That is too much at once.");
  try {
    return JSON.parse(text);
  } catch {
    throw new Refused("That isn't JSON.");
  }
}

const isText = (value, most) => typeof value === "string" && value.length > 0 && value.length <= most;
const isId = (value) => isText(value, 64);
const list = Array.isArray;
const LONGEST = 160_000;

function expect(fine) {
  if (!fine) throw new Refused("That isn't what a phone sends.");
}

function checkedItems(items, hashed) {
  expect(list(items) && items.every((item) => isId(item?.id) && ["fact", "note"].includes(item.kind) && isText(item.text, hashed ? LONGEST : 4_000) &&
    Number.isSafeInteger(item.created) && Number.isSafeInteger(item.updated) && (!hashed || isText(item.hash, 64)) &&
    (item.title == null || isText(item.title, 200)) && (item.file == null || ["PDF", "PICTURE", "TEXT"].includes(item.file))));
  expect(new Set(items.map((item) => item.id)).size === items.length);
  return items;
}

function expectRest({ links, keys, taken }) {
  expect(list(links) && links.every((link) => list(link) && link.length === 2 && link.every(isId)));
  expect(list(keys) && keys.length <= 20 && keys.every((key) => /^[0-9a-f]{64}$/.test(key?.hash) && isText(key.name, 40)));
  expect(list(taken) && taken.every(isId));
}

function checkedSync(sent) {
  checkedItems(sent?.items, false);
  expectRest(sent);
  return sent;
}

function checkedAll(sent) {
  expect(list(sent.all) && sent.all.every((item) => list(item) && item.length === 2 && isId(item[0]) && isText(item[1], 64)));
  expect(new Set(sent.all.map(([id]) => id)).size === sent.all.length);
  expectRest(sent);
  expect(sent.fresh === undefined || (/^[\w-]{43}$/.test(sent.fresh?.key) && hashOf(sent.fresh.key) === sent.fresh.hash));
  expect(list(sent.topics) && sent.topics.every((topic) => isId(topic?.id) && isText(topic.name, 200) && typeof topic.summary === "string" && topic.summary.length <= 2_000 && list(topic.members) && topic.members.every(isId)));
  expect(new Set(sent.topics.map((topic) => topic.id)).size === sent.topics.length);
  return sent;
}
