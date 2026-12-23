import assert from "node:assert/strict";
import { createHash, randomBytes } from "node:crypto";
import { mkdtempSync, readdirSync, readFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { beforeEach, test } from "node:test";
import { createClient } from "@libsql/client";
import { guestDoor, ownerDoor } from "../lib/doors.js";
import { meaning } from "../lib/meaning.js";
import { SharedMemory } from "../lib/memory.js";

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
  const { text } = await use(claude, "search_memory", { query });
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
  for (const text of ["My password is hunter2", "Card 4111 1111 1111 1111", "x".repeat(2_001), " "]) assert.equal((await use(claude, "remember", { text })).failed, true, text.slice(0, 30));
  assert.equal((await use(claude, "remember", { text: "Ring 020 7946 0018 about the party" })).failed, false);
  assert.equal((await use(claude, "remember", { text: "Hats", linkTo: ["nowhere"] })).failed, true);
  assert.ok((await rpc(reader, "tools/call", { name: "remember", arguments: { text: "Hats" } })).error);
  const told = [(await rpc(reader, "initialize")).result.instructions, ...(await rpc(claude, "tools/list")).result.tools.map((tool) => tool.description)];
  for (const text of told) assert.match(text, /[Oo]nly .*when the owner asks for it in this chat/);
  assert.deepEqual((await rpc(reader, "tools/list")).result.tools.map((tool) => tool.name), ["search_memory", "recent_memories", "list_topics", "read_topic", "read_memory"]);
});

test("speaks the protocol", async () => {
  await sync([]);
  assert.equal((await rpc(claude, "initialize", { protocolVersion: "2025-06-18" })).result.protocolVersion, "2025-06-18");
  assert.equal((await rpc(claude, "initialize", { protocolVersion: "1999-01-01" })).result.protocolVersion, "2025-11-25");
  assert.equal((await rpc(claude, "resources/list")).error.code, -32601);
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
  assert.equal((await rpc(claude, "tools/list")).result.tools.length, 6);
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
  const tables = (await old.execute("SELECT name FROM sqlite_master WHERE type = 'table'")).rows.map((row) => row.name);
  assert.deepEqual(tables.sort(), ["boxes", "keys", "pages"]);
});

test("starts afresh for a phone with another key", async () => {
  await update([cake]);
  const other = newKey();
  const reply = await ownerDoor(new Request("https://example.com/owner", { method: "POST", headers: { Authorization: `Bearer ${other}` }, body: '{"news":true}' }), memory, hash(other));
  assert.equal(reply.status, 400);
  assert.equal((await database.execute("SELECT count(*) AS n FROM boxes")).rows[0].n, 0);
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
