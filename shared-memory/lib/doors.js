import { createHash } from "node:crypto";
import { invitation, newSecret, squares } from "./codes.js";
import { answerRequests, control } from "./control.js";
import { answer } from "./mcp.js";
import { page } from "./page.js";
import { Moved, NotMoved, OtherPhone, Refused } from "./refused.js";

// Vercel turns away anything over 4.5 MB.
const LARGEST_SYNC = 4_400_000;
const LARGEST_CALL = 64_000;

/**
 * For the phone, and for the PC that the phone has given a key.
 *
 * @param code The SHA-256 of the phone's key, as 64 hex digits. Without it, nobody gets in.
 */
export const ownerDoor = (request, memory, code) => open(request, async (hash, key) => {
  if (!/^[0-9a-f]{64}$/.test(code ?? "")) return refuse();
  if (hash !== code) {
    const memories = await memory.forDevice(key, hash);
    if (!memories) {
      const phone = await memory.forOtherPhone(key, hash);
      return phone ? Response.json(await fromPhone(await body(request, LARGEST_SYNC), phone)) : refuse();
    }
    // The PC can't send a whole memory, delete everything or touch the keys. Those are the phone's alone.
    const sent = await body(request, LARGEST_SYNC);
    if (sent?.changes) return Response.json(await memories.change(checkedChanges(sent.changes)));
    if (sent?.have) return Response.json(await memories.mirror(checkedHave(sent)));
    if (sent?.place === true) return Response.json(await memories.placeAll());
    throw new Refused("That isn't what a PC sends.");
  }
  const sent = await body(request, LARGEST_SYNC);
  const memories = await memory.forPhone(key, sent?.afresh === true);
  if (await memories.isMain()) return Response.json(await fromPhone(sent, memories));
  if (sent?.main) return Response.json(await memories.handOver(checkedMain(sent.main)));
  if (sent?.have || sent?.changes || sent?.was || sent?.door || sent?.answer || sent?.group || sent?.peek) throw new NotMoved();
  if (sent?.afresh === true) return Response.json({});
  if (sent?.back !== undefined) return Response.json(await memories.back(checkedBack(sent.back)));
  if (sent?.all) return Response.json(await memories.compare(checkedAll(sent)));
  if (sent?.give) return Response.json(await memories.take(checkedItems(sent.give, true)));
  if (sent?.pictures) return Response.json(await memories.comparePictures(checkedPictures(sent.pictures)));
  if (sent?.show) return Response.json(await memories.takePictures(checkedShown(sent.show)));
  if (sent?.place === true) return Response.json(await memories.placeAll());
  if (sent?.file) return Response.json(await memories.files.does(sent.file, "phone"));
  if (sent?.news === true) return Response.json(await memories.news());
  if (sent?.wipe !== true) return Response.json(await memories.sync(checkedSync(sent)));
  await memories.wipe();
  return Response.json({ added: [], keys: [] });
});

/**
 * What a phone of the owner says once the copy here is the real one. Whatever an older app would say to replace everything,
 * or to delete it, is refused, and so nothing on a phone can empty this.
 */
async function fromPhone(sent, memories) {
  if (!(await memories.isMain())) throw new NotMoved();
  // A phone that has just been connected may still know what was forgotten elsewhere. Later on, what is new there is meant.
  if (sent?.changes) return memories.change(checkedChanges(sent.changes), { by: "your phone", ...(sent.joining === true ? { once: true } : { again: true }) });
  if (isText(sent?.peek, 64)) return memories.peek(sent.peek);
  if (sent?.have) return memories.mirror(checkedHave(sent), true);
  if (sent?.was) return memories.arrangeAsOnPhone(checkedArranged(sent));
  if (sent?.group) return memories.group(checkedTopics(sent.group));
  if (sent?.door) return memories.doorFromPhone(checkedDoor(sent.door));
  if (sent?.answer) {
    expect(list(sent.answer.ids) && sent.answer.ids.every(isId) && typeof sent.answer.yes === "boolean");
    await answerRequests(memories, sent.answer.ids, sent.answer.yes);
    return {};
  }
  if (sent?.pictures) return memories.comparePictures(checkedPictures(sent.pictures));
  if (sent?.show) return memories.takePictures(checkedShown(sent.show));
  if (sent?.place === true) return memories.placeAll();
  if (sent?.file) return memories.files.does(sent.file, "phone");
  // The app that has just handed everything over didn't hear that it worked, so it asks again.
  if (sent?.main) return { main: true };
  throw new Moved();
}

