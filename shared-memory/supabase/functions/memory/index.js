import postgres from "npm:postgres@3.4.7";
import { answer } from "./mcp.js";
import { Refused, SharedMemory } from "./memory.js";


const LARGEST_SYNC = 8_000_000;
const LARGEST_CALL = 64_000;

// Supabase's pooler doesn't keep prepared statements between requests.
const memory = new SharedMemory(postgres(Deno.env.get("SUPABASE_DB_URL"), { prepare: false, max: 2, idle_timeout: 20 }));

/**
 * Two doors to one memory: `/memory/owner` for the phone, and `/memory/mcp` for the AIs it has given a key. Everyone else
 * gets the same short refusal, whatever they ask for.
 */
Deno.serve(async (request) => {
  try {
    const door = new URL(request.url).pathname.split("/").pop();
    const hash = await keyHash(request);
    const caller = hash && (door === "owner" || door === "mcp") ? await memory.whose(hash) : null;
    if (!caller || caller.phone !== (door === "owner")) return refuse();
    // For AIs there is no session and no stream of its own, so only POST means anything.
    if (request.method !== "POST") return new Response(null, { status: 405, headers: { Allow: "POST" } });
    if (door === "owner") {
      const sent = await body(request, LARGEST_SYNC);
      if (sent?.wipe !== true) return Response.json(await memory.sync(checkedSync(sent)));
      await memory.wipe();
      return Response.json({ added: [], keys: [] });
    }
    const reply = await answer(await body(request, LARGEST_CALL), memory, caller);
    return reply ? Response.json(reply) : new Response(null, { status: 202 });
  } catch (error) {
    if (error instanceof Refused) return Response.json({ error: error.message }, { status: 400 });
    // Neither the reply nor the log gets the message, which could quote a memory.
    console.error("Failed:", error?.code ?? error?.name);
    return Response.json({ error: "Something went wrong." }, { status: 500 });
  }
});

const refuse = () => Response.json({ error: "This needs a key from Jarvis." }, { status: 401, headers: { "WWW-Authenticate": "Bearer" } });

/** Keys are 32 random bytes, so their plain hash can't be guessed back. */
async function keyHash(request) {
  const key = /^Bearer ([\w-]{43})$/.exec(request.headers.get("Authorization") ?? "")?.[1];
  if (!key) return null;
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(key));
  return [...new Uint8Array(digest)].map((byte) => byte.toString(16).padStart(2, "0")).join("");
}

async function body(request, most) {
  if (Number(request.headers.get("Content-Length") ?? 0) > most) throw new Refused("That is too much at once.");
  const text = await request.text();
  if (text.length > most) throw new Refused("That is too much at once.");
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
