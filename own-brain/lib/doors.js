import { createHash } from "node:crypto";
import { CONTROLS } from "./control.js";
import { SIGNED_IN_MS } from "./entry.js";
import { answer } from "./mcp.js";
import { answerTo, askedFor, challenge } from "./oauth.js";
import { page } from "./page.js";
import { Refused } from "./refused.js";

// Vercel turns away anything over 4.5 MB.
const LARGEST = 4_400_000;
const LARGEST_CALL = 64_000;

/** Where this server is, as it was reached. Vercel says so in a header. */
export function siteOf(request) {
  const host = request.headers.get("X-Forwarded-Host");
  return host && /^[\w.-]+(?::\d+)?$/.test(host) ? `https://${host}` : new URL(request.url).origin;
}

const keyIn = (request) => /^Bearer ([\w-]{43})$/.exec(request.headers.get("Authorization") ?? "")?.[1];

/** For AIs. */
export const guestDoor = (request, entry) => careful(async () => {
  const key = keyIn(request);
  const caller = key ? await entry.guest(key) : null;
  if (!caller) return Response.json({ error: "This needs the owner to let you in." }, { status: 401, headers: { "WWW-Authenticate": challenge(siteOf(request)) } });
  // No session and no stream of its own, so only POST means anything.
  if (request.method !== "POST") return new Response(null, { status: 405, headers: { Allow: "POST" } });
  const reply = await answer(await body(request, LARGEST_CALL), { ...caller, site: siteOf(request) });
  return reply ? Response.json(reply) : new Response(null, { status: 202 });
});

const CLOSED = { "Cache-Control": "no-store", "Referrer-Policy": "no-referrer", "X-Content-Type-Options": "nosniff", "X-Robots-Tag": "noindex, nofollow" };

/**
 * For the owner's browser, with a link that an AI got for them. The page itself holds nothing, and what it fetches is still
 * locked: the key stands behind the # in the link, which browsers don't send.
 */
export async function seeDoor(request, store) {
  if (request.method !== "GET") return new Response(null, { status: 405, headers: { Allow: "GET" } });
  const id = new URL(request.url).searchParams.get("box");
  if (id === null) return thePage();
  try {
    const box = /^[\w-]{22}$/.test(id) ? await store.behindLink(id) : null;
    return box ? new Response(box, { headers: { ...CLOSED, "Content-Type": "application/octet-stream" } }) : new Response(null, { status: 404, headers: CLOSED });
  } catch (error) {
    console.error("Failed:", error?.code ?? error?.name);
    return new Response(null, { status: 500, headers: CLOSED });
  }
}

const thePage = () => new Response(page(), { headers: {
  ...CLOSED, "Content-Type": "text/html; charset=utf-8",
  "Content-Security-Policy": "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; font-src data:; img-src data:; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
} });

/** What the page asks of the memories in the same way as an AI does. All of it only reads. */
const READING = ["brain_page_data", "read_memory", "search_memory", "read_file"];
const PASS = "__Host-brain";
const passCookie = (pass, seconds = SIGNED_IN_MS / 1000) => ({ "Set-Cookie": `${PASS}=${pass}; Path=/; Max-Age=${seconds}; Secure; HttpOnly; SameSite=Strict` });

/** For the owner's browser: the page itself, and everything that it does. See entry.js for who gets in. */
export async function brainDoor(request, entry) {
  if (request.method === "GET") return thePage();
  if (request.method !== "POST") return new Response(null, { status: 405, headers: { Allow: "GET, POST" } });
  const reply = await careful(async () => {
    const sent = await body(request, LARGEST);
    const site = siteOf(request);
    const key = keyIn(request);
    const say = ({ pass, ...thing }) => Response.json(thing, { headers: pass ? passCookie(pass) : {} });
    const invited = (state) => (state.state === "new" ? { ...state, ...entry.invitation() } : state);

    if (sent?.do === "leave") return Response.json({ state: "code" }, { headers: passCookie("", 0) });
    if (key) {
      if (sent?.do === "begin") return say(invited(await entry.begin(key, sent.code)));
      if (sent?.do === "protect") return say(await entry.protect(key, sent.secret, sent.code));
      if (sent?.do === "enter") return say(await entry.enter(key, sent.code));
      if (sent?.do === "lost app") return say(invited(await entry.lostApp(key, sent.code)));
    }

    const pass = new RegExp(`(?:^|;\\s*)${PASS}=([\\w.-]+)`).exec(request.headers.get("Cookie") ?? "")?.[1];
    const { memories, ...state } = await entry.owner(key, pass);
    if (!memories) return say(invited(state));
    if (sent?.do === "new link") return say(await entry.newLink(key, sent.code));
    if (sent?.do === "sign out others") return say(await entry.signOutOthers(key));
    if (sent?.do === "file") return say({ ...state, result: await memories.files.does(sent.file) });
    if (sent?.do === "control") {
      if (!Object.hasOwn(CONTROLS, sent.name)) throw new Refused("There is no such control.");
      return say({ ...state, result: (await CONTROLS[sent.name](sent.given ?? {}, { memories, entry, key })) ?? {} });
    }
    // An AI has sent the owner here to be let in, see oauth.js.
    if (sent?.do === "who asks") {
      const { name, to, here } = askedFor(sent.asked, site);
      return say({ ...state, result: { name, to, here } });
    }
    if (sent?.do === "answer") {
      const asked = askedFor(sent.asked, site);
      if (sent.yes !== true) return say({ ...state, result: { go: answerTo(asked, site, { error: "access_denied" }) } });
      const { client, address, challenge } = asked;
      const code = await entry.grant({ name: asked.name || asked.to.slice(0, 40), mayAdd: sent.mayAdd === true }, { client, address, challenge }, memories);
      return say({ ...state, result: { go: answerTo(asked, site, { code }) } });
    }
    if (sent?.do !== "ask") return say(state);
    if (!READING.includes(sent.name)) throw new Refused("The page doesn't ask that.");
    const { result, error } = await answer({ jsonrpc: "2.0", id: 1, method: "tools/call", params: { name: sent.name, arguments: sent.given ?? {} } }, { name: "", mayAdd: false, memories, site });
    if (error) throw new Refused(error.message);
    if (sent.name !== "brain_page_data") return say({ ...state, result });
    // So that the page can ask every minute whether anything has changed.
    const { made, ...brain } = result.structuredContent.brain;
    const mark = createHash("sha256").update(JSON.stringify(brain)).digest("base64url");
    return say({ ...state, mark, ...(mark !== sent.mark && { result }) });
  });
  for (const [name, value] of Object.entries(CLOSED)) reply.headers.set(name, value);
  return reply;
}

async function careful(work) {
  try {
    return await work();
  } catch (error) {
    if (error instanceof Refused) return Response.json({ error: error.message }, { status: 400 });
    // Neither the reply nor the log gets the message, which could quote a memory.
    console.error("Failed:", error?.code ?? error?.name);
    return Response.json({ error: "Something went wrong." }, { status: 500 });
  }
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