export const guestDoor = (request, memory) => open(request, async (hash, key) => {
  const caller = await memory.forGuest(key, hash);
  if (!caller) return refuse();
  // No session and no stream of its own, so only POST means anything.
  if (request.method !== "POST") return new Response(null, { status: 405, headers: { Allow: "POST" } });
  const reply = await answer(await body(request, LARGEST_CALL), { ...caller, site: siteOf(request) });
  return reply ? Response.json(reply) : new Response(null, { status: 202 });
});

/** Where this server is, as the AI reached it. Vercel says so in a header. */
function siteOf(request) {
  const host = request.headers.get("X-Forwarded-Host");
  return host && /^[\w.-]+(?::\d+)?$/.test(host) ? `https://${host}` : new URL(request.url).origin;
}

const CLOSED = { "Cache-Control": "no-store", "Referrer-Policy": "no-referrer", "X-Content-Type-Options": "nosniff", "X-Robots-Tag": "noindex, nofollow" };

/** Until version 4.1 an AI could get a link here that opened everything for an hour. Now there is one page, and it always asks for a code. */
export const seeDoor = () => new Response(null, { status: 302, headers: { ...CLOSED, Location: "/brain" } });

const thePage = () => new Response(page(), { headers: {
  ...CLOSED, "Content-Type": "text/html; charset=utf-8",
  "Content-Security-Policy": "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; font-src data:; img-src data:; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
} });

/** What the page may ask of the memories with the tools of AIs, all of which only read. What the owner changes there goes through control.js. */
const FOR_THE_PAGE = ["brain_page_data", "read_memory", "search_memory", "see_picture"];
/** Until version 4 a browser stayed signed in for 30 days, with a cookie. */
const NO_COOKIE = { "Set-Cookie": "__Host-brain=; Path=/; Max-Age=0; Secure; HttpOnly; SameSite=Strict" };

/**
 * For the owner's browser, at an address that lasts. It takes two things: a key that the phone made for this, which stands
 * behind the # in the link, and a code from the owner's authenticator app. Neither gets anybody in without the other. The owner wants to be asked for a code each time
 * that the page is opened, so what proves it stays in the page's memory, never in the browser's, and is gone with the page.
 */
