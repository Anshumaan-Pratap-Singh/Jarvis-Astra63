import { createHash } from "node:crypto";
import { squares } from "./codes.js";
import { CONTROLS } from "./control.js";
import { answer } from "./mcp.js";
import { answerTo, askedFor, challenge, WHOLE_AT } from "./oauth.js";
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

/** For AIs. @param at Where one that isn't let in yet reads who does that. */
export const guestDoor = (request, entry, at) => careful(async () => {
  const key = keyIn(request);
  const caller = key ? await entry.guest(key) : null;
  if (!caller) return Response.json({ error: "This needs the owner to let you in." }, { status: 401, headers: { "WWW-Authenticate": challenge(siteOf(request), at) } });
  // No session and no stream of its own, so only POST means anything.
  if (request.method !== "POST") return new Response(null, { status: 405, headers: { Allow: "POST" } });
  const reply = await answer(await body(request, LARGEST_CALL), { ...caller, site: siteOf(request) });
  return reply ? Response.json(reply) : new Response(null, { status: 202 });
});

/**
 * Whether an AI asks, and not a browser. Many owners give their AI the address that they know, without /mcp. It could then
 * sign in, but got the page's answers instead of the protocol's, and only said that the server had returned an error.
 */
async function isAI(request) {
  if (request.method === "GET") return /text\/event-stream/.test(request.headers.get("Accept") ?? "");
  if (request.method !== "POST") return false;
  const text = await request.clone().text();
  try {
    return text.length <= LARGEST_CALL && JSON.parse(text)?.jsonrpc !== undefined;
  } catch {
    return false;
  }
}

/** The bare address, and /mcp with other capitals or behind /brain. */
export const homeDoor = async (request, entry) => (await isAI(request) ? guestDoor(request, entry, WHOLE_AT) : new Response(null, { status: 302, headers: { ...CLOSED, Location: "/brain" } }));

const CLOSED = { "Cache-Control": "no-store", "Referrer-Policy": "no-referrer", "X-Content-Type-Options": "nosniff", "X-Robots-Tag": "noindex, nofollow" };

/** Until version 1.1 an AI could get a link here that opened everything for an hour. Now there is one page, and it always asks for a code. */
export const seeDoor = () => new Response(null, { status: 302, headers: { ...CLOSED, Location: "/brain" } });

const thePage = () => new Response(page(), { headers: {
  ...CLOSED, "Content-Type": "text/html; charset=utf-8",
  "Content-Security-Policy": "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; font-src data:; img-src data:; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
} });

/** What the page asks of the memories in the same way as an AI does. All of it only reads. */
const READING = ["brain_page_data", "read_memory", "search_memory", "read_file"];
/** Until version 1.1 a browser stayed signed in for 30 days, with a cookie. */
const NO_COOKIE = { "Set-Cookie": "__Host-brain=; Path=/; Max-Age=0; Secure; HttpOnly; SameSite=Strict" };

/** The public key of a browser that has nothing yet: 65 bytes, a point on P-256. */
const isMeeting = (value) => typeof value === "string" && /^B[A-P][\w-]{85}$/.test(value);

/**
 * For the owner's browser: the page itself, and everything that it does. See entry.js for who gets in. A code is asked for
 * each time that the page is opened, so what proves it stays in the page's memory, never in the browser's, and is gone with the page.
 */
export async function brainDoor(request, entry) {
  if (await isAI(request)) return guestDoor(request, entry, WHOLE_AT);
  if (request.method === "GET") return thePage();
  if (request.method !== "POST") return new Response(null, { status: 405, headers: { Allow: "GET, POST" } });
  const reply = await careful(async () => {
    const sent = await body(request, LARGEST);
    const site = siteOf(request);
    const key = keyIn(request);
    const say = (thing) => Response.json(thing);
    const invited = (state) => (state.state === "new" ? { ...state, ...entry.invitation() } : state);

    // A new browser shows a QR code with a public key that it has just made. A browser that is signed in and scans it locks
    // the owner's key for it (see brain-door.js), and it is fetched here. Whoever else asks gets something that they can't open.
    if (!key && (sent?.do === "meet" || sent?.do === "fetch")) {
      if (!isMeeting(sent.to)) throw new Refused("That code isn’t complete.");
      return say(sent.do === "meet" ? squares(`${site}/brain#new.${sent.to}`) : { box: await entry.handed(sent.to) });
    }
    if (key) {
      if (sent?.do === "begin") return say(invited(await entry.begin(key, sent.code)));
      if (sent?.do === "protect") return say(await entry.protect(key, sent.secret, sent.code));
      if (sent?.do === "enter") return say(await entry.enter(key, sent.code));
      if (sent?.do === "lost app") return say(invited(await entry.lostApp(key, sent.code)));
    }

    const { memories, ...state } = await entry.owner(key, request.headers.get("X-Pass"));
    if (!memories) return say(invited(state));
    if (sent?.do === "new link") return say(await entry.newLink(key, sent.code));
    if (sent?.do === "sign out others") return say(await entry.signOutOthers(key));
    // The key for a new device. It isn't opened here.
    if (sent?.do === "hand") {
      if (!isMeeting(sent.to) || typeof sent.box !== "string" || !/^[\w-]{100,300}$/.test(sent.box)) throw new Refused("That code isn’t complete. Scan it again.");
      await entry.hand(sent.to, sent.box);
      return say({ ...state, handed: true });
    }
    // The owner's link for the camera of another phone.
    if (sent?.do === "link") return say({ ...state, ...squares(`${site}/brain#${key}`) });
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
  for (const [name, value] of Object.entries({ ...CLOSED, ...NO_COOKIE })) reply.headers.set(name, value);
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
