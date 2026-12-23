import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { createHash, randomBytes } from "node:crypto";
import { readdirSync, readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { after, before, beforeEach, test } from "node:test";
import postgres from "postgres";

// Runs the real function in Deno against an empty Postgres database, whose address is in TEST_DB_URL. Every memory here is made up.
const PORT = 8799;
const URL_ = `http://127.0.0.1:${PORT}`;
const newKey = () => randomBytes(32).toString("base64url");
const hash = (key) => createHash("sha256").update(key).digest("hex");
const phone = newKey(), claude = newKey(), reader = newKey();
const keys = [{ hash: hash(claude), name: "Claude", mayAdd: true }, { hash: hash(reader), name: "Reader", mayAdd: false }];
const item = (id, text, kind = "note", at = 1_766_000_000_000) => ({ id, text, kind, created: at, updated: at });
const cake = item("cake", "Birthday cake idea: lemon drizzle with almonds");
const priya = item("priya", "My sister Priya is allergic to nuts", "fact");
const lake = item("lake", "The café by the lake opens at eight");
let server;

const send = (path, key, body, method = "POST") => fetch(`${URL_}/memory${path}`, {
  method, headers: { "Content-Type": "application/json", ...(key && { Authorization: `Bearer ${key}` }) }, body: body === undefined ? undefined : JSON.stringify(body),
});
const sync = async (items, more = {}) => {
  const reply = await send("/owner", phone, { items, links: [], keys, taken: [], ...more });
  assert.equal(reply.status, 200, await reply.clone().text());
  return reply.json();
};
const rpc = async (key, method, params) => (await send("/mcp", key, { jsonrpc: "2.0", id: 1, method, params })).json();
const use = async (key, name, given) => {
  const { result } = await rpc(key, "tools/call", { name, arguments: given });
  return { text: result.content[0].text, failed: result.isError };
};
const search = async (query) => {
  const { text } = await use(claude, "search_memory", { query });
  return text.startsWith("[") ? JSON.parse(text) : [];
};

before(async () => {
  const sql = postgres(process.env.TEST_DB_URL, { onnotice: () => {} });
  await sql`drop schema if exists jarvis cascade`;
  const folder = new URL("../supabase/migrations/", import.meta.url);
  for (const file of readdirSync(folder).sort()) await sql.unsafe(readFileSync(new URL(file, folder), "utf8"));
  await sql`insert into jarvis.keys (hash) values (${hash(phone)})`;
  await sql.end();
  const index = fileURLToPath(new URL("../supabase/functions/memory/index.js", import.meta.url));
  server = spawn("npx", ["deno", "run", "--allow-net", "--allow-env", "--allow-read", index], {
    stdio: ["ignore", "ignore", "inherit"], detached: true, env: { ...process.env, SUPABASE_DB_URL: process.env.TEST_DB_URL, DENO_SERVE_ADDRESS: `tcp:127.0.0.1:${PORT}` },
  });
  for (let tries = 0; tries < 120; tries++) {
    if (await fetch(URL_).then(() => true, () => false)) return;
    await new Promise((resolve) => setTimeout(resolve, 500));
  }
  throw new Error("The function didn't start.");
});
after(() => process.kill(-server.pid));
beforeEach(async () => assert.equal((await send("/owner", phone, { wipe: true })).status, 200));

test("refuses everyone without the right key", async () => {
  await sync([priya]);
  for (const [path, key] of [["/owner", null], ["/owner", claude], ["/owner", newKey()], ["/mcp", null], ["/mcp", phone], ["/mcp", newKey()], ["/mcp", "short"], ["/", claude], ["/other", phone]]) {
    const reply = await send(path, key, { jsonrpc: "2.0", id: 1, method: "tools/list" });
    assert.equal(reply.status, 401, `${path} ${key}`);
    assert.doesNotMatch(await reply.text(), /Priya/);
  }
  await sync([priya], { keys: [...keys, { hash: hash(phone), name: "Thief", mayAdd: true }] });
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
  assert.deepEqual((await rpc(reader, "tools/list")).result.tools.map((tool) => tool.name), ["search_memory", "recent_memories"]);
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
