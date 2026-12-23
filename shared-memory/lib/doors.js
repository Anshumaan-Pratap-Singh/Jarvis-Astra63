import { createHash } from "node:crypto";
import { answer } from "./mcp.js";
import { Refused } from "./memory.js";

// Vercel turns away anything over 4.5 MB.
const LARGEST_SYNC = 4_400_000;
const LARGEST_CALL = 64_000;

/** @param code The SHA-256 of the phone's key, as 64 hex digits. Without it, nobody gets in. */
export const ownerDoor = (request, memory, code) => open(request, async (hash) => {
  if (!/^[0-9a-f]{64}$/.test(code ?? "") || hash !== code) return refuse();
  const sent = await body(request, LARGEST_SYNC);
  if (sent?.wipe !== true) return Response.json(await memory.sync(checkedSync(sent)));
  await memory.wipe();
  return Response.json({ added: [], keys: [] });
});

export const guestDoor = (request, memory) => open(request, async (hash) => {
  const caller = await memory.whose(hash);
  if (!caller) return refuse();
  // No session and no stream of its own, so only POST means anything.
  if (request.method !== "POST") return new Response(null, { status: 405, headers: { Allow: "POST" } });
  const reply = await answer(await body(request, LARGEST_CALL), memory, caller);
  return reply ? Response.json(reply) : new Response(null, { status: 202 });
});

/** Everyone without the right key gets the same short refusal, whatever they ask for. */
async function open(request, enter) {
  try {
    const hash = keyHash(request);
    return hash ? await enter(hash) : refuse();
  } catch (error) {
    if (error instanceof Refused) return Response.json({ error: error.message }, { status: 400 });
    // Neither the reply nor the log gets the message, which could quote a memory.
    console.error("Failed:", error?.code ?? error?.name);
    return Response.json({ error: "Something went wrong." }, { status: 500 });
  }
}

const refuse = () => Response.json({ error: "This needs a key from Jarvis." }, { status: 401, headers: { "WWW-Authenticate": "Bearer" } });

/** Keys are 32 random bytes, so their plain hash can't be guessed back. */
function keyHash(request) {
  const key = /^Bearer ([\w-]{43})$/.exec(request.headers.get("Authorization") ?? "")?.[1];
  return key ? createHash("sha256").update(key).digest("hex") : null;
}

async function body(request, most) {
  const text = await request.text();
  if (Buffer.byteLength(text) > most) throw new Refused("That is too much at once.");
  try {
    return JSON.parse(text);
  } catch {
    throw new Refused("That isn't JSON.");
  }
}

function checkedSync(sent) {
  const isText = (value, most) => typeof value === "string" && value.length > 0 && value.length <= most;
  const list = (value) => Array.isArray(value);
  const fine = sent && list(sent.items) && list(sent.links) && list(sent.keys) && list(sent.taken) &&
    sent.items.every((item) => isText(item?.id, 64) && ["fact", "note"].includes(item.kind) && isText(item.text, 4_000) && Number.isSafeInteger(item.created) && Number.isSafeInteger(item.updated)) &&
    new Set(sent.items.map((item) => item.id)).size === sent.items.length &&
    sent.links.every((link) => list(link) && link.length === 2 && link.every((id) => isText(id, 64))) &&
    sent.keys.length <= 20 && sent.keys.every((key) => /^[0-9a-f]{64}$/.test(key?.hash) && isText(key.name, 40)) &&
    sent.taken.every((id) => isText(id, 64));
  if (!fine) throw new Refused("That isn't what a phone sends.");
  return sent;
}