export async function brainDoor(request, memory) {
  if (request.method === "GET") return thePage();
  if (request.method !== "POST") return new Response(null, { status: 405, headers: { Allow: "GET, POST" } });
  const reply = await open(request, async (hash, key) => {
    const sent = await body(request, LARGEST_SYNC);
    const say = (thing, more) => Response.json(thing, { headers: more });
    const entered = sent?.do === "protect" ? await memory.protect(key, hash, sent.secret, sent.code) : sent?.do === "enter" ? await memory.enter(key, hash, sent.code) : undefined;
    if (entered === null) return refuse();
    if (entered) return say(entered, NO_COOKIE);
    const pass = request.headers.get("X-Pass");
    const guest = await memory.forPage(key, hash, pass);
    if (!guest) return refuse();
    const { memories, ...state } = guest;
    if (state.state === "new") return say({ ...state, ...invitation(newSecret()) });
    if (memories && sent?.do === "file") return say({ ...state, result: await memories.files.does(sent.file, "brain page") });
    if (memories && sent?.do === "control") return say({ ...state, result: await control(sent.name, sent.given, { shared: memory, memories, key, hash }) ?? {} });
    // The key to this page for a new device, locked by this browser so that only that one can open it. It isn't opened here.
    if (memories && sent?.do === "hand") {
      if (!isMeeting(sent.to) || !/^[\w-]{100,300}$/.test(sent.box)) throw new Refused("That code isn’t complete. Scan it again.");
      await memory.hand(hashOf(sent.to), sent.box);
      return say({ ...state, handed: true });
    }
    // The owner's link for the camera of another phone. Only for somebody who has given a code.
    if (memories && sent?.do === "link") return say({ ...state, ...squares(`${siteOf(request)}/brain#${key}`) });
    if (!memories || sent?.do !== "ask") return say(state);
    if (!FOR_THE_PAGE.includes(sent.name)) throw new Refused("The page doesn't ask that.");
    const { result, error } = await answer({ jsonrpc: "2.0", id: 1, method: "tools/call", params: { name: sent.name, arguments: sent.given ?? {} } }, { name: "", mayAdd: false, memories, site: siteOf(request) });
    if (error) throw new Refused(error.message);
    if (sent.name !== "brain_page_data") return say({ ...state, result });
    // So that the page can ask every minute whether anything has changed.
    const { made, ...brain } = result.structuredContent.brain;
    const mark = createHash("sha256").update(JSON.stringify(brain)).digest("base64url");
    return say({ ...state, mark, ...(mark !== sent.mark && { result }) });
  }, () => meeting(request, memory));
  for (const [name, value] of Object.entries(CLOSED)) reply.headers.set(name, value);
  return reply;
}

/** The public key of a browser that has nothing yet: 65 bytes, a point on P-256. */
const isMeeting = (value) => typeof value === "string" && /^B[A-P][\w-]{85}$/.test(value);

/**
 * For a browser without a key. It shows a QR code with a public key that it has just made. A browser that is signed in and
 * scans that code locks its own key for it (see brain-door.js), and it is fetched here. Whoever else asks gets something
 * that they can't open, and nothing is written for a stranger. Without a code from the authenticator app, the key opens nothing.
 */
async function meeting(request, memory) {
  const sent = await body(request, LARGEST_CALL);
  if (!isMeeting(sent?.to)) return refuse();
  if (sent.do === "meet") return Response.json(squares(`${siteOf(request)}/brain#new.${sent.to}`));
  if (sent.do === "fetch") return Response.json({ box: await memory.handed(hashOf(sent.to)) });
  return refuse();
}

