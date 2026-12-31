import assert from "node:assert/strict";
import { createHash, randomBytes } from "node:crypto";
import { existsSync, mkdtempSync, readdirSync, readFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { beforeEach, test } from "node:test";
import { createClient } from "@libsql/client";
import { codeAt, isPass, passFor, stepAt, stepOf, squares } from "../lib/codes.js";
import { LARGEST_FILE, PIECE } from "../lib/files.js";
import { brainDoor, guestDoor, ownerDoor, seeDoor } from "../lib/doors.js";
import { meaning } from "../lib/meaning.js";
import { SharedMemory } from "../lib/memory.js";
import { PAGE, page } from "../lib/page.js";
import { birthdaysIn, nameOf, tasksIn, tracksIn } from "../lib/seen.js";

// Knocks on both doors as Vercel does, with a real libSQL database in a file. Every memory here is made up.
const folder = mkdtempSync(join(tmpdir(), "memory-"));
const database = createClient({ url: `file:${join(folder, "test.db")}` });
const memory = new SharedMemory(database);
const newKey = () => randomBytes(32).toString("base64url");
const hash = (key) => createHash("sha256").update(key).digest("hex");
const phone = newKey(), claude = newKey(), reader = newKey();
const keys = [{ hash: hash(claude), name: "Claude", mayAdd: true }, { hash: hash(reader), name: "Reader", mayAdd: false }];
const item = (id, text, kind = "note", at = 1_766_000_000_000) => ({ id, text, kind, created: at, updated: at });
const cake = item("cake", "Birthday cake idea: lemon drizzle with almonds");
const priya = item("priya", "My sister Priya is allergic to nuts", "fact");
const lake = item("lake", "The café by the lake opens at eight");

const send = (path, key, body, method = "POST") => {
  const request = new Request(`https://example.com${path}`, {
    method, headers: { "Content-Type": "application/json", ...(key && { Authorization: `Bearer ${key}` }) }, body: body === undefined ? undefined : JSON.stringify(body),
  });
  return path === "/owner" ? ownerDoor(request, memory, hash(phone)) : guestDoor(request, memory);
};
const sync = async (items, more = {}) => {
  const reply = await send("/owner", phone, { items, links: [], keys, taken: [], ...more });
  assert.equal(reply.status, 200, await reply.clone().text());
  return reply.json();
};
const letIn = new Set();
const rpc = async (key, method, params) => (await send("/mcp", key, { jsonrpc: "2.0", id: 1, method, params })).json();
const use = async (key, name, given) => {
  // As when Jarvis is opened after an AI has used its key for the first time.
  if (!letIn.has(key)) await rpc(key, "tools/call", { name: "recent_memories", arguments: {} });
  if (!letIn.has(key)) await send("/owner", phone, { news: true });
  letIn.add(key);
  const { result } = await rpc(key, "tools/call", { name, arguments: given });
  return { text: result.content[0].text, failed: result.isError };
};
const search = async (query) => {
  const { text } = await use(claude, "search_memory", { query, everywhere: true });
  return text.startsWith("[") ? JSON.parse(text) : [];
};

beforeEach(async () => {
  letIn.clear();
  assert.equal((await send("/owner", phone, { wipe: true })).status, 200);
});

test("refuses everyone without the right key", async () => {
  await sync([priya]);
  for (const [path, key] of [["/owner", null], ["/owner", claude], ["/owner", newKey()], ["/mcp", null], ["/mcp", phone], ["/mcp", newKey()], ["/mcp", "short"]]) {
    const reply = await send(path, key, { jsonrpc: "2.0", id: 1, method: "tools/list" });
    assert.equal(reply.status, 401, `${path} ${key}`);
    assert.doesNotMatch(await reply.text(), /Priya/);
  }
  const request = () => new Request("https://example.com/owner", { method: "POST", headers: { Authorization: `Bearer ${phone}` }, body: '{"wipe":true}' });
  for (const code of [undefined, "", hash(claude)]) assert.equal((await ownerDoor(request(), memory, code)).status, 401, "Nobody gets in before the phone's code is set");
  await sync([priya], { keys: [keys[1]] });
  assert.equal((await send("/mcp", claude, { jsonrpc: "2.0", id: 1, method: "ping" })).status, 401, "A cancelled key stops at once");
});

test("finds memories by their words, with what is linked to them", async () => {
  await sync([cake, priya, lake], { links: [["cake", "priya"]] });
  const [found, ...others] = await search("What was the birthday cakes idea?");
  assert.equal(found.id, "cake");
  assert.deepEqual(found.linkedTo, [{ id: "priya", text: priya.text }]);
  assert.deepEqual(others, []);
  assert.equal((await search("cafe"))[0].id, "lake");
  await sync([lake, item("hindi", "मुझे चाय पसंद है")]);
  assert.equal((await search("चाय"))[0].id, "hindi");
  for (const odd of ['"', "* OR text:", "NEAR(", "what is it", "Peru", "'; DROP TABLE items; --"]) assert.deepEqual(await search(odd), [], odd);
});

test("lists what is from a certain time", async () => {
  const at = (day) => Date.parse(`${day}T18:00:00Z`);
  await sync([item("a", "In February", "note", at("2026-02-28")), item("b", "Early March", "note", at("2026-03-01")), item("c", "Late March", "note", at("2026-03-31")), item("d", "In April", "note", at("2026-04-01"))]);
  const during = async (given) => JSON.parse((await use(claude, "recent_memories", given)).text).map((one) => one.id);
  assert.deepEqual(await during({ from: "2026-03-01", until: "2026-03-31" }), ["c", "b"]);
  assert.deepEqual(await during({ from: "2026-03-02" }), ["d", "c"]);
  assert.deepEqual(await during({ until: "2026-03-01" }), ["b", "a"]);
  assert.deepEqual(await during({}), ["d", "c", "b", "a"]);
  assert.match((await use(claude, "recent_memories", { from: "2027-01-01" })).text, /Nothing/);
  for (const from of ["last week", "2026-02-31", "2026-3-1", 7]) assert.equal((await use(claude, "recent_memories", { from })).failed, true, String(from));
});

test("a memory that is gone from the phone is gone here", async () => {
  await sync([cake, priya], { links: [["cake", "priya"]] });
  await sync([cake]);
  assert.deepEqual(await search("Priya"), []);
  assert.deepEqual((await search("cake"))[0].linkedTo, []);
  await sync([{ ...cake, text: "Buy candles", updated: cake.updated + 1 }]);
  assert.deepEqual(await search("almonds"), []);
  assert.equal((await search("candles")).length, 1);
});

test("an addition reaches other AIs at once, and the phone takes it over", async () => {
  await sync([cake]);
  const said = await use(claude, "remember", { text: "The party is on 4 March", linkTo: ["cake"] });
  assert.equal(said.failed, false);
  assert.equal((await use(claude, "remember", { text: "the party is on 4 march" })).text, "That was remembered already.");
  assert.match((await use(reader, "search_memory", { query: "party" })).text, /"addedBy": "Claude"/);

  const { added, keys: used } = await sync([cake]);
  assert.equal(added.length, 1);
  assert.deepEqual([added[0].text, added[0].source, added[0].links], ["The party is on 4 March", "Claude", ["cake"]]);
  assert.ok(used.find((key) => key.hash === hash(claude)).used > 0);
  const id = added[0].id;
  assert.deepEqual((await sync([cake, item(id, added[0].text)], { links: [["cake", id]], taken: [id] })).added, []);
  assert.deepEqual((await search("party")).map((found) => found.linkedTo[0].id), ["cake"]);
  assert.deepEqual((await sync([cake])).added, [], "Forgotten on the phone, so it doesn't come back");
  assert.deepEqual(await search("party"), []);

  await use(claude, "remember", { text: "Balloons are blue" });
  const refused = (await sync([cake])).added[0].id;
  assert.deepEqual((await sync([cake], { taken: [refused] })).added, [], "The phone may also turn one down");
  assert.deepEqual(await search("balloons"), []);
});

test("refuses secrets, unknown links and AIs that may only read", async () => {
  await sync([cake]);
  for (const text of ["My password is hunter2", "Card 4111 1111 1111 1111", "password hunter2", "The wifi is Tr0ub4dor&3", "Use sk-ant-api03-abcdefghijklmnop", "x".repeat(2_001), " "]) assert.equal((await use(claude, "remember", { text })).failed, true, text.slice(0, 30));
  assert.equal((await use(claude, "remember", { text: "Ring 020 7946 0018 about the party" })).failed, false);
  assert.equal((await use(claude, "remember", { text: "Hats", linkTo: ["nowhere"] })).failed, true);
  assert.ok((await rpc(reader, "tools/call", { name: "remember", arguments: { text: "Hats" } })).error);
  const told = [(await rpc(reader, "initialize")).result.instructions, ...(await rpc(claude, "tools/list")).result.tools.map((tool) => tool.description)];
  for (const text of told) assert.match(text, /[Oo]nly .*when the owner asks for it in this chat/);
  assert.deepEqual((await rpc(reader, "tools/list")).result.tools.map((tool) => tool.name), ["search_memory", "recent_memories", "show_brain", "see_picture", "brain_page_data", "list_categories", "read_category", "list_topics", "read_topic", "read_memory", "list_files", "read_file", "memory_status"]);
});

test("speaks the protocol", async () => {
  await sync([]);
  assert.equal((await rpc(claude, "initialize", { protocolVersion: "2025-06-18" })).result.protocolVersion, "2025-06-18");
  assert.equal((await rpc(claude, "initialize", { protocolVersion: "1999-01-01" })).result.protocolVersion, "2025-11-25");
  assert.equal((await rpc(claude, "prompts/list")).error.code, -32601);
  assert.equal((await send("/mcp", claude, { jsonrpc: "2.0", method: "notifications/initialized" })).status, 202);
  assert.equal((await send("/mcp", claude, undefined, "GET")).status, 405);
  assert.equal((await send("/owner", phone, { items: "all" })).status, 400);
});

test("two thousand memories sync and are searched quickly", async () => {
  const many = Array.from({ length: 2_000 }, (_, at) => item(`m${at}`, `Made-up memory ${at} about box ${at * 7}`));
  await sync(many);
  const start = performance.now();
  await sync(many);
  assert.equal((await search("box 7007"))[0].id, "m1001");
  assert.ok(performance.now() - start < 3_000);
});

// ---- As phones send it since 0.4.7 ----

const owner = async (body) => {
  const reply = await send("/owner", phone, body);
  assert.equal(reply.status, 200, await reply.clone().text());
  return reply.json();
};
const stamped = (thing) => ({ ...thing, hash: hash(JSON.stringify(thing)) });
const update = async (things, more = {}) => {
  const all = things.map(stamped);
  const reply = await owner({ all: all.map((thing) => [thing.id, thing.hash]), links: [], keys, topics: [], taken: [], ...more });
  if (reply.missing.length) await owner({ give: all.filter((thing) => reply.missing.includes(thing.id)) });
  while ((await owner({ place: true })).left);
  return reply;
};
const party = { id: "t1", name: "Priya's party", summary: "Ideas for a cake that Priya can eat.", members: ["cake", "priya"] };

test("the phone only sends the words of what is new", async () => {
  assert.deepEqual((await update([cake, priya])).missing, ["cake", "priya"]);
  assert.deepEqual((await update([cake, priya])).missing, []);
  assert.deepEqual((await update([{ ...cake, text: "Birthday cake idea: chocolate" }, lake])).missing, ["cake", "lake"]);
  assert.equal((await search("lemon drizzle almonds")).filter((one) => /lemon/.test(one.text)).length, 0);
  assert.equal((await search("Priya allergic")).filter((one) => one.id === "priya").length, 0);
  // Between hearing of a change and getting the words, the old ones are gone already.
  await owner({ all: [["lake", "other"]], links: [], keys, topics: [], taken: [] });
  assert.match((await use(claude, "recent_memories", {})).text, /Nothing/);
  await sync([lake]);
  assert.deepEqual((await update([lake])).missing, ["lake"], "After an older version of the app everything is sent once more");
});

test("a topic can be read as a whole, and goes with its memories", async () => {
  await update([cake, priya, lake], { links: [["cake", "priya"]], topics: [party] });
  assert.deepEqual(JSON.parse((await use(reader, "list_topics", {})).text), [{ id: "t1", name: party.name, summary: party.summary, memories: 2 }]);
  const topic = JSON.parse((await use(reader, "read_topic", { topic: "priya's party" })).text);
  assert.equal(topic.summaryByJarvis, party.summary);
  assert.deepEqual(topic.memories.map((one) => [one.id, one.linkedTo.map((other) => other.id)]).sort(), [["cake", ["priya"]], ["priya", ["cake"]]]);
  assert.equal((await use(reader, "read_topic", { topic: "whales" })).failed, true);
  await update([lake]);
  assert.match((await use(reader, "list_topics", {})).text, /Nothing/);
});

test("a long file is found by its parts and read in stretches", async () => {
  const filler = "Clouds drift over quiet hills while people walk home. ".repeat(300);
  const lecture = { ...item("pdf", `${filler}\n\nInflation is a rise in what things cost.\n\n${filler}`), title: "Economics lecture 3", file: "PDF" };
  await update([lecture, lake]);
  const [found] = await search("economics inflation");
  assert.equal(found.title, "Economics lecture 3");
  assert.ok(found.onlyPart && found.text.length <= 900);
  const first = JSON.parse((await use(reader, "read_memory", { id: "pdf" })).text);
  const rest = JSON.parse((await use(reader, "read_memory", { id: "pdf", from: first.goesOnAt })).text);
  assert.equal(first.text + rest.text, lecture.text);
  assert.equal(rest.goesOnAt, undefined);
});

test("news is what other AIs added", async () => {
  await update([cake]);
  await use(claude, "remember", { text: "The party starts at six", linkTo: ["cake"] });
  const { added: [party] } = await owner({ news: true });
  assert.deepEqual([party.text, party.source, party.links], ["The party starts at six", "Claude", ["cake"]]);
  await update([cake], { taken: [party.id] });
  assert.deepEqual((await owner({ news: true })).added, []);
});

test("refuses what no phone would send", async () => {
  const whole = { all: [], links: [], keys, topics: [], taken: [] };
  for (const bad of [{ ...whole, all: [["a", ""]] }, { ...whole, all: [["a", "1"], ["a", "2"]] }, { ...whole, topics: [{ id: "a" }] }, { ...whole, topics: undefined }, { give: [item("a", "Without a hash")] }, { give: "all" }]) {
    assert.equal((await send("/owner", phone, bad)).status, 400, JSON.stringify(bad));
  }
});

test("nothing that the owner said can be read in the database", async () => {
  await update([{ ...cake, title: "Party plans" }, priya], { links: [["cake", "priya"]], topics: [party] });
  await use(claude, "remember", { text: "Balloons are blue", linkTo: ["cake"] });
  await database.execute("PRAGMA wal_checkpoint(TRUNCATE)");
  const stored = readdirSync(folder).map((name) => readFileSync(join(folder, name)).toString("latin1")).join("\n");
  assert.ok(stored.includes("Claude"), "The names of the guests aren't hidden");
  for (const word of ["Birthday", "lemon", "drizzl", "Priya", "allerg", "Party", "Balloon", "blue", phone, claude, stamped(priya).hash]) assert.ok(!stored.includes(word), word);
});

test("an AI is let in once the phone has been there, and at once with a new key", async () => {
  await update([cake]);
  const first = (await rpc(claude, "tools/call", { name: "search_memory", arguments: { query: "cake" } })).result;
  assert.equal(first.isError, true);
  assert.match(first.content[0].text, /open Jarvis/);
  assert.equal((await rpc(claude, "tools/list")).result.tools.length, 18);
  await owner({ news: true });
  assert.match((await rpc(claude, "tools/call", { name: "search_memory", arguments: { query: "cake" } })).result.content[0].text, /lemon/);

  const cursor = newKey();
  const more = { keys: [...keys, { hash: hash(cursor), name: "Cursor", mayAdd: false }], fresh: { hash: hash(cursor), key: cursor } };
  await update([cake], more);
  assert.match((await rpc(cursor, "tools/call", { name: "search_memory", arguments: { query: "cake" } })).result.content[0].text, /lemon/);
  assert.equal((await send("/owner", phone, { all: [], links: [], topics: [], taken: [], ...more, fresh: { hash: hash(claude), key: cursor } })).status, 400);
});

test("locks a database from an older release, and asks the phone for everything again", async () => {
  const old = createClient({ url: `file:${join(mkdtempSync(join(tmpdir(), "memory-")), "old.db")}` });
  await old.batch([
    "CREATE TABLE items(id TEXT PRIMARY KEY, kind TEXT NOT NULL, text TEXT NOT NULL, size INTEGER NOT NULL, source TEXT, created INTEGER NOT NULL, updated INTEGER NOT NULL)",
    "CREATE TABLE words(word TEXT NOT NULL, item TEXT NOT NULL, PRIMARY KEY(word, item))",
    "CREATE TABLE links(first TEXT NOT NULL, second TEXT NOT NULL, PRIMARY KEY(first, second))",
    "CREATE TABLE keys(hash TEXT PRIMARY KEY, name TEXT NOT NULL, may_add INTEGER NOT NULL, used INTEGER)",
    "INSERT INTO items VALUES('tea', 'note', 'Tea steeps for four minutes', 4, NULL, 1, 1)",
    "INSERT INTO items VALUES('pot', 'note', 'The pot is chipped', 2, 'Claude', 2, 2)",
    "INSERT INTO links VALUES('pot', 'tea')",
    `INSERT INTO keys VALUES('${hash(claude)}', 'Claude', 1, 5)`,
  ], "write");
  const door = new SharedMemory(old, async () => null);
  const call = async (body) => ownerDoor(new Request("https://example.com/owner", { method: "POST", headers: { Authorization: `Bearer ${phone}` }, body: JSON.stringify(body) }), door, hash(phone));
  assert.equal((await door.forGuest(claude, hash(claude))).memories, null);
  assert.equal((await call({ news: true })).status, 400, "So the phone sends everything");
  const { added } = await (await call({ items: [item("tea", "Tea steeps for four minutes")], links: [], keys: [keys[0]], taken: [] })).json();
  assert.deepEqual(added.map((one) => [one.text, one.source, one.links]), [["The pot is chipped", "Claude", ["tea"]]]);
  assert.equal((await (await door.forGuest(claude, hash(claude))).memories.recent(5)).length, 2);
  const tables = (await old.execute("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'")).rows.map((row) => row.name);
  assert.deepEqual(tables.sort(), ["boxes", "changes", "copies", "doors", "files", "handed", "keys", "orders", "pages", "past", "pictures", "pieces", "requests", "shelves"]);
});

test("keeps everything when a phone with another key comes, until the owner starts afresh", async () => {
  await update([cake]);
  const other = newKey();
  const come = async (body) => (await ownerDoor(new Request("https://example.com/owner", { method: "POST", headers: { Authorization: `Bearer ${other}` }, body: JSON.stringify(body) }), memory, hash(other))).status;
  const count = async () => (await database.execute("SELECT count(*) AS n FROM boxes")).rows[0].n;
  for (const body of [{ news: true }, { back: "" }, { wipe: true }, { all: [], links: [], keys: [], topics: [], taken: [] }]) {
    assert.equal(await come(body), 409);
    assert.equal(await count(), 1);
  }
  assert.equal((await search("cake"))[0]?.id, cake.id, "The AIs that were let in still find it");
  assert.equal(await come({ afresh: true }), 200);
  assert.equal(await count(), 0);
  assert.equal(await come({ news: true }), 400);
});

test("gives a phone that was set up anew everything back, and changes nothing", async () => {
  const many = Array.from({ length: 70 }, (_, at) => item(`n${String(at).padStart(3, "0")}`, `${at} ${"long ".repeat(9_000)}`));
  await update([cake, ...many], { gone: ["old"] });
  const seen = [];
  let from = "", rounds = 0, first;
  do {
    const reply = await (await send("/owner", phone, { back: from })).json();
    first ??= reply;
    seen.push(...reply.items);
    from = reply.next;
    rounds++;
  } while (from !== undefined);
  assert.ok(rounds > 1);
  assert.deepEqual(seen.map((one) => one.id).sort(), [cake, ...many].map((one) => one.id).sort());
  assert.equal(seen.find((one) => one.id === cake.id).text, cake.text);
  assert.deepEqual(first.gone, ["old"]);
  assert.equal((await database.execute("SELECT count(*) AS n FROM boxes")).rows[0].n, 71);
});

test("a search begins at the right note and follows its links, unless the whole brain is asked for", async () => {
  const boat = item("boat", "The boat is called Heron"), engine = item("engine", "Its engine needs a new belt"), shop = item("shop", "The shop in Whitby sells a belt for the Heron"), far = item("far", "Whitby has good chips");
  const other = item("other", "A heron stood in the garden"), wood = item("wood", "Oak lasts longest");
  await sync([boat, engine, shop, far, other, wood], { links: [["boat", "engine"], ["engine", "shop"], ["engine", "wood"], ["far", "shop"]] });
  const go = async (given) => JSON.parse((await use(reader, "search_memory", given)).text);
  const way = await go({ query: "what is the boat Heron called" });
  assert.equal(way.startedAt.id, "boat");
  // Linked directly, it is there without a word in common. Further away, only what fits is.
  assert.deepEqual(way.linked.map((one) => [one.id, one.steps, one.through]).sort(), [["engine", 1, boat.text], ["shop", 2, engine.text]]);
  assert.deepEqual(way.notLinked, [{ id: "other", text: other.text }]);
  const short = await go({ query: "boat Heron", limit: 2 });
  assert.deepEqual([short.linked.length, short.moreLinked], [1, 1]);
  assert.equal((await go({ query: "boat Heron", limit: 1 })).linked.length, 0);

  assert.deepEqual(await go({ query: "boat Heron", startAt: "other" }).then((one) => [one.startedAt.id, one.linked]), ["other", []]);
  assert.equal((await use(reader, "search_memory", { query: "boat", startAt: "nowhere" })).failed, true);
  assert.equal((await use(reader, "search_memory", { query: "zebra" })).text, "Nothing was found.");
  assert.deepEqual((await go({ query: "boat Heron", everywhere: true })).map((one) => one.id).sort(), ["boat", "other", "shop"]);
});

test("a search along the links stays in the category or topic that was asked for", async () => {
  await update([cake, priya, lake], { links: [["cake", "priya"], ["cake", "lake"]], topics: [party] });
  const { startedAt, linked } = JSON.parse((await use(reader, "search_memory", { query: "cake", topic: party.id })).text);
  assert.deepEqual([startedAt.id, linked.map((one) => one.id)], ["cake", party.members.filter((id) => id !== "cake" && id !== "lake")]);
});

test("finds what is meant in other words", { skip: !(await meaning()) && "The model isn't here: npm run postinstall" }, async () => {
  const mind = [["nuts", "I'm allergic to penicillin"], ["rent", "My rent goes up to seven hundred in April"], ["fly", "I'm terrified of flying"], ["cat", "The vet said Biscuit is overweight"], ["maya", "My sister Maya lives in Leeds"]];
  await update(mind.map(([id, text]) => item(id, text)));
  for (const [query, id] of [["Which medicines should I avoid?", "nuts"], ["How much will my flat cost?", "rent"], ["Would I enjoy a trip by plane?", "fly"], ["Does my pet need a diet?", "cat"]]) {
    assert.equal((await search(query))[0]?.id, id, query);
  }
  await use(claude, "remember", { text: "I keep my passport in the desk" });
  assert.equal((await search("Where are my travel documents?"))[0].text, "I keep my passport in the desk", "An addition is found by meaning at once");
});

// ---- The owner's PC, which has a key of its own ----

const pc = newKey();
const withPc = { keys: [...keys, { hash: hash(pc), name: "PC", mayAdd: false, device: true }], gone: [], made: [] };
const connect = (things, more = {}) => update(things, { ...withPc, fresh: { hash: hash(pc), key: pc }, ...more });
const ask = async (body) => {
  const reply = await send("/owner", pc, body);
  assert.equal(reply.status, 200, await reply.clone().text());
  return reply.json();
};
const mirror = (things = [], since = null) => ask({ since, have: things.map((thing) => [thing.id, stamped(thing).hash]) });
const put = (thing, before) => ({ put: stamped(thing), base: before && stamped(before).hash });
const ids = (things) => things.map((thing) => thing.id).sort();

test("the PC gets what the phone has, and only what is new to it", async () => {
  await connect([cake, priya], { links: [["cake", "priya"]], made: [["cake", "priya"]], topics: [party] });
  const first = await mirror();
  assert.deepEqual(first.items.map(({ id, text }) => [id, text]).sort(), [["cake", cake.text], ["priya", priya.text]]);
  assert.deepEqual([first.links, first.made, first.topics, first.more], [[["cake", "priya"]], [["cake", "priya"]], [party], false]);
  assert.deepEqual(await mirror([cake, priya], first.stamp), { stamp: first.stamp });
  await update([cake, priya], { ...withPc, links: [["cake", "priya"]], made: [["cake", "priya"]], topics: [party] });
  assert.deepEqual(await mirror([cake, priya], first.stamp), { stamp: first.stamp }, "The same again isn't news");
  const later = { ...cake, text: "Birthday cake idea: chocolate" };
  await update([later, priya], withPc);
  assert.deepEqual((await mirror([cake, priya], first.stamp)).items.map((one) => one.text), [later.text]);
});

test("what the PC did waits for the phone, and nothing is overwritten meanwhile", async () => {
  await connect([cake, priya, lake]);
  const changed = { ...cake, text: "Birthday cake idea: chocolate", updated: cake.updated + 5 };
  const tea = item("tea", "Tea steeps for four minutes");
  await ask({ changes: [put(changed, cake), put(tea), { drop: "lake", base: stamped(lake).hash }, { link: ["tea", "cake"] }] });
  assert.match((await search("birthday cake"))[0].text, /chocolate/, "AIs see it at once");
  assert.deepEqual((await search("tea minutes"))[0].linkedTo.map((one) => one.id), ["cake"]);
  assert.deepEqual((await search("lake café")).filter((one) => one.id === "lake"), []);

  // The phone tells what it has before it has heard of any of this, as an older version always would.
  const reply = await update([cake, priya, lake], withPc);
  assert.deepEqual(reply.missing, []);
  assert.deepEqual(reply.changes.map(({ at, ...change }) => change.put?.id ?? change.drop ?? change.link), ["cake", "tea", "lake", ["tea", "cake"]]);
  assert.equal(reply.changes[0].base, stamped(cake).hash);
  assert.match((await search("birthday cake"))[0].text, /chocolate/);
  const busy = await mirror([changed, priya, tea]);
  assert.deepEqual([busy.items, busy.gone, busy.lost, busy.open.sort(), busy.links], [[], [], [], ["cake", "lake", "tea"], [["cake", "tea"]]]);

  const settled = reply.changes.map((change) => change.at);
  assert.deepEqual((await update([changed, priya, tea], { ...withPc, gone: ["lake"], links: [["cake", "tea"]], settled })).changes, undefined);
  const after = await mirror([changed, priya, tea]);
  assert.deepEqual([after.items, after.gone, after.lost, after.open], [[], [], [], []]);
});

test("forgotten and lost are not the same", async () => {
  await connect([cake, priya, lake]);
  await update([lake], { ...withPc, gone: ["priya"] });
  const { gone, lost } = await mirror([cake, priya, lake]);
  assert.deepEqual([gone, lost], [["priya"], ["cake"]]);
});

test("the PC leaves alone what is still on its way from the phone", async () => {
  await connect([cake, priya]);
  await owner({ all: [["cake", "new"], ["priya", stamped(priya).hash]], links: [], topics: [], taken: [], ...withPc });
  const { gone, lost, open, items } = await mirror([cake, priya]);
  assert.deepEqual([gone, lost, open, items], [[], [], ["cake"], []]);
});

test("an answer about an older text doesn't undo a change from the PC", async () => {
  await connect([cake]);
  const mine = { ...cake, text: "Birthday cake idea: carrot", updated: cake.updated + 9 };
  const asked = { ...cake, text: "Birthday cake idea: plum", updated: cake.updated + 3 };
  assert.deepEqual((await owner({ all: [["cake", stamped(asked).hash]], links: [], topics: [], taken: [], ...withPc })).missing, ["cake"]);
  await ask({ changes: [put(mine, cake)] });
  await owner({ give: [stamped(asked)] });
  assert.match((await search("birthday cake"))[0].text, /carrot/);
  assert.equal((await owner({ news: true })).changes.length, 1);
});

test("the PC can't do what is the phone's alone, and is shut out at once", async () => {
  await connect([cake]);
  for (const body of [{ wipe: true }, { news: true }, { items: [], links: [], keys: [], taken: [] }, { all: [], links: [], keys: [], topics: [], taken: [] }, { give: [stamped(cake)] },
    { changes: [{ put: cake }] }, { changes: [{}] }, { changes: [{ drop: "a", link: ["a", "b"] }] }, { have: [["a"]] }, null]) {
    assert.equal((await send("/owner", pc, body)).status, 400, JSON.stringify(body));
  }
  assert.equal((await send("/mcp", pc, { jsonrpc: "2.0", id: 1, method: "ping" })).status, 401);
  assert.equal((await send("/owner", claude, { have: [] })).status, 401);
  assert.equal((await search("cake")).length, 1);
  await update([cake]);
  assert.equal((await send("/owner", pc, { have: [] })).status, 401);
});

test("a lot goes to and fro in parts, in order", async () => {
  const many = Array.from({ length: 30 }, (_, at) => item(`n${at}`, `${at} ${"Clouds drift over quiet hills. ".repeat(4_000)}`));
  await connect([]);
  await ask({ changes: many.slice(0, 11).map((one) => put(one)) });
  await ask({ changes: many.slice(11).filter((_, at) => at < 11).map((one) => put(one)) });
  const got = [];
  for (let settled = []; ;) {
    const { changes } = await owner({ all: [], links: [], topics: [], taken: [], settled, ...withPc });
    if (!changes) break;
    got.push(...changes.map((change) => change.put.id));
    settled = changes.map((change) => change.at);
  }
  assert.deepEqual(got, many.slice(0, 22).map((one) => one.id));

  await connect([]);
  for (let from = 0; from < 30; from += 10) await owner({ all: many.slice(0, from + 10).map((one) => [one.id, stamped(one).hash]), links: [], topics: [], taken: [], ...withPc }).then(() => owner({ give: many.slice(from, from + 10).map(stamped) }));
  const had = [];
  while (true) {
    const reply = await mirror(had);
    had.push(...reply.items.map((one) => many.find((other) => other.id === one.id)));
    if (!reply.more) break;
  }
  assert.deepEqual(ids(had), ids(many));
});

test("nothing from the PC can be read in the database", async () => {
  await connect([cake]);
  await ask({ changes: [put(item("z", "Walrus parade on Tuesday"))] });
  await owner({ all: [["cake", stamped(cake).hash]], links: [], topics: [], taken: [], ...withPc, gone: ["forgotten-id"] });
  await database.execute("PRAGMA wal_checkpoint(TRUNCATE)");
  const stored = readdirSync(folder).map((name) => readFileSync(join(folder, name)).toString("latin1")).join("\n");
  for (const word of ["Walrus", "parade", "forgotten-id", pc]) assert.ok(!stored.includes(word), word);
});

test("still opens what was packed before short boxes were left as they are", async () => {
  const { Vault } = await import("../lib/vault.js");
  const { deflateRawSync } = await import("node:zlib");
  const { createCipheriv } = await import("node:crypto");
  const vault = new Vault(randomBytes(32));
  for (const thing of [{ words: ["lemon"] }, ["a"], "x", { text: "long ".repeat(900) }, { text: "नमस्ते £" }]) {
    assert.deepEqual(vault.open("one", vault.close("one", thing)), thing);
    const once = randomBytes(12), cipher = createCipheriv("aes-256-gcm", vault.key, once).setAAD(Buffer.from("one"));
    const before = Buffer.concat([once, cipher.update(deflateRawSync(JSON.stringify(thing))), cipher.final(), cipher.getAuthTag()]);
    assert.deepEqual(vault.open("one", before), thing);
  }
});

test("shelves make a search quick, find the same, and keep nothing that is gone", async () => {
  const store = createClient({ url: `file:${join(mkdtempSync(join(tmpdir(), "memory-")), "shelves.db")}` });
  const place = async (text) => Int8Array.from(createHash("sha512").update(text.replace(/^same /, "")).digest());
  const door = new SharedMemory(store, async () => ({ ask: place, place }));
  const call = async (body) => (await ownerDoor(new Request("https://example.com/owner", { method: "POST", headers: { Authorization: `Bearer ${phone}` }, body: JSON.stringify(body) }), door, hash(phone))).json();
  const many = Array.from({ length: 700 }, (_, n) => ({ ...item(`m${n}`, `Thing ${n} stands in room ${n % 90}`), hash: `h${n}`, updated: n }));
  const send = async (items) => {
    await call({ all: items.map((one) => [one.id, one.hash]), links: [], topics: [], made: [], gone: [], keys: [keys[0]], taken: [] });
    await call({ give: items });
  };
  const count = async (sql) => (await store.execute(`SELECT count(*) AS n FROM ${sql}`)).rows[0].n;
  await send(many);
  const memories = await door.forPhone(phone);
  const queries = ["thing 5", "room 17", "same Thing 44 stands in room 44", "nothing like it"];
  const ask = async (by) => [...(await Promise.all(queries.map((query) => by.search(query, 8)))), await by.recent(5)];

  // Placed by hand, so that nothing is on a shelf yet.
  const model = await door.model();
  for (const { id, item: box } of (await store.execute("SELECT id, item FROM boxes")).rows) await memories.place(model, { id, box, ...memories.vault.open(`item ${id}`, box) });
  assert.equal(await count("shelves"), 0);
  memories.shelve = async () => {};
  const before = await ask(memories);
  delete memories.shelve;
  await memories.shelve();
  assert.equal(await count("shelves"), 3);
  assert.equal(await count("boxes WHERE shelf IS NULL"), 0);
  assert.deepEqual(await ask(memories), before);
  // Another instance of the server has nothing in its own memory yet.
  const second = new SharedMemory(store, door.model);
  assert.deepEqual(await ask(await second.forPhone(phone)), before);

  // One is changed, one forgotten and one added, while the second instance still holds the old shelves.
  const [shelf] = (await store.execute("SELECT shelf FROM boxes WHERE id = 'm44'")).rows;
  const changed = [...many.filter((one) => one.id !== "m44" && one.id !== "m5"), { ...item("m5", "A walrus lives here"), hash: "new", updated: 5 }];
  const { missing } = await call({ all: changed.map((one) => [one.id, one.hash]), links: [], topics: [], made: [], gone: ["m44"], keys: [keys[0]], taken: [] });
  assert.deepEqual(missing, ["m5"]);
  assert.equal(await count(`shelves WHERE id = '${shelf.shelf}'`), 0, "The words of what was forgotten went at once");
  await call({ give: changed.filter((one) => one.id === "m5") });
  for (const one of [memories, await second.forPhone(phone)]) {
    assert.equal((await one.search("walrus", 3))[0].id, "m5");
    assert.ok((await one.search("same Thing 44 stands in room 44", 700)).every((found) => found.id !== "m44"));
    assert.equal((await one.recent(1_000)).length, 699);
  }
  assert.equal((await memories.add("a WALRUS lives here", [], "Claude")).id, "m5");
  await call({ place: true });
  assert.ok((await count("boxes WHERE shelf IS NULL")) <= 100);
  assert.equal((await memories.recent(1_000)).length, 699);
  await memories.wipe();
  assert.equal(await count("shelves"), 0);
});

// ---- Narrowing down, requests and whether it all works ----

test("mathematics is no secret", async () => {
  await sync([]);
  for (const text of ["P(A|B)=0.5 when they are independent", "It is a linear combination of vectors"]) assert.equal((await use(claude, "remember", { text })).failed, false, text);
});

test("a search can be narrowed down to a topic and to when something was saved or changed", async () => {
  const at = (day) => Date.parse(`${day}T12:00:00Z`);
  const old = { ...item("old", "Cake for Priya: carrot"), created: at("2025-01-10"), updated: at("2026-03-05") };
  const late = { ...item("late", "Cake for Tom: plum"), created: at("2026-03-04"), updated: at("2026-03-04") };
  await update([old, late, lake], { topics: [{ ...party, members: ["old", "lake"] }] });
  const ids = async (name, given) => {
    const { text } = await use(reader, name, given);
    return text.startsWith("[") ? JSON.parse(text).map((one) => one.id).sort() : text;
  };
  assert.deepEqual(await ids("search_memory", { query: "cake", everywhere: true }), ["late", "old"]);
  assert.deepEqual(await ids("search_memory", { query: "cake", topic: "Priya's party", everywhere: true }), ["old"]);
  assert.deepEqual(await ids("search_memory", { query: "cake", from: "2026-01-01", everywhere: true }), ["late", "old"]);
  assert.deepEqual(await ids("search_memory", { query: "cake", from: "2026-01-01", by: "saved", everywhere: true }), ["late"]);
  assert.deepEqual(await ids("recent_memories", { until: "2025-12-01", by: "saved" }), ["old"]);
  assert.deepEqual(await ids("recent_memories", { topic: "t1" }), ["lake", "old"]);
  assert.match(await ids("search_memory", { query: "cake", topic: "whales" }), /no such topic/);
  for (const bad of [{ from: "March" }, { by: "read" }, { topic: 7 }]) assert.equal((await use(reader, "search_memory", { query: "cake", ...bad })).failed, true, JSON.stringify(bad));
  assert.equal(JSON.parse((await use(reader, "read_memory", { id: "old" })).text).saved, "2025-01-10");
});

test("what was stored without its first day is still found by it", async () => {
  await update([cake]);
  const memories = await memory.forPhone(phone);
  const { words, updated, same } = memories.vault.open("finding cake", (await database.execute("SELECT finding FROM boxes")).rows[0].finding);
  await database.execute({ sql: "UPDATE boxes SET finding = ?", args: [memories.vault.close("finding cake", { words, updated, same })] });
  assert.equal((await memories.recent(5, { until: cake.created, by: "saved" })).length, 1);
  assert.equal((await memories.recent(5, { until: cake.created - 1, by: "saved" })).length, 0);
});

test("a long note shows the part with the words that were searched for", async () => {
  await sync([{ ...item("long", `${"Clouds drift over quiet hills. ".repeat(60)}The boiler is reset by the red valve. ${"Clouds drift over quiet hills. ".repeat(40)}`), title: undefined }]);
  assert.match((await search("boiler valve"))[0].text, /red valve/);
});

test("an addition counts even when its place in meaning can't be worked out", async () => {
  const store = createClient({ url: `file:${join(mkdtempSync(join(tmpdir(), "memory-")), "fails.db")}` });
  const door = new SharedMemory(store, async () => ({ ask: async () => new Int8Array(256), place: async () => { throw new Error("no"); } }));
  const memories = await door.forPhone(phone);
  assert.equal((await memories.add("Tea steeps for four minutes", [], "Claude")).known, false);
  assert.equal((await memories.add("Tea steeps for four minutes", [], "Claude")).known, true);
});

test("a change waits for the phone, and changes nothing by itself", async () => {
  await update([cake, priya]);
  const forget = await use(claude, "forget_memories", { ids: ["cake", "cake"] });
  assert.equal(forget.failed, false);
  assert.match(forget.text, /1 to forget. It is done within seconds/);
  assert.match((await use(claude, "ask_to_forget", { id: "cake" })).text, /told already/, "By its old name too");
  assert.equal((await use(claude, "edit_memory", { id: "priya", text: "My sister Priya is allergic to peanuts" })).failed, false);
  assert.equal((await search("lemon cake"))[0].text, cake.text);
  assert.equal((await search("Priya allergic"))[0].text, priya.text);

  const { requests } = await owner({ news: true });
  assert.deepEqual(requests.map(({ item, text, was, source }) => [item, text, was, source]),
    [["cake", undefined, hash(cake.text), "Claude"], ["priya", "My sister Priya is allergic to peanuts", hash(priya.text), "Claude"]]);
  assert.equal((await update([cake, priya])).requests.length, 2, "Until they are answered");
  assert.deepEqual((await update([priya], { answered: [requests[0].id] })).requests.map((one) => one.item), ["priya"]);
  assert.equal((await update([priya], { answered: [requests[1].id] })).requests, undefined);
});

test("changes a part of a memory exactly, and one change after another", async () => {
  const long = item("long", `${"Clouds drift over quiet hills. ".repeat(100)}The boiler is reset by the red valve.`);
  await update([cake, long]);
  assert.match((await use(claude, "edit_memory", { id: "long", find: "red valve", with: "blue valve" })).text, /Passed on/);
  assert.match((await use(claude, "edit_memory", { id: "long", find: "Clouds", with: "Birds" })).text, /more than once/);
  assert.match((await use(claude, "edit_memory", { id: "long", find: "green valve", with: "" })).text, /isn't in it/);
  assert.equal((await use(claude, "edit_memory", { id: "long", find: "The boiler", with: "Our boiler" })).failed, false);
  const { requests } = await owner({ news: true });
  assert.deepEqual(requests.map((one) => [one.item, one.text, one.was]), [["long", long.text.replace("The boiler", "Our boiler").replace("red", "blue"), hash(long.text)]], "One change, from what the phone has");
  assert.equal((await use(claude, "edit_memory", { id: "long", text: long.text })).failed, false, "Back to what it was");
  assert.equal((await owner({ news: true })).requests, undefined);
  await use(claude, "edit_memory", { id: "cake", text: "Lime cake" });
  await use(claude, "forget_memories", { ids: ["cake"] });
  assert.deepEqual((await owner({ news: true })).requests.map((one) => one.text), [undefined]);
  assert.match((await use(claude, "edit_memory", { id: "cake", text: "Plum cake" })).text, /about to be forgotten/);
});

test("says that many deletions need the owner's yes", async () => {
  const six = Array.from({ length: 6 }, (_, at) => item(`n${at}`, `Number ${at} on the list`));
  await update(six);
  assert.match((await use(claude, "forget_memories", { ids: six.slice(0, 4).map((one) => one.id) })).text, /done within seconds/);
  assert.match((await use(claude, "forget_memories", { ids: ["n4"] })).text, /makes 5, so nothing is deleted until the owner says yes/);
  assert.equal((await use(claude, "forget_memories", { ids: ["n5", "nowhere"] })).failed, true);
  assert.equal((await owner({ news: true })).requests.length, 5, "All of a call or nothing");
});

test("refuses changes that make no sense, and from AIs that may only read", async () => {
  const lecture = { ...item("pdf", "Inflation is a rise in what things cost."), file: "PDF" };
  await update([cake, lecture]);
  for (const given of [{}, { ids: ["nowhere"] }, { ids: [7] }, { ids: [] }]) assert.equal((await use(claude, "forget_memories", given)).failed, true, JSON.stringify(given));
  for (const given of [{ id: "cake" }, { id: "cake", text: " " }, { id: "cake", text: cake.text }, { id: "cake", text: "My password is hunter2" }, { id: "cake", text: "x".repeat(20_001) }, { id: "cake", text: "Hats", find: "Lemon", with: "Lime" }, { id: "cake", find: cake.text, with: "" }, { id: "pdf", text: "Something else" }]) {
    assert.equal((await use(claude, "edit_memory", given)).failed, true, JSON.stringify(given).slice(0, 60));
  }
  for (const name of ["forget_memories", "edit_memory", "sort_memories", "change_category", "ask_to_forget", "ask_to_correct"]) assert.ok((await rpc(reader, "tools/call", { name, arguments: { id: "cake", text: "Hats" } })).error, name);
  assert.equal((await owner({ news: true })).requests, undefined);
  assert.equal((await send("/owner", phone, { all: [], links: [], keys, topics: [], taken: [], answered: [7] })).status, 400);
});

test("nothing of a request can be read in the database", async () => {
  await update([cake]);
  await use(claude, "edit_memory", { id: "cake", text: "Walrus shaped cake" });
  await database.execute("PRAGMA wal_checkpoint(TRUNCATE)");
  const stored = readdirSync(folder).map((name) => readFileSync(join(folder, name)).toString("latin1")).join("\n");
  for (const word of ["Walrus", hash(cake.text)]) assert.ok(!stored.includes(word), word);
});

test("tells whether everything works, without a word of what is remembered", async () => {
  await update([cake, priya], { topics: [party] });
  await use(claude, "remember", { text: "Balloons are blue" });
  await use(claude, "forget_memories", { ids: ["cake"] });
  const { text } = await use(reader, "memory_status", {});
  const status = JSON.parse(text);
  assert.deepEqual([status.memories, status.topics, status.waitingForThePhone], [3, 1, { additions: 1, changesFromThePc: 0, requestsForTheOwner: 1, changesToCategories: 0 }]);
  assert.ok(Date.now() - Date.parse(status.phoneLastHere) < 60_000);
  assert.match(status.searchByMeaning, /^o(n|ff)/);
  assert.doesNotMatch(text, /cake|Priya|Balloon/i);
});

// ---- Categories ----

const shelf = (id, name, parent = null, members = [], more = {}) => ({ id, name, parent, kind: "PLAIN", members, ...more });
const shelved = {
  shelves: [
    shelf("people", "People to remember", null, [], { kind: "PEOPLE" }), shelf("p", "Priya", "people", ["priya"], { kind: "PEOPLE", byJarvis: true }),
    shelf("projects", "Projects I’m currently pursuing", null, ["cake"], { kind: "PROJECTS" }), shelf("app", "Café app", "projects", ["lake"], { kind: "PROJECTS", goal: "Open in May" }),
    shelf("edu", "Education", null, ["rates"], { kind: "EDUCATION" }), shelf("macro", "Macroeconomics", "edu", [], { kind: "EDUCATION" }), shelf("hist", "Economic History", "edu", [], { kind: "EDUCATION" }),
  ],
  undecided: { rates: ["macro", "hist"] }, settled: ["museum"],
};
const rates = item("rates", "Interest rates rose in 1979"), hats = item("hats", "I like hats"), museum = item("museum", "British Museum is in London");
const everyone = [cake, priya, lake, rates, hats, museum];
const categories = async (key = reader) => JSON.parse((await use(key, "list_categories", {})).text);
const inside = async (category, more = {}) => JSON.parse((await use(reader, "read_category", { category, ...more })).text);
const idsIn = (category) => category.memories.map((one) => one.id);

test("shows the categories, what is in them and what isn't sorted", async () => {
  await update(everyone);
  assert.match((await use(reader, "list_categories", {})).text, /preview 32/);
  assert.equal((await search("lemon"))[0].categories, undefined);
  await update(everyone, { layers: shelved });
  const { categories: all, notSorted, theOwnerShouldDecide } = await categories();
  assert.deepEqual(all.map((one) => [one.name, one.is, one.memories]), [["People to remember", "category", 1], ["Projects I’m currently pursuing", "category", 2], ["Education", "category", 1]]);
  assert.deepEqual(all[1].inside, [{ id: "app", name: "Café app", is: "topic", memories: 1, goal: "Open in May" }]);
  assert.deepEqual(all[2].inside.map((one) => one.is), ["module", "module"]);
  assert.equal(notSorted, 1);
  assert.deepEqual(theOwnerShouldDecide, [{ memory: "rates", couldGoIn: ["Education › Macroeconomics", "Education › Economic History"] }]);
  assert.deepEqual(idsIn(await inside("not sorted")), ["hats"]);
  assert.deepEqual(idsIn(await inside("projects")).sort(), ["cake", "lake"]);
  assert.deepEqual(idsIn(await inside("Projects / café app")), ["lake"]);
  assert.equal((await inside("projects", { limit: 1 })).goesOnAt, 1);
  assert.equal((await use(reader, "read_category", { category: "Hats" })).failed, true);
  assert.deepEqual((await search("lemon"))[0].categories, ["Projects I’m currently pursuing"]);
  assert.equal(JSON.parse((await use(claude, "search_memory", { query: "café lemon", category: "app", everywhere: true })).text).length, 1);
  assert.equal((await use(claude, "recent_memories", { category: "Hats" })).failed, true);
});

test("an AI sorts, everyone sees it at once, and the phone does the same", async () => {
  await update(everyone, { layers: shelved });
  const { text, failed } = await use(claude, "sort_memories", { moves: [
    { ids: ["rates"], to: "Education › Macroeconomics › Interest rates" }, { ids: ["hats", "priya"], to: "projects" }, { ids: ["cake"], to: "app", keep: true },
  ] });
  assert.equal(failed, false, text);
  assert.deepEqual(idsIn(await inside("macroeconomics")), ["rates"]);
  assert.deepEqual((await categories()).theOwnerShouldDecide, undefined);
  assert.equal((await categories()).notSorted, 0);
  const { orders } = await owner({ news: true });
  assert.deepEqual(orders.map(({ op, shelf, ids }) => [op, orders.some((one) => one.op === "make" && one.shelf === shelf) ? "new" : shelf, ids]), [
    ["make", "new", undefined], ["off", "edu", ["rates"]], ["put", "new", ["rates"]], ["put", "projects", ["hats", "priya"]], ["put", "app", ["cake"]],
  ]);
  assert.ok(orders.every((order) => order.source === "Claude" && order.id));
  // It stays under Priya, because it is about her.
  assert.deepEqual((await search("Priya nuts"))[0].categories.sort(), ["People to remember › Priya", "Projects I’m currently pursuing"]);
  await use(claude, "sort_memories", { moves: [{ ids: ["cake"], from: "projects" }] });
  assert.deepEqual(idsIn(await inside("not sorted")), ["cake"]);
  // The phone did it all, and says how it is now.
  const more = (await owner({ news: true })).orders.map((order) => order.id);
  const { orders: left } = await update(everyone, { layers: shelved, answered: more });
  assert.equal(left, undefined);
  assert.deepEqual(idsIn(await inside("not sorted")), ["hats"]);
});

test("an AI changes the categories themselves", async () => {
  await update(everyone, { layers: shelved });
  const change = async (given) => {
    const { text, failed } = await use(claude, "change_category", given);
    return failed ? `No. ${text}` : text;
  };
  assert.match(await change({ action: "make", name: "recipes" }), /^Made recipes,/);
  assert.match(await change({ action: "make", name: "Recipes" }), /^No\. There is already/);
  assert.match(await change({ action: "make", name: "Baking", inside: "recipes" }), /^Made recipes › Baking/);
  assert.match(await change({ action: "make", name: "Bread", inside: "recipes › baking" }), /Baking › Bread/);
  assert.match(await change({ action: "make", name: "Rolls", inside: "bread" }), /^No\. A subtopic/);
  assert.match(await change({ action: "move", category: "recipes", inside: "education" }), /^No\. That would go deeper/);
  assert.match(await change({ action: "move", category: "recipes", inside: "bread" }), /^No\. It can't go inside itself/);
  assert.match(await change({ action: "rename", category: "recipes", name: "Food" }), /^recipes is now Food\./);
  assert.match(await change({ action: "plan", category: "app", nextStep: "Draw the menu", due: "2027-06-01" }), /^Changed the plan/);
  const app = (await categories()).categories[1].inside[0];
  assert.deepEqual([app.goal, app.nextStep, app.due], ["Open in May", "Draw the menu", "2027-06-01"]);
  assert.match(await change({ action: "remove", category: "projects" }), /all still there/);
  assert.deepEqual(idsIn(await inside("not sorted")).sort(), ["cake", "hats", "lake"]);
  for (const given of [{}, { action: "make" }, { action: "burn", category: "Food" }, { action: "remove", category: "Hats" }, { action: "plan", category: "Food" }, { action: "plan", category: "Food", due: "soon" }, { action: "make", name: "My password is hunter2" }]) {
    assert.match(await change(given), /^No\./, JSON.stringify(given));
  }
  await database.execute("PRAGMA wal_checkpoint(TRUNCATE)");
  const stored = readdirSync(folder).map((name) => readFileSync(join(folder, name)).toString("latin1")).join("\n");
  for (const word of ["Baking", "Macroeconomics", "Draw the menu"]) assert.ok(!stored.includes(word), word);
});

test("refuses to sort what makes no sense, and does none of it then", async () => {
  await update(everyone, { layers: shelved });
  for (const moves of [undefined, [], [{ ids: [], to: "edu" }], [{ ids: ["hats"] }], [{ ids: ["hats"], to: "edu", from: "app" }], [{ ids: ["hats"], to: "edu" }, { ids: ["nowhere"], to: "edu" }], [{ ids: ["hats"], to: "edu" }, { ids: ["cake"], to: "Hats" }]]) {
    assert.equal((await use(claude, "sort_memories", { moves })).failed, true, JSON.stringify(moves));
  }
  assert.equal((await owner({ news: true })).orders, undefined);
  for (const layers of [{}, { shelves: [{ id: "x" }] }, { shelves: [shelf("x", "X"), shelf("x", "Y")] }, { shelves: [], settled: [7] }]) {
    assert.equal((await send("/owner", phone, { all: [], links: [], keys, topics: [], taken: [], layers })).status, 400, JSON.stringify(layers));
  }
});

// ---- The page that shows the brain ----

const board = item("board", "- [ ] Buy **lemons** 📅 2027-01-03 9:30\n- [/] Bake 🔁 every week 📅 2027-01-04\n- [x] Pick a [[cake|cake]] ✅ 2026-12-20");
const sent = (layers) => ({ links: [["cake", "priya"]], topics: [], layers });
const homes = { shelves: [{ id: "home", name: "Home", kind: "PLAIN", members: ["cake"], due: "2027-01-09" }] };

test("shows the brain on a page of its own, and in words", async () => {
  await sync([]);
  await update([cake, priya, board], sent(homes));
  await use(claude, "recent_memories", {});
  const tool = (await rpc(claude, "tools/list")).result.tools.find((one) => one.name === "show_brain");
  assert.equal(tool._meta.ui.resourceUri, PAGE);
  const [html] = (await rpc(claude, "resources/read", { uri: PAGE })).result.contents;
  assert.equal(html.mimeType, "text/html;profile=mcp-app");
  assert.equal(html.text, page());
  assert.doesNotMatch(html.text, /<script src=|\.woff2\)/, "It is complete in itself");
  assert.equal((await rpc(claude, "resources/read", { uri: "ui://jarvis/other" })).error.code, -32002);

  const { result } = await rpc(claude, "tools/call", { name: "show_brain", arguments: { view: "tasks" } });
  assert.equal(result.structuredContent.view, "tasks");
  assert.match(result.content[0].text, /To do:\n- Buy lemons, due 2027-01-03 09:30 .*\nDoing:\n- Bake, due 2027-01-04, every week .*\nDone:\n- Pick a cake/);
  const brain = result._meta["jarvis/brain"];
  const at = (id) => brain.memories.findIndex((one) => one.id === id);
  assert.deepEqual(brain.links, [[at("cake"), at("priya")]]);
  assert.deepEqual(brain.layers.shelves[0].members, [at("cake")]);
  assert.deepEqual(brain.tasks.map((task) => [task.words, task.state]), [["Buy lemons", "to do"], ["Bake", "doing"], ["Pick a cake", "done"]]);
  const words = async (given) => (await use(claude, "show_brain", given)).text;
  assert.match(await words({}), /3 memories and 1 link\.\n- .* \[(?:cake|priya)] is linked to/);
  assert.match(await words({ view: "layers" }), /- Home \(category\), due 2027-01-09\n {2}· Birthday cake idea.*\n- Not sorted/);
  assert.match(await words({ view: "calendar", month: "2027-01" }), /2027-01-03: due: Buy lemons\n- 2027-01-04: due: Bake\n- 2027-01-09: deadline of Home/);
  assert.match(await words({ view: "charts" }), /Home 1/);
  assert.deepEqual(Object.keys((await rpc(claude, "tools/call", { name: "brain_page_data", arguments: {} })).result.structuredContent.brain), Object.keys(brain));
});

test("an AI only gets the address that asks for a code, and older links open nothing", async () => {
  await sync([]);
  await update([cake, priya], sent(homes));
  const { text } = await use(claude, "show_brain", {});
  assert.match(text, /https:\/\/example\.com\/brain\n/);
  assert.doesNotMatch(text, /see\?of=|#[\w-]{43}/);
  const old = seeDoor();
  assert.deepEqual([old.status, old.headers.get("Location"), await old.text()], [302, "/brain", ""]);
});

// ---- The page at an address that lasts ----

test("works out the codes that authenticator apps show", () => {
  // The examples of RFC 6238, whose secret is "12345678901234567890". Of their eight digits an app shows the last six.
  const secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
  for (const [time, code] of [[59, "287082"], [1_111_111_109, "081804"], [1_111_111_111, "050471"], [1_234_567_890, "005924"], [2_000_000_000, "279037"], [20_000_000_000, "353130"]]) {
    assert.equal(codeAt(secret, stepAt(time * 1000)), code);
    assert.equal(stepOf(secret, code, 0, (time + 30) * 1000), stepAt(time * 1000), "Half a minute late is fine");
    assert.equal(stepOf(secret, code, 0, (time + 90) * 1000), null);
    assert.equal(stepOf(secret, code, stepAt(time * 1000), time * 1000), null, "No code works twice");
  }
  const pass = passFor(secret, 2_000_000_000_000);
  assert.equal(isPass(secret, pass, 1_999_999_999_999), true);
  for (const wrong of [undefined, "", "2000000000000.", pass.replace("2", "3"), passFor("B".repeat(32), 2_000_000_000_000)]) assert.equal(isPass(secret, wrong, 0), false);
  assert.equal(isPass(secret, pass, 2_000_000_000_001), false);
});

/** A browser with the lasting page open: it keeps the pass that a code gave for as long as it is open. */
const browser = (key) => {
  let pass;
  return async (sent) => {
    const reply = await brainDoor(new Request("https://example.com/brain", { method: "POST", headers: { Authorization: `Bearer ${key}`, ...(pass && { "X-Pass": pass }) }, body: JSON.stringify(sent) }), memory);
    assert.match(reply.headers.get("Set-Cookie") ?? "Max-Age=0;", /Max-Age=0;/, "Nothing that opens it is left in the browser");
    if (reply.status !== 200) return reply.status;
    const { pass: given, ...told } = await reply.json();
    assert.equal(Boolean(given), told.state === "in");
    pass = given ?? pass;
    return told;
  };
};
const webKey = newKey();
const withWeb = [...keys, { hash: hash(webKey), name: "Brain page", mayAdd: false }];
const now = () => stepAt(Date.now());
const wrongFor = (secret) => ["000000", "111111", "222222", "333333", "444444"].find((code) => stepOf(secret, code, 0) === null);
/** The phone makes the key, and the owner sets the page up. */
const setUp = async () => {
  await sync([]);
  await update([cake, priya], { ...sent(homes), keys: withWeb, fresh: { hash: hash(webKey), key: webKey } });
  const ask = browser(webKey);
  const { state, secret, uri, size, path } = await ask({ do: "look" });
  assert.equal(state, "new");
  assert.equal(uri, `otpauth://totp/Jarvis:Brain?secret=${secret}&issuer=Jarvis`);
  assert.ok(size > 20 && path.startsWith("M0 0h1v1h-1z"));
  return { ask, secret };
};

test("the lasting page needs both the link and a code", async () => {
  const { ask, secret } = await setUp();
  const data = { do: "ask", name: "brain_page_data" };
  assert.equal((await ask(data)).result, undefined, "Nothing before it is locked with a code");
  assert.deepEqual(await ask({ do: "protect", secret, code: wrongFor(secret) }), { state: "new", wrong: true });
  assert.equal((await ask({ do: "protect", secret, code: codeAt(secret, now()) })).state, "in");

  const { result, mark } = await ask(data);
  assert.equal(result.structuredContent.brain.memories.length, 2);
  assert.equal((await ask({ ...data, mark })).result, undefined, "Nothing is new");
  await update([cake, priya, lake], { ...sent(homes), keys: withWeb });
  assert.equal((await ask({ ...data, mark })).result.structuredContent.brain.memories.length, 3);
  assert.match((await ask({ do: "ask", name: "read_memory", given: { id: "priya" } })).result.content[0].text, /allergic/);
  for (const name of ["remember", "forget_memories", "show_brain"]) assert.equal(await ask({ do: "ask", name }), 400, name);

  const drawn = await ask({ do: "link" });
  assert.deepEqual({ size: drawn.size, path: drawn.path }, squares(`https://example.com/brain#${webKey}`), "The link for another phone's camera");

  // Somebody else with the link gets a question, and nothing else, whichever door they try.
  const other = browser(webKey);
  assert.deepEqual(await other({ do: "link" }), { state: "code" });
  assert.deepEqual(await other({ do: "look" }), { state: "code" });
  assert.deepEqual(await other(data), { state: "code" });
  assert.equal((await send("/mcp", webKey, { jsonrpc: "2.0", id: 1, method: "tools/list" })).status, 401);
  assert.equal((await send("/owner", webKey, { have: [] })).status, 401);
  assert.equal((await other({ do: "protect", secret: "A".repeat(32), code: codeAt("A".repeat(32), now()) })).state, "taken", "Nobody can put another app in its place");
  assert.deepEqual(await other({ do: "enter", code: codeAt(secret, now()) }), { state: "code", wrong: true }, "A code that was used is worth nothing");
  assert.equal(await browser(newKey())({ do: "enter", code: codeAt(secret, now()) }), 401);

  const { missed } = await other({ do: "enter", code: codeAt(secret, now() + 1) });
  assert.equal(missed, 1, "The owner hears of wrong codes");
  assert.ok((await other(data)).result);
  assert.deepEqual(await browser(webKey)(data), { state: "code" }, "Opened again, it asks again");

  await database.execute("PRAGMA wal_checkpoint(TRUNCATE)");
  assert.ok(!readdirSync(folder).some((name) => readFileSync(join(folder, name)).toString("latin1").includes(secret)), "The secret is stored locked");
  await update([cake], { ...sent(homes), keys });
  assert.equal(await ask(data), 401, "Cancelling the key on the phone ends it, for whoever is signed in too");
});

test("a new device gets the key from one that is signed in, and nobody else can give or read it", async () => {
  const { ask, secret } = await setUp();
  const point = (lead = 4) => Buffer.concat([Buffer.from([lead]), randomBytes(64)]).toString("base64url");
  const stranger = async (sent) => {
    const reply = await brainDoor(new Request("https://example.com/brain", { method: "POST", body: JSON.stringify(sent) }), memory);
    return reply.status === 200 ? reply.json() : reply.status;
  };
  const to = point(), box = "x".repeat(200);
  assert.deepEqual(await stranger({ do: "meet", to }), squares(`https://example.com/brain#new.${to}`));
  for (const odd of [{ do: "meet", to: point(5) }, { do: "meet" }, { do: "hand", to, box }, { do: "look", to }, { do: "link", to }, null]) assert.equal(await stranger(odd), 401, JSON.stringify(odd));
  assert.deepEqual(await stranger({ do: "fetch", to }), {});

  assert.equal((await ask({ do: "hand", to, box })).state, "new", "Not before there is a code");
  await ask({ do: "protect", secret, code: codeAt(secret, now()) });
  assert.deepEqual(await browser(webKey)({ do: "hand", to, box }), { state: "code" }, "Not without a code");
  assert.deepEqual(await stranger({ do: "fetch", to }), {}, "Nothing was passed so far");
  for (const odd of [{ to: point(5), box }, { to, box: "short" }, { to, box: "<".repeat(200) }, { to }]) assert.equal(await ask({ do: "hand", ...odd }), 400);
  assert.deepEqual(await ask({ do: "hand", to, box }), { state: "in", handed: true });
  assert.deepEqual(await stranger({ do: "fetch", to }), { box });
  assert.deepEqual(await stranger({ do: "fetch", to: point() }), {}, "Only for the device whose code was scanned");
  await database.execute("UPDATE handed SET at = at - 301000");
  assert.deepEqual(await stranger({ do: "fetch", to }), {}, "It ends after five minutes");
  await ask({ do: "hand", to: point(), box });
  assert.equal((await database.execute("SELECT count(*) AS n FROM handed")).rows[0].n, 1, "What is over is deleted");
});

test("shuts the lasting page after wrong codes, for longer each time", async () => {
  const { ask, secret } = await setUp();
  await ask({ do: "protect", secret, code: codeAt(secret, now() - 1) });
  const other = browser(webKey), wrong = { do: "enter", code: wrongFor(secret) };
  // All at once, as somebody would who guesses.
  const tried = await Promise.all(Array.from({ length: 12 }, () => other(wrong)));
  let counted = tried.filter((one) => one.wrong).length;
  assert.ok(counted <= 5 && tried.every((one) => one === 500 || one.state === "code"), "Whoever the busy database turns away learns nothing");
  for (; counted < 5; counted++) assert.equal((await other(wrong)).wrong, true);
  const { shut } = await other({ do: "enter", code: codeAt(secret, now()) });
  assert.ok(shut > Date.now() + 14 * 60_000, "Not even the right one is taken now");
  assert.ok((await other({ do: "look" })).shut);
  assert.ok((await ask({ do: "ask", name: "brain_page_data" })).result, "Whoever is signed in stays so");

  await database.execute("UPDATE keys SET shut = 1");
  for (let count = 0; count < 5; count++) await other(wrong);
  assert.ok((await other({ do: "look" })).shut > Date.now() + 29 * 60_000);
  await database.execute("UPDATE keys SET shut = 1");
  assert.equal((await other({ do: "enter", code: codeAt(secret, now()) })).missed, 10);
});

test("an AI's key doesn't become the page's, and the page waits for the phone", async () => {
  await sync([]);
  await use(claude, "recent_memories", {});
  assert.deepEqual(await browser(claude)({ do: "look" }), { state: "taken" });
  assert.deepEqual(await browser(reader)({ do: "look" }), { state: "waiting" });
  await send("/owner", phone, { news: true });
  assert.equal((await browser(reader)({ do: "look" })).state, "new");
  const shell = await brainDoor(new Request("https://example.com/brain"), memory);
  assert.match(shell.headers.get("Content-Security-Policy"), /frame-ancestors 'none'/);
  assert.equal(await shell.text(), page());
});

test("reads tasks, birthdays and numbers as the app does", () => {
  const note = (text, more) => ({ id: "n", kind: "note", text, created: Date.UTC(2026, 11, 26), ...more });
  assert.deepEqual(tasksIn(note("```\n- [ ] code\n```\n- [ ] \n* [X] real due: 2027-02-30")).map((task) => [task.words, task.due]), [["real", undefined]]);
  assert.deepEqual(tasksIn(note("- [ ] said", { kind: "fact" })), []);
  const born = (text, more) => birthdaysIn([note(text, more)]).map(({ who, day, month, year }) => [who, day, month, year]);
  assert.deepEqual(born("My sister Anna’s birthday is on 3 May 1999"), [["your sister Anna", 3, 5, 1999]]);
  assert.deepEqual(born("Likes tea\nBirthday: March 12th", { title: "James" }), [["James", 12, 3, undefined]]);
  assert.deepEqual(born("Sam was born on 1990-02-30. His birthday is on 4 May"), []);
  const [weight, ...others] = tracksIn([note("- 2026-12-02: 72 kg\n- 2026-12-01: 73.5 kg\n- 2026-13-01: 9 kg", { title: "Tracking: weight" }), note("Mood: 7 today")]);
  assert.deepEqual([weight.name, weight.unit, weight.points.map((point) => point.value)], ["Weight", "kg", [73.5, 72]]);
  assert.deepEqual(others, [], "One number is no track");
  assert.equal(nameOf(note("## A **bold** plan\nmore")), "A bold plan");
});

test("draws the memories in the same way as the app", { skip: !existsSync(new URL("../../app/src/main/assets/look/memory-mind.js", import.meta.url)) && "The app isn't beside this" }, () => {
  for (const name of ["three.min.js", "memory-kit.js", "memory-mind.js", "flat.js", "neuron.js"]) {
    assert.ok(readFileSync(new URL(`../page/${name}`, import.meta.url)).equals(readFileSync(new URL(`../../app/src/main/assets/look/${name}`, import.meta.url))), name);
  }
});

// ---- Pictures, sketches and PDFs ----

const jpeg = (words) => Buffer.concat([Buffer.from([0xff, 0xd8, 0xff, 0xe0]), Buffer.from(words)]);
const album = { ...item("album", "A drawing of the lake"), file: "PICTURE" }, slides = { ...item("slides", "Words from three pages"), title: "Slides", file: "PDF" };
const plan = item("plan", "The garden\n![Pond](sketch:0a1b2c3d)");
const shows = [["album", "a1", 1], ["slides", "s1", 3], ["sketch-0a1b2c3d", "k1", 1]];
const shot = (id, state, page, words = `${id} ${page}`) => ({ id, state, page, data: jpeg(words).toString("base64") });
const giveAll = () => owner({ show: shows.flatMap(([id, state, pages]) => Array.from({ length: pages }, (_, page) => shot(id, state, page))) });
const look = async (id, number) => (await rpc(claude, "tools/call", { name: "see_picture", arguments: { id, number } })).result;
const seenIn = (result) => Buffer.from(result.content.find((one) => one.type === "image").data, "base64").subarray(4).toString();

test("pictures, sketches and pages can be seen, and are locked where they are stored", async () => {
  await sync([]);
  await update([album, slides, plan, cake]);
  await use(claude, "recent_memories", {});
  assert.deepEqual((await owner({ pictures: shows })).missing, ["album", "slides", "sketch-0a1b2c3d"]);
  assert.match((await look("album")).content[0].text, /on its way/);
  await giveAll();
  assert.deepEqual((await owner({ pictures: shows })).missing, []);
  assert.equal(seenIn(await look("album")), "album 0");
  assert.equal(seenIn(await look("slides", 3)), "slides 2");
  assert.equal(seenIn(await look("plan")), "sketch-0a1b2c3d 0");
  assert.equal((await look("slides", 4)).isError, true);
  assert.equal((await look("cake")).isError, true);
  assert.equal((await look("nothing")).isError, true);
  assert.match((await use(claude, "read_memory", { id: "slides" })).text, /"pictures": 3/);
  assert.match((await use(claude, "show_brain", { view: "pictures" })).text, /Slides \[slides]: 3/);
  for (const { box } of (await database.execute("SELECT box FROM pictures")).rows) assert.doesNotMatch(Buffer.from(box).toString("latin1"), /album|slides|sketch/);
});

test("a picture goes when it changes or its memory is forgotten", async () => {
  await sync([]);
  await update([album, slides, plan]);
  await use(claude, "recent_memories", {});
  await owner({ pictures: shows });
  await giveAll();
  const changed = shows.map(([id, state, pages]) => [id, id.startsWith("sketch") ? "k2" : state, pages]);
  assert.deepEqual((await owner({ pictures: changed })).missing, ["sketch-0a1b2c3d"]);
  assert.equal((await look("plan")).isError, true);
  await owner({ show: [shot("sketch-0a1b2c3d", "k1", 0, "late"), shot("other", "k1", 0)] });
  assert.equal((await look("plan")).isError, true, "An older one that arrives late isn't taken");
  await owner({ show: [shot("sketch-0a1b2c3d", "k2", 0, "new")] });
  assert.equal(seenIn(await look("plan")), "new");
  await update([slides, plan]);
  assert.equal((await database.execute("SELECT count(*) AS n FROM pictures WHERE id = 'album'")).rows[0].n, 0);
  await owner({ pictures: [changed[1]] });
  assert.equal((await database.execute("SELECT count(*) AS n FROM pictures")).rows[0].n, 3);
  for (const wrong of [{ pictures: [["a", "b", 0]] }, { pictures: [["a", "b", 1], ["a", "b", 1]] }, { show: [{ id: "a", state: "b", page: 0, data: Buffer.from("<svg>").toString("base64") }] }]) assert.equal((await send("/owner", phone, wrong)).status, 400);
  assert.equal((await send("/owner", claude, { pictures: [] })).status, 401);
  await send("/owner", phone, { wipe: true });
  assert.equal((await database.execute("SELECT count(*) AS n FROM pictures")).rows[0].n, 0);
});

// ---- Files ----

const file = async (what, key = phone) => {
  const reply = await send("/owner", key, { file: what });
  return { status: reply.status, ...(await reply.json()) };
};
const upload = async (name, type, bytes, words) => {
  const { id } = await file({ begin: { name, type, size: bytes.length } });
  for (let number = 0; number * PIECE < bytes.length; number++) await file({ put: { id, number, data: bytes.subarray(number * PIECE, (number + 1) * PIECE).toString("base64") } });
  assert.equal((await file({ finish: { id, words } })).status, 200);
  return id;
};
const listedFiles = async () => (await file({ list: {} })).files;

test("a file comes back exactly as it was put here, and the database shows nothing of it", async () => {
  await sync([cake]);
  const bytes = Buffer.concat([randomBytes(PIECE), randomBytes(PIECE), Buffer.from("the end of my holiday")]);
  const id = await upload("Holiday in Crete.bin", "application/octet-stream", bytes);
  const [kept, ...others] = await listedFiles();
  assert.equal(others.length, 0);
  assert.deepEqual([kept.id, kept.name, kept.size, kept.from, kept.words], [id, "Holiday in Crete.bin", bytes.length, "phone", false]);
  const pieces = [];
  for (let number = 0; number < 3; number++) pieces.push(Buffer.from((await file({ get: { id, number } })).data, "base64"));
  assert.ok(Buffer.concat(pieces).equals(bytes));
  assert.equal((await file({ get: { id, number: 3 } })).status, 400);
  for (const table of ["files", "pieces"]) for (const row of (await database.execute(`SELECT box FROM ${table}`)).rows) assert.ok(!/Crete|holiday/i.test(Buffer.from(row.box).toString("latin1")));
  assert.equal((await file({ drop: { id } })).status, 200);
  assert.deepEqual(await listedFiles(), []);
  assert.equal((await database.execute("SELECT count(*) AS n FROM pieces")).rows[0].n, 0);
});

test("a file is only seen once all of it is here", async () => {
  await sync([cake]);
  const bytes = randomBytes(PIECE + 5), { id } = await file({ begin: { name: "half.bin", type: "", size: bytes.length } });
  const first = { id, number: 0, data: bytes.subarray(0, PIECE).toString("base64") };
  await file({ put: first });
  assert.equal((await file({ finish: { id } })).status, 400, "The last piece is missing");
  assert.deepEqual(await listedFiles(), []);
  assert.equal((await file({ get: { id, number: 0 } })).status, 400);
  for (const wrong of [{ number: 1, data: "AAAA" }, { number: 2, data: "" }, { number: -1, data: first.data }, { number: 1, data: "no base64!" }]) assert.equal((await file({ put: { id, ...wrong } })).status, 400);
  // The same piece may come again.
  await file({ put: first });
  await file({ put: { id, number: 1, data: bytes.subarray(PIECE).toString("base64") } });
  assert.equal((await file({ finish: { id } })).status, 200);
  assert.equal((await file({ finish: { id } })).status, 200, "Nor does it matter that the answer was lost");
  assert.equal((await file({ put: first })).status, 400, "What is whole stays as it is");
  assert.equal((await listedFiles())[0].type, "application/octet-stream");
});

test("refuses files that are too large or have no name, and one that was left half sent goes", async () => {
  await sync([cake]);
  for (const wrong of [{ name: "a", type: "", size: LARGEST_FILE + 1 }, { name: "a", type: "", size: 0 }, { name: " ", type: "", size: 5 }, { name: "a\nb", type: "", size: 5 }, { name: "a", type: "", size: 1.5 }]) assert.equal((await file({ begin: wrong })).status, 400);
  assert.equal((await file({ erase: {} })).status, 400);
  assert.equal((await file({ list: {}, drop: { id: "a" } })).status, 400);
  const { id } = await file({ begin: { name: "left", type: "", size: 5 } });
  await file({ put: { id, number: 0, data: Buffer.from("later").toString("base64") } });
  await database.execute("UPDATE files SET at = at - 90000000");
  await file({ begin: { name: "next", type: "", size: 5 } });
  assert.deepEqual((await database.execute("SELECT (SELECT count(*) FROM files) AS files, (SELECT count(*) FROM pieces) AS pieces")).rows.map((row) => [row.files, row.pieces]), [[1, 0]]);
});

test("an AI can list and read the owner's files, and never add or delete one", async () => {
  await sync([cake]);
  const rows = "day,café\n" + Array.from({ length: 6_000 }, (_, at) => `${at},café crème\n`).join("");
  const csv = await upload("Spending.csv", "text/csv", Buffer.from(rows));
  const pdf = await upload("Lease.pdf", "application/pdf", randomBytes(900), "The rent is due on the first.");
  const other = await upload("Song.mp3", "audio/mpeg", randomBytes(900));
  const png = await upload("Cat.png", "image/png", Buffer.from("not really a cat"));
  const odd = await upload("Odd.txt", "text/plain", Buffer.from([1, 0, 2, 0]));
  const listed = JSON.parse((await use(reader, "list_files", {})).text);
  assert.deepEqual(listed.map((one) => one.name).sort(), ["Cat.png", "Lease.pdf", "Odd.txt", "Song.mp3", "Spending.csv"]);
  assert.deepEqual(JSON.parse((await use(reader, "list_files", { name: "spend" })).text).map((one) => one.id), [csv]);
  let text = "", from = 0;
  do {
    const part = JSON.parse((await use(reader, "read_file", { id: csv, from })).text);
    text += part.text;
    from = part.goesOnAt;
  } while (from);
  assert.equal(text, rows, "No letter is lost or cut in two");
  assert.match((await use(reader, "read_file", { id: pdf })).text, /The rent is due on the first/);
  for (const id of [other, odd]) assert.equal((await use(reader, "read_file", { id })).failed, true);
  const seen = (await rpc(reader, "tools/call", { name: "read_file", arguments: { id: png } })).result.content;
  assert.deepEqual([seen[1].type, seen[1].mimeType, Buffer.from(seen[1].data, "base64").toString()], ["image", "image/png", "not really a cat"]);
  assert.equal((await use(claude, "read_file", { id: "nothing" })).failed, true);
  // Not even one that may add memories has a tool for files that changes anything, and its key opens no other door.
  for (const tool of (await rpc(claude, "tools/list")).result.tools.filter((one) => /file/.test(one.name))) assert.equal(tool.annotations.readOnlyHint, true);
  assert.equal((await send("/owner", claude, { file: { begin: { name: "a", type: "", size: 5 } } })).status, 401);
  assert.equal(JSON.parse((await use(claude, "memory_status", {})).text).files, 5);
});

test("the files stay through a sync, go with everything else, and stay shut to another phone", async () => {
  await sync([cake]);
  await upload("Kept.txt", "text/plain", Buffer.from("still here"));
  await sync([]);
  assert.equal((await listedFiles()).length, 1);
  const other = newKey(), knock = (body) => ownerDoor(new Request("https://example.com/owner", { method: "POST", headers: { Authorization: `Bearer ${other}` }, body: JSON.stringify(body) }), new SharedMemory(database), hash(other));
  assert.equal((await knock({ file: { list: {} } })).status, 409);
  assert.equal((await send("/owner", phone, { wipe: true })).status, 200);
  assert.deepEqual((await database.execute("SELECT (SELECT count(*) FROM files) + (SELECT count(*) FROM pieces) AS n")).rows[0].n, 0);
});

test("the owner can put files on the lasting page, but only once the code was right", async () => {
  await sync([]);
  const { ask, secret } = await setUp();
  const list = { do: "file", file: { list: {} } };
  assert.equal((await ask(list)).result, undefined, "The link alone isn't enough");
  assert.equal((await ask({ do: "protect", secret, code: codeAt(secret, now()) })).state, "in");
  const { id, piece } = (await ask({ do: "file", file: { begin: { name: "From the PC.txt", type: "text/plain", size: 5 } } })).result;
  assert.equal(piece, PIECE);
  await ask({ do: "file", file: { put: { id, number: 0, data: Buffer.from("hello").toString("base64") } } });
  assert.deepEqual((await ask({ do: "file", file: { finish: { id } } })).result, {});
  assert.deepEqual((await listedFiles()).map((one) => [one.name, one.from]), [["From the PC.txt", "brain page"]]);
  assert.equal((await browser(webKey)(list)).result, undefined, "Another browser with the link has to give a code");
});

// ---- What the owner does on the lasting page ----

const word = (text) => createHash("sha256").update(text).digest("hex");
/** The page after a code, and the phone, which can take over what is done there. */
const signedIn = async (things = [cake, priya, lake], more = {}) => {
  const { ask, secret } = await setUp();
  assert.equal((await ask({ do: "protect", secret, code: codeAt(secret, now() - 1) })).state, "in");
  await update(things, { ...sent(homes), keys: withWeb, site: true, ...more });
  const does = async (name, given) => (await ask({ do: "control", name, given })).result;
  const refuses = async (name, given) => assert.equal(await ask({ do: "control", name, given }), 400, `${name} ${JSON.stringify(given)}`);
  return { ask, secret, does, refuses };
};
const news = async () => (await send("/owner", phone, { news: true })).json();
const texts = async (ask) => (await ask({ do: "ask", name: "brain_page_data" })).result.structuredContent.brain.memories.map((one) => one.begins).sort();

test("nobody controls anything without a code, and an AI's key never does", async () => {
  const { secret } = await setUp();
  const other = browser(webKey), look = { do: "control", name: "look" };
  assert.equal((await other(look)).result, undefined);
  assert.equal((await other({ do: "protect", secret, code: codeAt(secret, now()) })).state, "in");
  assert.ok((await other(look)).result);
  assert.deepEqual(await browser(webKey)(look), { state: "code" });
  assert.deepEqual(await browser(webKey)({ do: "control", name: "forget", given: { ids: ["cake"] } }), { state: "code" });
  await use(claude, "recent_memories", {});
  assert.deepEqual(await browser(claude)(look), { state: "taken" });
  for (const name of ["constructor", "toString", "__proto__", "nothing"]) assert.equal(await other({ do: "control", name }), 400);
});

test("what the owner does to memories on the page counts at once, and waits for the phone", async () => {
  const { ask, does, refuses } = await signedIn();
  const { id } = await does("add", { text: "Paint the shed green", title: "Shed" });
  await does("edit", { id: "cake", text: "Birthday cake idea: carrot" });
  await does("link", { add: [[id, "cake"]] });
  await does("forget", { ids: ["lake"] });
  assert.deepEqual(await texts(ask), ["Birthday cake idea: carrot", "My sister Priya is allergic to nuts", "Paint the shed green"]);
  assert.match((await search("shed green"))[0].text, /Paint/);
  const { changes } = await news();
  assert.deepEqual(changes.map(({ put, drop, link, was }) => [put?.text ?? drop ?? link, was]), [["Paint the shed green", undefined], ["Birthday cake idea: carrot", word(cake.text)], [[id, "cake"], undefined], ["lake", word(lake.text)]]);
  assert.equal(changes[0].put.title, "Shed");
  // An older list from the phone must not undo any of it.
  await update([cake, priya, lake], { ...sent(homes), keys: withWeb, site: true });
  assert.equal((await texts(ask)).length, 3);
  assert.equal((await news()).changes.length, 4);
  await refuses("add", { text: "paint the shed GREEN" });
  await refuses("add", { text: "  " });
  await refuses("add", { text: "My password is hunter2" });
  await refuses("edit", { id: "nowhere", text: "x" });
  await refuses("forget", { ids: [] });
});

test("the owner puts back what was changed or deleted", async () => {
  const { ask, does } = await signedIn([cake, priya, lake], { links: [["cake", "priya"]] });
  await does("edit", { id: "cake", text: "Birthday cake idea: carrot" });
  await does("forget", { ids: ["priya"] });
  let { past } = await does("look");
  assert.deepEqual(past.map((one) => [one.what, one.by, one.text]).sort(), [["changed", null, cake.text], ["deleted", null, priya.text]]);
  for (const one of past) await does("putBack", { id: one.id });
  assert.deepEqual(await texts(ask), [cake.text, priya.text, lake.text].sort());
  const { changes } = await news(), back = changes.find((change) => change.put?.text === priya.text);
  assert.notEqual(back.put.id, "priya", "The phone never takes a forgotten id again");
  assert.ok(changes.some((change) => change.link?.includes(back.put.id) && change.link.includes("cake")));
  ({ past } = await does("look"));
  assert.deepEqual(past.map((one) => one.text), ["Birthday cake idea: carrot"], "Undoing can be undone");
  await does("emptyPast");
  assert.deepEqual((await does("look")).past, []);
});

test("what an AI asked for shows on the page, where the owner decides", async () => {
  const { ask, does } = await signedIn();
  await use(claude, "forget_memories", { ids: ["cake", "lake"] });
  let { requests, past } = await does("look");
  assert.deepEqual([requests.map((one) => [one.by, one.was]).sort(), past], [[["Claude", cake.text], ["Claude", lake.text]], []], "Asked for isn't done");
  const of = (text) => requests.find((one) => one.was === text).id;
  await does("settle", { ids: [of(cake.text)], yes: true });
  await does("settle", { ids: [of(lake.text)], yes: false });
  assert.deepEqual(await texts(ask), [priya.text, lake.text].sort());
  ({ requests, past } = await does("look"));
  assert.deepEqual([requests, past.map((one) => [one.by, one.text])], [[], [["Claude", cake.text]]]);
  const told = await news();
  assert.deepEqual([told.requests, told.changes.map((change) => change.drop)], [undefined, ["cake"]]);
});

test("what an AI asked for and the phone did can be put back, and what it didn't do can't", async () => {
  const { does } = await signedIn();
  await use(claude, "forget_memories", { ids: ["cake", "lake"] });
  const { requests } = await news(), of = (item) => requests.find((one) => one.item === item).id;
  await update([priya, lake], { ...sent(homes), keys: withWeb, site: true, answered: [of("cake"), of("lake")] });
  assert.deepEqual((await does("look")).past.map((one) => [one.what, one.by, one.text]), [["deleted", "Claude", cake.text]]);
  assert.equal((await database.execute("SELECT count(*) AS n FROM past")).rows[0].n, 1);
});

test("the owner arranges categories on the page", async () => {
  const { does, refuses } = await signedIn();
  const { id } = await does("makeShelf", { name: "Cooking" });
  await does("sort", { id: "cake", shelves: [id] });
  await does("changeShelf", { id, name: "Baking", goal: "One cake a week", due: "2027-03-01" });
  const { orders } = await news();
  assert.deepEqual([...new Set(orders.map((order) => order.source))], ["Your website"]);
  assert.deepEqual(orders.filter((order) => order.shelf === id).map((order) => order.op), ["make", "put", "rename", "plan"]);
  assert.match((await use(claude, "read_category", { category: "Baking" })).text, /lemon drizzle/);
  await does("dropShelf", { id });
  await refuses("sort", { id: "cake", shelves: [id] });
  await refuses("makeShelf", { name: "" });
});

test("keys of AIs are made and cancelled on the page, whatever the phone still says", async () => {
  const { does, refuses } = await signedIn();
  const ping = async (key) => (await send("/mcp", key, { jsonrpc: "2.0", id: 1, method: "ping" })).status;
  const { key } = await does("letIn", { name: "ChatGPT", mayAdd: true });
  assert.match((await use(key, "search_memory", { query: "birthday cake" })).text, /lemon/, "At once, without the phone");
  await does("sendAway", { id: hash(claude) });
  await does("allow", { id: hash(reader), mayAdd: true });
  const again = () => update([cake, priya, lake], { ...sent(homes), keys: withWeb, site: true });
  await again();
  assert.deepEqual([await ping(key), await ping(claude)], [200, 401]);
  assert.deepEqual((await does("look")).guests.map((one) => [one.name, one.mayAdd, one.mine]), [["Brain page", false, true], ["ChatGPT", true, false], ["Reader", true, false]]);
  const { doors } = await news();
  assert.deepEqual(doors.map((door) => [door.op, door.name, door.hash]), [["open", "ChatGPT", hash(key)], ["shut", "Claude", hash(claude)], ["allow", "Reader", hash(reader)]]);
  assert.ok(!JSON.stringify(doors).includes(key));
  // Once the phone has taken it over, its list counts again.
  await update([cake], { ...sent(homes), keys: [withWeb[2], { hash: hash(key), name: "ChatGPT", mayAdd: true }], site: true, answered: doors.map((door) => door.id) });
  assert.equal(await ping(key), 200);
  await update([cake], { ...sent(homes), keys: [withWeb[2]], site: true });
  assert.equal(await ping(key), 401);
  await refuses("sendAway", { id: hash(webKey) });
  await refuses("letIn", { name: "Your website" });
  await does("letIn", { name: "Twice" });
  await refuses("letIn", { name: "twice" });
});

test("before the phone's app is new enough, only what can't get lost is done", async () => {
  const { does, refuses } = await signedIn([cake], { site: undefined });
  assert.equal((await does("look")).ready, false);
  await refuses("add", { text: "Paint the shed" });
  await refuses("forget", { ids: ["cake"] });
  await refuses("makeShelf", { name: "Cooking" });
  await refuses("letIn", { name: "ChatGPT", mayAdd: true });
  await does("letIn", { name: "ChatGPT", mayAdd: false });
  await does("sendAway", { id: hash(claude) });
  assert.equal((await send("/mcp", claude, { jsonrpc: "2.0", id: 1, method: "ping" })).status, 401);
});

test("a new link takes a code and ends the old one", async () => {
  const { ask, secret, refuses } = await signedIn();
  await refuses("newLink", { code: wrongFor(secret) });
  const { key } = (await ask({ do: "control", name: "newLink", given: { code: codeAt(secret, now()) } })).result;
  await update([cake], { ...sent(homes), keys: withWeb, site: true });
  assert.equal(await ask({ do: "look" }), 401);
  const other = browser(key);
  assert.deepEqual(await other({ do: "look" }), { state: "code" });
  assert.equal((await other({ do: "enter", code: codeAt(secret, now()) })).wrong, true, "The code was used already");
  assert.equal((await other({ do: "enter", code: codeAt(secret, now() + 1) })).state, "in");
  assert.equal((await other({ do: "ask", name: "brain_page_data" })).result.structuredContent.brain.memories.length, 1);
});

test("a copy has everything in it, and nothing done on the page can be read in the database", async () => {
  const { does } = await signedIn();
  await does("add", { text: "Paint the shed green" });
  await does("edit", { id: "cake", text: "Birthday cake idea: carrot" });
  await does("letIn", { name: "ChatGPT", mayAdd: true });
  const { memories, next } = await does("copy", { from: "" });
  assert.deepEqual([memories.map((one) => one.text).sort(), next], [["Birthday cake idea: carrot", priya.text, "Paint the shed green", lake.text].sort(), undefined]);
  for (const table of ["past", "doors", "changes", "boxes"]) for (const row of (await database.execute(`SELECT * FROM ${table}`)).rows) assert.doesNotMatch(Object.values(row).map((one) => (one instanceof ArrayBuffer ? Buffer.from(one).toString("latin1") : String(one))).join(" "), /shed|drizzle|carrot/);
});
