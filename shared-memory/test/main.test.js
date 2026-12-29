import assert from "node:assert/strict";
import { createHash, randomBytes } from "node:crypto";
import { mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { beforeEach, test } from "node:test";
import { createClient } from "@libsql/client";
import { codeAt, stepAt } from "../lib/codes.js";
import { brainDoor, guestDoor, ownerDoor } from "../lib/doors.js";
import { hashOfItem, merged } from "../lib/main.js";
import { SharedMemory } from "../lib/memory.js";

// The copy on the server as the real one: how it becomes that, and that nothing can empty it. Every memory here is made up.
const DAY = 86_400_000;
const newKey = () => randomBytes(32).toString("base64url");
const hash = (key) => createHash("sha256").update(key).digest("hex");
const phone = newKey(), claude = newKey(), reader = newKey(), web = newKey(), pc = newKey();
const keys = [{ hash: hash(claude), name: "Claude", mayAdd: true }, { hash: hash(reader), name: "Reader", mayAdd: false }, { hash: hash(web), name: "Brain page", mayAdd: false }];
const item = (id, text, more = {}) => ({ id, kind: "note", text, created: 1_766_000_000_000, updated: 1_766_000_000_000, ...more });
const hashed = (one) => ({ ...one, hash: hashOfItem(one) });
const cake = item("cake", "Birthday cake idea: lemon drizzle"), priya = item("priya", "My sister Priya is allergic to nuts", { kind: "fact" }), lake = item("lake", "The café by the lake opens at eight", { title: "Café" });
const things = [cake, priya, lake];
const shelf = (id, name, parent = null, members = [], more = {}) => ({ id, name, parent, kind: "PLAIN", members, ...more });
const layers = { shelves: [shelf("people", "People", null, ["priya"]), shelf("ideas", "Ideas", null, []), shelf("food", "Food", "ideas", ["cake"])], undecided: {}, settled: [] };
const whole = { links: [["cake", "priya"]], made: [], gone: ["old"], layers, topics: [] };

let database, memory, number = 0, step;
beforeEach(() => {
  database = createClient({ url: `file:${join(mkdtempSync(join(tmpdir(), "main-")), `${number++}.db`)}` });
  memory = new SharedMemory(database, async () => null);
  step = -1;
});

const post = (path, key, body, more = {}) => new Request(`https://example.com${path}`, { method: "POST", headers: { "Content-Type": "application/json", Authorization: `Bearer ${key}`, ...more }, body: JSON.stringify(body) });
const ask = async (body, key = phone) => {
  const reply = await ownerDoor(post("/owner", key, body), memory, hash(phone));
  return { status: reply.status, ...(await reply.json()) };
};
const fine = async (body, key) => {
  const reply = await ask(body, key);
  assert.equal(reply.status, 200, JSON.stringify(reply));
  return reply;
};
/** A whole sync of an app before the change. */
const oldSync = async (items = things, more = {}) => {
  const some = items.map(hashed);
  const { missing } = await fine({ all: some.map((one) => [one.id, one.hash]), keys, taken: [], site: true, ...whole, ...more });
  if (missing.length) await fine({ give: some.filter((one) => missing.includes(one.id)) });
};
const main = (items = things, more = {}) => ({ main: { all: items.map((one) => [one.id, hashOfItem(one)]), ...whole, ...more } });
const use = async (key, name, given = {}) => {
  const { result, error } = await (await guestDoor(post("/mcp", key, { jsonrpc: "2.0", id: 1, method: "tools/call", params: { name, arguments: given } }), memory)).json();
  assert.ok(result, JSON.stringify(error));
  return result.content[0].text;
};
/** Everything moved, with the AIs let in. */
const moved = async (items = things, more = {}) => {
  await oldSync(items, more);
  for (const key of [claude, reader]) await use(key, "memory_status");
  await brainDoor(post("/brain", web, { do: "look" }), memory);
  await fine({ news: true });
  assert.equal((await fine(main(items, more))).main, true);
};
const see = (since = null, have = [], key = phone) => fine({ since, have }, key);
const texts = async () => (await see()).items.map((one) => one.text).sort();
const page = async () => {
  let pass;
  const knock = async (body) => {
    const reply = await (await brainDoor(post("/brain", web, body, pass && { "X-Pass": pass }), memory)).json();
    pass = reply.pass ?? pass;
    return reply;
  };
  const { secret } = await knock({ do: "look" });
  const code = () => codeAt(secret, stepAt(Date.now()) + step++);
  assert.equal((await knock({ do: "protect", secret, code: code() })).state, "in");
  const does = async (name, given) => {
    const reply = await knock({ do: "control", name, given });
    if (reply.error) throw new Error(reply.error);
    return reply.result;
  };
  return { does, code };
};

test("works out the same hashes as the app", () => {
  // From Items.kt, with Gson.
  assert.equal(hashOfItem({ id: "a", kind: "note", text: "x<y & 'z' = \u2028\n", created: 1, updated: 2, title: null }), createHash("sha256").update('{"id":"a","kind":"note","text":"x\\u003cy \\u0026 \\u0027z\\u0027 \\u003d \\u2028\\n","created":1,"updated":2}').digest("hex").slice(0, 32));
});

test("takes over the main copy only when both have exactly the same", async () => {
  await oldSync();
  for (const wrong of [main([cake, priya]), main([...things, item("more", "Something else")]), main([{ ...cake, text: "Other words" }, priya, lake]), main(things, { links: [] })]) assert.equal((await fine(wrong)).main, false);
  assert.equal((await ask({ since: null, have: [] })).status, 412, "Until then the phone has it");
  for (const key of [claude, reader]) await use(key, "memory_status");
  await fine({ news: true });
  await use(claude, "remember", { text: "Balloons are blue" });
  assert.equal((await fine(main())).main, false, "Something still waits for the phone");
  const { added } = await fine({ news: true });
  await oldSync(things, { taken: [added[0].id] });
  assert.equal((await fine(main())).main, true);
  assert.equal((await fine(main())).main, true, "Asked again, because the answer got lost");
  assert.deepEqual(await texts(), things.map((one) => one.text).sort());
  assert.match(await use(reader, "memory_status"), /here, on the owner's website/);
});

test("no phone can empty it or put an older state in its place", async () => {
  await moved();
  const nothing = { all: [], links: [], keys: [], taken: [], topics: [] };
  for (const old of [nothing, { ...nothing, items: [] }, { give: [] }, { wipe: true }, { afresh: true }, { news: true }, { back: "" }, {}]) assert.equal((await ask(old)).status, 410, JSON.stringify(old));
  const other = newKey(), server = new SharedMemory(database, async () => null);
  for (const body of [{ afresh: true }, nothing, { wipe: true }]) assert.ok([409, 410].includes((await ownerDoor(post("/owner", other, body), server, hash(other))).status));
  await fine({ joining: true, changes: [] });
  assert.equal((await texts()).length, 3);
  assert.match(await use(claude, "search_memory", { query: "Priya" }), /allergic/, "The keys still work");
});

test("what is done on a device, on the page and by an AI is there at once for all", async () => {
  await moved();
  const { does } = await page();
  const first = await see();
  assert.deepEqual(first.layers.shelves.map((one) => one.id), ["people", "ideas", "food"]);
  assert.deepEqual(first.gone, []);
  const have = first.items.map((one) => [one.id, one.hash ?? hashOfItem(one)]);
  assert.equal((await see(first.stamp, have)).items, undefined, "Nothing new");

  const { id } = await does("add", { text: "Paint the shed green <now>", title: "Shed" });
  await does("sort", { id, shelves: ["ideas"] });
  await fine({ changes: [{ put: hashed({ ...cake, text: "Birthday cake idea: carrot", updated: cake.updated + 5 }), base: hashOfItem(cake) }, { drop: "lake", base: hashOfItem(lake) }] });
  assert.match(await use(claude, "remember", { text: "Balloons are blue", linkTo: [id] }), /Remembered/);
  assert.match(await use(claude, "edit_memory", { id: "priya", find: "nuts", with: "peanuts" }), /says now: .*peanuts/);

  const next = await see(first.stamp, have);
  assert.deepEqual(next.items.map((one) => one.text).sort(), ["Balloons are blue", "Birthday cake idea: carrot", "My sister Priya is allergic to peanuts", "Paint the shed green <now>"]);
  assert.deepEqual(next.gone, ["lake"]);
  assert.equal(next.items.find((one) => one.text.startsWith("Balloons")).from, "Claude");
  assert.deepEqual(next.layers.shelves.find((one) => one.id === "ideas").members, [id]);
  assert.deepEqual(next.done, [{ source: "Claude", changed: 1, forgotten: 0, sorted: 0, arranged: 0 }]);
  const known = next.items.map((one) => [one.id, hashOfItem(one)]);
  assert.deepEqual((await see(null, known)).items, [], "The device works out the same hashes");
  assert.deepEqual((await see(next.stamp, known)).done, [], "Told once");
  assert.deepEqual((await does("look")).past.map((one) => [one.what, one.by, one.text]).sort(), [["changed", "Claude", priya.text], ["deleted", "your phone", lake.text]]);
});

test("two devices change the same thing, and nothing is lost", async () => {
  await moved();
  const base = hashOfItem(cake);
  await fine({ changes: [{ put: hashed({ ...cake, text: "Cake: carrot", updated: cake.updated + 9 }), base }] });
  await fine({ changes: [{ put: hashed({ ...cake, text: "Cake: plum", updated: cake.updated + 5 }), base }] });
  assert.deepEqual((await texts()).filter((text) => text.startsWith("Cake")), ["Cake: carrot", "Cake: plum"]);
  await fine({ changes: [{ drop: "cake", base }] });
  assert.ok((await texts()).includes("Cake: carrot"), "It said something else when it was deleted");
  await fine({ changes: [{ drop: "priya", base: hashOfItem(priya) }] });
  await fine({ changes: [{ put: hashed({ ...priya, text: "Priya likes nuts", updated: priya.updated + 9 }), base: hashOfItem(priya) }] });
  assert.ok(!(await texts()).some((text) => text.includes("Priya")), "A fact that was forgotten stays forgotten");
  // The same twice does no harm.
  const twice = { changes: [{ put: hashed(item("new", "New")) }, { link: ["new", "cake"] }] };
  await fine(twice);
  await fine(twice);
  assert.equal((await texts()).filter((text) => text === "New").length, 1);
});

test("a phone that comes later gets everything, and brings back nothing that was forgotten", async () => {
  await moved();
  const { does, code } = await page();
  await assert.rejects(does("letPhoneIn", { code: "000000" }), /code/);
  const { key } = await does("letPhoneIn", { name: "New Xiaomi", code: code() });
  assert.deepEqual((await see(null, [], key)).items.length, 3);
  await fine({ joining: true, changes: [{ put: hashed(item("old", "Forgotten long ago")) }, { put: hashed(item("other", cake.text)) }, { put: hashed(item("mine", "Only on the new phone")) }] }, key);
  const all = await see(null, [["old", "x"], ["other", "x"]], key);
  assert.deepEqual(all.items.map((one) => one.id).sort(), ["cake", "lake", "mine", "priya"]);
  assert.deepEqual(all.gone.sort(), ["old", "other"]);
  assert.equal((await ask({ wipe: true }, key)).status, 410);
  // What the owner brings back from a backup on a connected phone is meant.
  await fine({ changes: [{ put: hashed(item("old", "Forgotten long ago")) }] }, key);
  assert.ok((await texts()).includes("Forgotten long ago"));
  const { phones } = await does("look");
  assert.deepEqual(phones.map((one) => one.name), ["New Xiaomi"]);
  await does("sendAway", { id: phones[0].id });
  assert.equal((await ask({ since: null, have: [] }, key)).status, 401);
  assert.equal((await guestDoor(post("/mcp", key, { jsonrpc: "2.0", id: 1, method: "ping" }), memory)).status, 401);
});

test("an AI may delete a few, and many wait for the owner", async () => {
  const some = Array.from({ length: 12 }, (_, at) => item(`n${at}`, `Note number ${at}`));
  await moved(some, { links: [] });
  const { does } = await page();
  assert.match(await use(claude, "forget_memories", { ids: ["n0", "n1"] }), /Forgotten: 2/);
  assert.match(await use(claude, "forget_memories", { ids: ["n2", "n3", "n4"] }), /nothing is deleted until the owner says yes/);
  assert.equal((await texts()).length, 10);
  const { requests } = await see();
  assert.equal(requests.length, 3);
  await fine({ answer: { ids: requests.slice(0, 2).map((one) => one.id), yes: true } });
  await does("settle", { ids: [requests[2].id], yes: false });
  assert.equal((await texts()).length, 8);
  const { past } = await does("look");
  assert.equal(past.length, 4);
  for (const { id } of past) await does("putBack", { id });
  assert.equal((await texts()).length, 12);
});

test("keys are given and taken from the phone and on the page", async () => {
  await moved();
  await fine({ door: { op: "pc", hash: hash(pc), name: "PC", key: pc } });
  const { stamp, items } = await see(null, [], pc);
  assert.equal(items.length, 3);
  await fine({ changes: [{ put: hashed(item("fromPc", "Typed on the PC")) }] }, pc);
  assert.equal((await see(stamp, [], pc)).items.length, 4);
  for (const body of [{ door: { op: "shut", hash: hash(claude) } }, { was: layers, layers }, { answer: { ids: [], yes: true } }, { wipe: true }]) assert.equal((await ask(body, pc)).status, 400, "That isn't the PC's");
  const chat = newKey();
  await fine({ door: { op: "open", hash: hash(chat), name: "ChatGPT", mayAdd: false, key: chat } });
  assert.match(await use(chat, "search_memory", { query: "PC" }), /Typed on the PC/, "It is let in at once");
  await fine({ door: { op: "allow", hash: hash(chat), mayAdd: true } });
  assert.match(await use(chat, "remember", { text: "Hats are fun" }), /Remembered/);
  await fine({ door: { op: "shut", hash: hash(chat) } });
  assert.deepEqual((await see()).keys.map((one) => one.name), ["Brain page", "Claude", "Reader"]);
});

test("keeps copies by itself, and brings back what is missing", async () => {
  await moved();
  const { does } = await page();
  await database.execute({ sql: "UPDATE copies SET at = at", args: [] });
  await does("forget", { ids: ["cake", "priya"] });
  await does("dropShelf", { id: "food" });
  await does("edit", { id: "lake", text: "The café opens at nine", title: "Café" });
  const { copies } = await does("look");
  assert.deepEqual(copies.map((one) => [one.memories, one.why]), [[3, "handed over"]]);
  assert.deepEqual(await does("restore", { at: copies[0].at }), { back: 2 });
  const all = await see();
  assert.deepEqual(all.items.map((one) => one.text).sort(), [cake.text, priya.text, "The café opens at nine"].sort(), "What is newer here stays");
  assert.deepEqual(all.links, [["cake", "priya"]]);
  assert.deepEqual(all.layers.shelves.map((one) => [one.name, one.parent, one.members]), [["People", null, ["priya"]], ["Ideas", null, []], ["Food", "ideas", ["cake"]]]);
  await does("emptyPast");
  assert.equal((await does("look")).copies.length, 1);
  for (const { box } of (await database.execute("SELECT box FROM copies")).rows) assert.doesNotMatch(Buffer.from(box).toString("latin1"), /cake|Priya/);
});

test("before the first change of each day there is a copy, and old ones go", async (t) => {
  await moved();
  const { does } = await page();
  t.mock.timers.enable({ apis: ["Date"], now: Date.now() });
  const start = Date.now();
  for (let day = 1; day <= 14; day++) {
    t.mock.timers.setTime(start + day * (DAY + 1000));
    await fine({ changes: [{ put: hashed(item(`d${day}`, `Day ${day}`)) }] });
    await fine({ changes: [{ put: hashed(item(`e${day}`, `Evening ${day}`)) }] });
  }
  t.mock.timers.reset();
  const { copies } = await does("look");
  assert.equal(copies.length, 11);
  assert.deepEqual([copies[0].memories, copies.at(-1).why], [29, "handed over"]);
});

test("a file that was downloaded brings everything back, also to an empty brain", async () => {
  await moved();
  const { does } = await page();
  const saved = { ...(await does("copy", { from: "" })) };
  assert.equal(saved.memories.length, 3);
  await does("forget", { ids: ["cake", "priya", "lake"] });
  for (const wrong of [{ items: [{ id: "x" }] }, { links: [["a", "a"]] }, { shelves: [{ id: "x", name: "" }] }, { ids: [["a"]] }]) await assert.rejects(does("bringBack", wrong), /isn’t a copy/);
  const { ids, back } = await does("bringBack", { items: saved.memories });
  assert.equal(back, 3);
  await does("bringBack", { links: saved.links, shelves: saved.categories, ids });
  const all = await see();
  assert.deepEqual([all.items.length, all.links, all.gone.length], [3, [["cake", "priya"]], 0]);
  assert.deepEqual(all.layers.shelves.find((one) => one.name === "Food").members, ["cake"]);
  assert.equal((await does("bringBack", { items: saved.memories })).back, 0, "Twice does no harm");
});

test("a lot goes in several copies' parts and comes back whole", async () => {
  const some = Array.from({ length: 40 }, (_, at) => item(`big${at}`, randomBytes(20_000).toString("hex")));
  await moved(some, { links: [], layers: { shelves: [], undecided: {}, settled: [] } });
  assert.ok((await database.execute("SELECT count(*) AS n FROM copies")).rows[0].n > 1);
  const { does } = await page();
  await does("forget", { ids: some.slice(0, 30).map((one) => one.id) });
  const { copies } = await does("look");
  assert.equal((await does("restore", { at: copies.at(-1).at })).back, 30);
});

test("categories that were changed on both sides come together", () => {
  const was = { shelves: [shelf("a", "A", null, ["1", "2"]), shelf("b", "B", null, ["3"]), shelf("c", "C", "b")], undecided: {}, settled: [] };
  const all = () => true;
  const now = { ...was, shelves: [shelf("b", "B", null, ["3", "2"]), shelf("a", "Alpha", null, ["1"]), shelf("c", "C", "b"), shelf("n", "New", null, ["9"])], undecided: { 4: ["a", "b"] } };
  const here = { ...was, shelves: [shelf("a", "A", null, ["1", "2", "5"]), shelf("b", "Bee", null, []), shelf("c", "C", "b"), shelf("m", "new", null, ["8"])] };
  const both = merged(now, was, here, all);
  assert.deepEqual(both.shelves.map((one) => [one.id, one.name, one.members]), [["b", "Bee", ["2"]], ["a", "Alpha", ["1", "5"]], ["c", "C", []], ["m", "new", ["8", "9"]]]);
  assert.deepEqual(both.undecided, { 4: ["a", "b"] });
  // One that was removed on one side takes what the other side didn't put inside it since with it.
  const less = merged({ ...was, shelves: [was.shelves[0]] }, was, { ...was, shelves: [...was.shelves, shelf("d", "D", "b", ["7"])] }, all);
  assert.deepEqual(less.shelves.map((one) => [one.id, one.parent]), [["a", null], ["d", null]]);
  // Two moves that would make a circle: the second isn't done.
  const flat = { shelves: [shelf("x", "X"), shelf("y", "Y")] };
  const circle = merged({ shelves: [shelf("x", "X", "y"), shelf("y", "Y")] }, flat, { shelves: [shelf("x", "X"), shelf("y", "Y", "x")] }, all);
  assert.deepEqual(circle.shelves.map((one) => one.parent), [null, "x"]);
});

test("the phone sorts, and what others did meanwhile stays", async () => {
  await moved();
  const { does } = await page();
  await does("sort", { id: "lake", shelves: ["ideas"] });
  await fine({ was: layers, layers: { ...layers, shelves: layers.shelves.map((one) => (one.id === "people" ? { ...one, name: "Family" } : one)) } });
  const { layers: now } = await see();
  assert.deepEqual(now.shelves.map((one) => [one.name, one.members]), [["Family", ["priya"]], ["Ideas", ["lake"]], ["Food", ["cake"]]]);
});

test("a picture stays while a memory needs it, whatever one phone has", async () => {
  const album = item("album", "Beach", { file: "PICTURE" });
  await moved([...things, album]);
  const shot = Buffer.from([0xff, 0xd8, 0xff, 0xe0]).toString("base64");
  assert.deepEqual((await fine({ pictures: [["album", "s", 1]] })).missing, ["album"]);
  await fine({ show: [{ id: "album", state: "s", page: 0, data: shot }] });
  assert.deepEqual((await fine({ pictures: [] })).missing, []);
  const left = async () => (await database.execute("SELECT count(*) AS n FROM pictures")).rows[0].n;
  assert.equal(await left(), 1);
  await fine({ changes: [{ drop: "album", base: hashOfItem(album) }] });
  await fine({ pictures: [] });
  assert.equal(await left(), 0);
});

test("a slow clock doesn't undo a change, and looking for news costs little", async () => {
  await moved();
  const { stamp } = await see();
  assert.equal((await fine({ peek: stamp })).same, true);
  await fine({ changes: [{ put: hashed({ ...cake, text: "Cake: plum", updated: cake.updated - 9 }), base: hashOfItem(cake) }] });
  assert.equal((await fine({ peek: stamp })).same, false);
  const now = (await see()).items.find((one) => one.id === "cake");
  assert.deepEqual([now.text, now.updated], ["Cake: plum", cake.updated + 1]);
});