/** Everyone without the right key gets the same short refusal, whatever they ask for. */
async function open(request, enter, without = refuse) {
  try {
    const key = /^Bearer ([\w-]{43})$/.exec(request.headers.get("Authorization") ?? "")?.[1];
    return key ? await enter(hashOf(key), key) : request.headers.has("Authorization") ? refuse() : await without();
  } catch (error) {
    if (error instanceof Refused) return Response.json({ error: error.message }, { status: 400 });
    if (error instanceof OtherPhone) return Response.json({ error: "This holds the memories of another phone." }, { status: 409 });
    if (error instanceof Moved) return Response.json({ error: "The website holds the main copy now. Update Saraswati on this phone." }, { status: 410 });
    if (error instanceof NotMoved) return Response.json({ error: "The phone still holds the main copy." }, { status: 412 });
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

const list = Array.isArray;
const isText = (value, most) => typeof value === "string" && value.length > 0 && value.length <= most;
const isHash = (value) => isText(value, 64);
const isPair = (value) => list(value) && value.length === 2 && value.every(isId);
const isId = (value) => isText(value, 64);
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
  expect(list(links) && links.every(isPair));
  expect(list(keys) && keys.length <= 20 && keys.every((key) => /^[0-9a-f]{64}$/.test(key?.hash) && isText(key.name, 40)));
  expect(list(taken) && taken.every(isId));
}

const MOST_PICTURES = 5_000;
const MOST_PAGES = 200;

function checkedPictures(all) {
  expect(list(all) && all.length <= MOST_PICTURES && all.every((one) => list(one) && isId(one[0]) && isText(one[1], 64) && Number.isInteger(one[2]) && one[2] > 0 && one[2] <= MOST_PAGES));
  expect(new Set(all.map(([id]) => id)).size === all.length);
  return all;
}

/** Only JPEGs, so that nothing else can be put before an AI or in the page. */
function checkedShown(pictures) {
  expect(list(pictures) && pictures.every((one) => isId(one?.id) && isText(one.state, 64) && Number.isInteger(one.page) && one.page >= 0 && isText(one.data, LARGEST_SYNC) && /^\/9j\/[A-Za-z0-9+/]*={0,2}$/.test(one.data)));
  return pictures;
}

function checkedBack(from) {
  expect(from === "" || isId(from));
  return from;
}

function checkedHave(sent) {
  expect((sent.since == null || isText(sent.since, 64)) && list(sent.have) && sent.have.every((item) => list(item) && item.length === 2 && isId(item[0]) && isHash(item[1])));
  return sent;
}

function checkedChanges(changes) {
  expect(list(changes) && changes.length <= 5_000);
  return changes.map(({ put, drop, link, unlink, made, base }) => {
    expect([put, drop, link, unlink].filter(Boolean).length === 1 && (base == null || isHash(base)));
    if (put) checkedItems([put], true);
    else expect(isId(drop) || isPair(link ?? unlink));
    return { put, drop, link, unlink, made: made === true || undefined, base: base ?? undefined };
  });
}

function checkedTopics(topics) {
  expect(list(topics) && topics.every((topic) => isId(topic?.id) && isText(topic.name, 200) && typeof topic.summary === "string" && topic.summary.length <= 2_000 && list(topic.members) && topic.members.every(isId)));
  expect(new Set(topics.map((topic) => topic.id)).size === topics.length);
  return topics;
}

/** The same as a phone sends with each sync until then, with nothing left out. */
function checkedMain(sent) {
  checkedAll({ ...sent, keys: [], taken: [] });
  expect(sent.gone && sent.made && sent.layers);
  return sent;
}

function checkedArranged({ layers, was }) {
  expect([layers, was].every((one) => typeof one === "object" && one !== null && isLayers(one)));
  return { now: layers, was };
}

function checkedDoor(door) {
  expect(["open", "shut", "allow", "pc"].includes(door.op) && /^[0-9a-f]{64}$/.test(door.hash));
  if (door.op === "open" || door.op === "pc") expect(isText(door.name, 40) && /^[\w-]{43}$/.test(door.key) && hashOf(door.key) === door.hash);
  return door;
}

const isWords = (value) => value == null || isText(value, 2_000);

function isLayers({ shelves, undecided = {}, settled = [] }) {
  return list(shelves) && shelves.every((shelf) => isId(shelf?.id) && isText(shelf.name, 200) && (shelf.parent == null || isId(shelf.parent)) && isText(shelf.kind, 20) &&
    list(shelf.members) && shelf.members.every(isId) && [shelf.goal, shelf.step, shelf.due].every(isWords)) && new Set(shelves.map((shelf) => shelf.id)).size === shelves.length &&
    list(settled) && settled.every(isId) && typeof undecided === "object" && undecided !== null && Object.values(undecided).every((between) => list(between) && between.every(isId));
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
  checkedTopics(sent.topics);
  expect((sent.gone === undefined || (list(sent.gone) && sent.gone.every(isId))) && (sent.made === undefined || (list(sent.made) && sent.made.every(isPair))));
  expect(sent.answered === undefined || (list(sent.answered) && sent.answered.every(isId)));
  expect(sent.layers === undefined || isLayers(sent.layers));
  expect(sent.site === undefined || typeof sent.site === "boolean");
  expect(sent.settled === undefined || (list(sent.settled) && sent.settled.every(Number.isSafeInteger)));
  return sent;
}
