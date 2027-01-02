import assert from "node:assert/strict";
import { createHash, randomBytes } from "node:crypto";
import { mkdtempSync, readdirSync, readFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { beforeEach, test } from "node:test";
import { createClient } from "@libsql/client";
import { codeAt, passFor, squares, stepAt } from "../lib/codes.js";
import { brainDoor, guestDoor, homeDoor, seeDoor } from "../lib/doors.js";
import { Entry, hashOf, newKey } from "../lib/entry.js";
import { PIECE } from "../lib/files.js";
import { meaning } from "../lib/meaning.js";
import { Store } from "../lib/memory.js";
import { aboutResource, aboutServer, aboutWhole, register, token } from "../lib/oauth.js";
import { page } from "../lib/page.js";

// Knocks on every door as Vercel does, with a real libSQL database in a file. Every memory here is made up.
const SITE = "https://brain.example", SETUP = "a setup code";
const folder = mkdtempSync(join(tmpdir(), "brain-"));
let count = 0, database, entry, me;

const ask = async (sent, who = me) => {
  const reply = await brainDoor(new Request(`${SITE}/brain`, { method: "POST", headers: { ...(who?.key && { Authorization: `Bearer ${who.key}` }), ...(who?.pass && { "X-Pass": who.pass }) }, body: JSON.stringify(sent) }), entry);
  assert.match(reply.headers.get("Set-Cookie"), /^__Host-brain=; .*Max-Age=0/, "No browser keeps a pass");
  return { status: reply.status, ...(await reply.json()) };
};
const control = async (name, given) => {
  const answer = await ask({ do: "control", name, given });
  assert.equal(answer.state, "in", JSON.stringify(answer));
  return answer.result;
};
const refused = async (name, given) => (await ask({ do: "control", name, given })).error;
const brain = async () => (await ask({ do: "ask", name: "brain_page_data" })).result.structuredContent.brain;
const rpc = (key, method, params) => guestDoor(new Request(`${SITE}/mcp`, { method: "POST", headers: key ? { Authorization: `Bearer ${key}` } : {}, body: JSON.stringify({ jsonrpc: "2.0", id: 1, method, params }) }), entry);
const use = async (key, name, given = {}) => {
  const { result, error } = await (await rpc(key, "tools/call", { name, arguments: given })).json();
  return error ? { failed: true, text: error.message } : { text: result.content[0].text, failed: result.isError, result };
};
/** Another code each time, because none works twice. Up to one step ahead is taken. */
const next = async () => {
  await entry.store.read("UPDATE owner SET step = 0");
  return codeAt(me.secret, stepAt(Date.now()));
};
const own = async () => {
  const key = newKey();
  const begun = await ask({ do: "begin", code: SETUP }, { key });
  assert.equal(begun.state, "new");
  const done = await ask({ do: "protect", secret: begun.secret, code: codeAt(begun.secret, stepAt(Date.now())) }, { key });
  assert.equal(done.state, "in");
  return { key, secret: begun.secret, pass: done.pass };
};

beforeEach(async () => {
  database = createClient({ url: `file:${join(folder, `${count++}.db`)}` });
  entry = new Entry(new Store(database, async () => null), SETUP);
  me = await own();
});

test("belongs to whoever knows the setup code, and only once", async () => {
  entry = new Entry(new Store(createClient({ url: `file:${join(folder, "fresh.db")}` }), async () => null), SETUP);
  assert.equal((await ask({ do: "look" }, null)).state, "setup");
  assert.equal((await ask({ do: "begin", code: "wrong" }, { key: newKey() })).wrong, true);
  assert.equal((await ask({ do: "look" }, null)).state, "setup");
  // Somebody who stops halfway can begin again, because there is nothing behind it yet.
  assert.equal((await ask({ do: "begin", code: SETUP }, { key: newKey() })).state, "new");
  me = await own();
  assert.equal((await ask({ do: "begin", code: SETUP }, { key: newKey() })).state, "gone");
  assert.equal((await ask({ do: "look" }, null)).state, "gone");
  assert.equal((await ask({ do: "look" }, { key: newKey() })).state, "gone");
  assert.equal((await ask({ do: "look" })).state, "in");
});

test("nobody begins without a setup code in Vercel, and guessing it is stopped", async () => {
  const store = new Store(createClient({ url: `file:${join(folder, "guess.db")}` }), async () => null);
  for (const code of [undefined, "", "short"]) {
    entry = new Entry(store, code);
    assert.equal((await ask({ do: "look" }, null)).state, "unready");
    assert.equal((await ask({ do: "begin", code }, { key: newKey() })).state, "unready");
  }
  entry = new Entry(store, SETUP);
  for (let turn = 0; turn < 5; turn++) {
    // Asking for another app in between doesn't start the count again.
    await ask({ do: "lost app", code: "x" }, { key: newKey() });
    assert.equal((await ask({ do: "begin", code: "wrong" }, { key: newKey() })).wrong, true);
  }
  const shut = await ask({ do: "begin", code: SETUP }, { key: newKey() });
  assert.ok(shut.wrong && shut.shut > Date.now(), "Even the right one has to wait now");
});

test("the page needs both the link and a code", async () => {
  await control("add", { text: "The spare key is under the blue pot" });
  for (const who of [{ key: me.key }, { key: me.key, pass: "1999999999999." + "a".repeat(43) }, { key: newKey(), pass: me.pass }, { pass: me.pass }]) {
    for (const sent of [{ do: "ask", name: "brain_page_data" }, { do: "control", name: "backup", given: { from: "" } }, { do: "new link", code: "000000" }, { do: "file", file: { list: {} } }]) {
      const answer = await ask(sent, who);
      assert.ok(["code", "gone"].includes(answer.state) && !answer.result && !answer.key, JSON.stringify(answer));
    }
  }
  const used = codeAt(me.secret, stepAt(Date.now()));
  assert.equal((await ask({ do: "enter", code: used }, { key: me.key })).wrong, true, "The code from the setup doesn't work twice");
  const answer = await ask({ do: "enter", code: await next() }, { key: me.key });
  assert.equal(answer.state, "in");
  assert.equal(answer.missed, 1);
  for (let turn = 0; turn < 5; turn++) await ask({ do: "enter", code: "000000" }, { key: me.key });
  assert.ok((await ask({ do: "enter", code: await next() }, { key: me.key })).shut > Date.now());
});

test("the owner writes, changes, links, sorts and deletes", async () => {
  const { id: one } = await control("add", { text: "Priya is allergic to nuts" });
  const { id: two } = await control("add", { text: "Lemon cake\n- [ ] Buy almonds due:2027-03-01", title: "Cake", linkTo: [one] });
  assert.match(await refused("add", { text: "priya is allergic to nuts" }), /already/);
  assert.match(await refused("add", { text: "My password is hunter2" }), /never kept/);
  assert.match(await refused("add", { text: " " }), /nothing/i);
  await control("sort", { id: one, shelves: ["people"] });
  let now = await brain();
  assert.equal(now.links.length, 1);
  assert.deepEqual(now.tasks.map((task) => [task.words, task.due]), [["Buy almonds", "2027-03-01"]]);
  assert.deepEqual(now.layers.shelves.map((shelf) => shelf.name), ["People", "Projects", "Education", "Places"]);
  await control("edit", { id: one, text: "Priya is allergic to walnuts", title: "" });
  await control("link", { away: [[two, one]] });
  now = await brain();
  assert.equal(now.links.length, 0);
  assert.equal(now.layers.shelves[0].members.length, 1, "It stays in its category");
  await control("forget", { ids: [one] });
  now = await brain();
  assert.deepEqual(now.memories.map((memory) => memory.id), [two]);
  assert.equal(now.layers.shelves[0].members.length, 0);
});

test("what was changed or deleted can be put back", async () => {
  const { id: one } = await control("add", { text: "First words" });
  const { id: two } = await control("add", { text: "Another", linkTo: [one] });
  await control("sort", { id: one, shelves: ["people", "places"] });
  await control("edit", { id: one, text: "Second words", title: "" });
  await control("forget", { ids: [one] });
  const { past } = await control("look");
  assert.deepEqual(past.map((entry) => entry.what).sort(), ["changed", "deleted"]);
  assert.match(await refused("putBack", { id: past.find((entry) => entry.what === "changed").id }), /deleted since/);
  await control("putBack", { id: past.find((entry) => entry.what === "deleted").id });
  let now = await brain();
  assert.equal(now.memories.find((memory) => memory.id === one).begins, "Second words");
  assert.equal(now.links.length, 1);
  assert.equal(now.layers.shelves.filter((shelf) => shelf.members.length).length, 2);
  await control("putBack", { id: past.find((entry) => entry.what === "changed").id });
  now = await brain();
  assert.equal(now.memories.find((memory) => memory.id === one).begins, "First words");
  await control("forget", { ids: [two] });
  await control("emptyPast");
  assert.deepEqual((await control("look")).past, []);
});

test("categories are made, changed, moved and removed", async () => {
  const { id: work } = await control("makeShelf", { name: "Work" });
  const { id: tax } = await control("makeShelf", { name: "Tax", inside: work });
  assert.match(await refused("makeShelf", { name: "work" }), /already/);
  await control("changeShelf", { id: tax, name: "Taxes", inside: "projects", goal: "Send it", step: "", due: "2027-01-31" });
  const shelf = (await brain()).layers.shelves.find((one) => one.id === tax);
  assert.deepEqual([shelf.name, shelf.parent, shelf.goal, shelf.due, shelf.step], ["Taxes", "projects", "Send it", "2027-01-31", undefined]);
  assert.match(await refused("changeShelf", { id: "projects", name: "Projects", inside: tax }), /itself/);
  const { id } = await control("add", { text: "Ask about receipts", to: tax });
  await control("dropShelf", { id: "projects" });
  const now = await brain();
  assert.ok(!now.layers.shelves.some((one) => [tax, "projects"].includes(one.id)));
  assert.equal(now.memories[now.layers.unsorted[0]].id, id, "Its memory is still there");
});

test("an AI with a key does what it may, and nothing else", async () => {
  const { key: writer } = await control("letIn", { name: "Writer", mayAdd: true });
  const { key: reader } = await control("letIn", { name: "Reader", mayAdd: false });
  for (const key of [undefined, newKey(), me.key, hashOf(writer).slice(0, 43)]) {
    const reply = await rpc(key, "tools/list");
    assert.equal(reply.status, 401);
    assert.equal(reply.headers.get("WWW-Authenticate"), `Bearer resource_metadata="${SITE}/.well-known/oauth-protected-resource/mcp", scope="memory"`);
  }
  const added = await use(writer, "remember", { text: "The party is on 4 March", category: "People › Priya Shah" });
  assert.match(added.text, /Remembered.*People › Priya Shah/);
  const { startedAt: found } = JSON.parse((await use(reader, "search_memory", { query: "party" })).text);
  assert.deepEqual([found.text, found.addedBy, found.categories], ["The party is on 4 March", "Writer", ["People › Priya Shah"]]);
  const names = async (key) => (await (await rpc(key, "tools/list")).json()).result.tools.map((tool) => tool.name);
  const [all, few] = [await names(writer), await names(reader)];
  assert.deepEqual(all.filter((name) => !few.includes(name)), ["remember", "link_memories", "edit_memory", "forget_memories", "sort_memories", "change_category"]);
  assert.equal((await use(reader, "remember", { text: "Something" })).failed, true);
  assert.match((await use(writer, "edit_memory", { id: found.id, find: "4 March", with: "5 March" })).text, /5 March/);
  assert.match((await use(writer, "sort_memories", { moves: [{ ids: [found.id], to: "Projects" }] })).text, /Sorted: 1 in Projects/);
  assert.match((await use(writer, "change_category", { action: "plan", category: "Projects", goal: "Have fun" })).text, /Changed the plan/);
  const { id: other } = await control("add", { text: "Bring candles" });
  assert.equal((await use(writer, "link_memories", { first: other, second: found.id })).text, "Linked.");
  assert.equal(JSON.parse((await use(reader, "read_memory", { id: other })).text).linkedTo[0].id, found.id);
  for (const name of ["list_categories", "read_category", "recent_memories", "memory_status", "list_files", "show_brain"]) assert.equal((await use(reader, name, { category: "Projects" })).failed, false, name);

  const { guests } = await control("look");
  assert.deepEqual(guests.map((guest) => [guest.name, guest.mayAdd, guest.used !== null]).sort(), [["Reader", false, true], ["Writer", true, true]]);
  await control("allow", { id: guests.find((guest) => guest.name === "Writer").id, mayAdd: false });
  assert.equal((await use(writer, "remember", { text: "Something" })).failed, true);
  await control("sendAway", { id: guests.find((guest) => guest.name === "Writer").id });
  assert.equal((await rpc(writer, "ping")).status, 401);
});

test("many deletions by AIs wait for the owner, however they are split up", async () => {
  const { key } = await control("letIn", { name: "Claude", mayAdd: true });
  const ids = [];
  for (let at = 0; at < 8; at++) ids.push((await control("add", { text: `Memory number ${at}` })).id);
  assert.match((await use(key, "forget_memories", { ids: ids.slice(0, 3) })).text, /Deleted: 3/);
  assert.match((await use(key, "forget_memories", { ids: ids.slice(3, 5) })).text, /Nothing is deleted yet/);
  assert.equal((await brain()).memories.length, 5);
  const { requests } = await control("look");
  assert.deepEqual([requests.length, requests[0].by, requests[0].items.length], [1, "Claude", 2]);
  await control("settle", { id: requests[0].id, yes: true });
  assert.equal((await brain()).memories.length, 3);
  await use(key, "forget_memories", { ids: ids.slice(5) });
  await control("settle", { id: (await control("look")).requests[0].id, yes: false });
  assert.equal((await brain()).memories.length, 3);
});

test("the owner chooses whether AIs wait to be asked", async () => {
  const { key } = await control("letIn", { name: "Claude", mayAdd: true });
  const told = async () => [(await (await rpc(key, "initialize", { protocolVersion: "2025-06-18" })).json()).result.instructions, (await (await rpc(key, "tools/list")).json()).result.tools[0].description];
  for (const words of await told()) assert.match(words, /[Oo]nly .*when the owner asks/);
  await control("set", { freely: true });
  for (const words of await told()) assert.match(words, /lets you/);
});

// ---- Signing in, as Claude and ChatGPT do ----

const BACK = "https://claude.ai/api/mcp/auth_callback";
const signUp = async (sent) => (await register(new Request(`${SITE}/register`, { method: "POST", body: JSON.stringify(sent) }))).json();
const swap = async (sent) => { const reply = await token(new Request(`${SITE}/token`, { method: "POST", body: new URLSearchParams(sent) }), entry, SITE); return { status: reply.status, ...(await reply.json()) }; };
const wish = async (more = {}) => {
  const { client_id } = await signUp({ client_name: "Claude", redirect_uris: [BACK] }), code_verifier = randomBytes(32).toString("base64url");
  return { code_verifier, asked: { response_type: "code", client_id, redirect_uri: BACK, code_challenge: createHash("sha256").update(code_verifier).digest("base64url"), code_challenge_method: "S256", state: "s&1", resource: `${SITE}/mcp`, scope: "memory", ...more } };
};

test("an AI signs in once the owner says yes", async () => {
  const about = await aboutResource(SITE).json(), server = await aboutServer(SITE).json();
  assert.deepEqual([about.resource, about.authorization_servers, server.issuer, server.code_challenge_methods_supported], [`${SITE}/mcp`, [SITE], SITE, ["S256"]]);
  const { asked, code_verifier } = await wish();
  assert.deepEqual((await ask({ do: "who asks", asked })).result, { name: "Claude", to: "claude.ai", here: false });
  assert.equal((await ask({ do: "answer", asked, yes: true, mayAdd: true }, { key: me.key })).state, "code", "Not without a code");
  const no = new URL((await ask({ do: "answer", asked, yes: false })).result.go);
  assert.deepEqual([no.searchParams.get("error"), no.searchParams.get("code")], ["access_denied", null]);
  const go = new URL((await ask({ do: "answer", asked, yes: true, mayAdd: true })).result.go);
  assert.deepEqual([go.origin + go.pathname, go.searchParams.get("state"), go.searchParams.get("iss")], [BACK, "s&1", SITE]);
  const code = go.searchParams.get("code");
  assert.equal((await rpc(code, "ping")).status, 401, "The code itself opens nothing");
  const got = await swap({ grant_type: "authorization_code", code, client_id: asked.client_id, redirect_uri: BACK, code_verifier, resource: `${SITE}/mcp` });
  assert.equal(got.status, 200);
  assert.match((await use(got.access_token, "remember", { text: "I like tea" })).text, /Remembered/);
  assert.equal((await rpc(got.refresh_token, "ping")).status, 401, "Only the access token opens the brain");
  assert.equal((await swap({ grant_type: "authorization_code", code, client_id: asked.client_id, code_verifier })).error, "invalid_grant", "A code works once");

  assert.equal((await swap({ grant_type: "refresh_token", refresh_token: got.refresh_token, client_id: "other" })).error, "invalid_grant");
  const again = await swap({ grant_type: "refresh_token", refresh_token: got.refresh_token, client_id: asked.client_id });
  assert.equal((await rpc(again.access_token, "ping")).status, 200);
  await entry.store.read("UPDATE tokens SET until = until - 61000 WHERE hash = ?", hashOf(got.refresh_token));
  assert.equal((await swap({ grant_type: "refresh_token", refresh_token: got.refresh_token, client_id: asked.client_id })).error, "invalid_grant", "A used one stops soon");
  await entry.store.read("UPDATE tokens SET until = 1 WHERE hash = ?", hashOf(again.access_token));
  assert.equal((await rpc(again.access_token, "ping")).status, 401, "It runs out");
  const { guests } = await control("look");
  assert.deepEqual(guests.map((guest) => guest.name), ["Claude"]);
  await control("sendAway", { id: guests[0].id });
  assert.equal((await swap({ grant_type: "refresh_token", refresh_token: again.refresh_token, client_id: asked.client_id })).error, "invalid_grant");
});

test("an AI that was given the address without /mcp gets in too", async () => {
  const rules = JSON.parse(readFileSync(new URL("../vercel.json", import.meta.url)));
  assert.equal(rules.rewrites.find((one) => one.source === "/").destination, "/api/home");
  assert.equal(rules.redirects, undefined, "A redirect would come before it");
  assert.equal(rules.trailingSlash, false, "So /mcp/ leads to /mcp");
  const message = JSON.stringify({ jsonrpc: "2.0", id: 1, method: "initialize", params: { protocolVersion: "2025-11-25" } });
  for (const [path, door] of [["/", homeDoor], ["/brain", brainDoor]]) {
    const knock = (init) => door(new Request(SITE + path, init), entry);
    const away = await knock({ method: "POST", body: message });
    assert.deepEqual([away.status, away.headers.get("WWW-Authenticate")], [401, `Bearer resource_metadata="${SITE}/.well-known/oauth-protected-resource", scope="memory"`]);
    const { resource } = await aboutWhole(SITE).json();
    assert.equal(resource, SITE);
    for (const wanted of [resource, `${SITE}/`, SITE + path]) {
      const { asked, code_verifier } = await wish({ resource: wanted });
      const code = new URL((await ask({ do: "answer", asked, yes: true })).result.go).searchParams.get("code");
      const got = await swap({ grant_type: "authorization_code", code, client_id: asked.client_id, redirect_uri: BACK, code_verifier, resource: wanted });
      const headers = { Authorization: `Bearer ${got.access_token}` };
      assert.equal((await (await knock({ method: "POST", headers, body: message })).json()).result.serverInfo.name, "my-brain");
      assert.equal((await knock({ headers: { ...headers, Accept: "text/event-stream" } })).status, 405, "No stream");
    }
  }
  const browser = await homeDoor(new Request(`${SITE}/`, { headers: { Accept: "text/html" } }), entry);
  assert.deepEqual([browser.status, browser.headers.get("Location")], [302, "/brain"]);
  assert.match((await brainDoor(new Request(`${SITE}/brain`), entry)).headers.get("Content-Type"), /html/);
});

test("a sign-in that isn't right goes nowhere", async () => {
  for (const redirect_uris of [undefined, [], ["http://evil.example/x"], ["javascript:alert(1)"], ["data:text/html,x"], [BACK, "file:///x"], ["https://a.example/#x"]]) assert.ok((await signUp({ redirect_uris })).error, String(redirect_uris));
  for (const more of [{ redirect_uri: "https://evil.example/api/mcp/auth_callback" }, { redirect_uri: `${BACK}/x` }, { client_id: "x" }, { client_id: Buffer.from('{"n":"x","r":["javascript:alert(1)"]}').toString("base64url"), redirect_uri: "javascript:alert(1)" }, { code_challenge_method: "plain" }, { code_challenge: undefined }, { response_type: "token" }, { resource: "https://other.example/mcp" }, { resource: `${SITE}.evil.example/mcp` }, { resource: "x" }]) {
    const { asked } = await wish(more);
    for (const sent of [{ do: "who asks", asked }, { do: "answer", asked, yes: true }]) assert.equal((await ask(sent)).status, 400, JSON.stringify(more));
  }
  // On the owner's own computer the port changes, and nothing else may.
  const { client_id } = await signUp({ client_name: "Claude Code", redirect_uris: ["http://localhost/callback"] });
  assert.equal((await ask({ do: "who asks", asked: (await wish({ client_id, redirect_uri: "http://localhost:3118/callback" })).asked })).result.here, true);
  assert.equal((await ask({ do: "who asks", asked: (await wish({ client_id, redirect_uri: "http://localhost:3118/other" })).asked })).status, 400);
  // A stolen code is worth nothing without what only the AI knows, and is used up by the try.
  const { asked, code_verifier } = await wish();
  const code = new URL((await ask({ do: "answer", asked, yes: true })).result.go).searchParams.get("code");
  assert.equal((await swap({ grant_type: "authorization_code", code, client_id: asked.client_id, code_verifier: "guess" })).error, "invalid_grant");
  assert.equal((await swap({ grant_type: "authorization_code", code, client_id: asked.client_id, code_verifier })).error, "invalid_grant");
});

// ---- Looking after it ----

test("a backup brings everything back into another brain", async () => {
  const { id: one } = await control("add", { text: "One", title: "First" });
  const { id: two } = await control("add", { text: "Two", linkTo: [one] });
  const { id: work } = await control("makeShelf", { name: "Work" });
  await control("sort", { id: two, shelves: [work] });
  await control("set", { freely: true });
  const saved = await control("backup", { from: "" });
  assert.equal(saved.next, undefined);
  entry = new Entry(new Store(createClient({ url: `file:${join(folder, "other.db")}` }), async () => null), SETUP);
  me = await own();
  await control("add", { text: "Already here" });
  await control("restore", { memories: saved.memories });
  await control("restore", { links: saved.links, layers: saved.layers, settings: saved.settings });
  const now = await brain();
  assert.equal(now.memories.length, 3);
  assert.equal(now.links.length, 1);
  assert.deepEqual(now.layers.shelves.find((shelf) => shelf.id === work).members.map((at) => now.memories[at].id), [two]);
  assert.equal((await control("look")).settings.freely, true);
  for (const odd of [{ memories: [{ id: "x" }] }, { links: [["a"]] }, { layers: { shelves: [{ id: "a", name: "A", parent: "a", kind: "PLAIN", members: [] }] } }, { memories: [{ id: "<b>", text: "x", created: 1, updated: 1 }] }]) assert.match(await refused("restore", odd), /isn’t a backup/);
});

test("a new link, another app and signing out leave the old ones worth nothing", async () => {
  await control("add", { text: "Still here" });
  const { key: ai } = await control("letIn", { name: "Claude", mayAdd: false });
  const old = { ...me };
  assert.ok((await ask({ do: "new link", code: "000000" })).error);
  const fresh = await ask({ do: "new link", code: await next() });
  me = { ...me, key: fresh.key, pass: fresh.pass };
  assert.equal((await ask({ do: "look" }, old)).state, "gone");
  assert.equal((await brain()).memories.length, 1);
  assert.equal((await rpc(ai, "ping")).status, 200, "AIs stay");

  await new Promise((done) => setTimeout(done, 5));
  const before = me.pass;
  me.pass = (await ask({ do: "sign out others" })).pass;
  assert.equal((await ask({ do: "look" }, { ...me, pass: before })).state, "code");
  assert.equal((await ask({ do: "look" })).state, "in");

  assert.equal((await ask({ do: "lost app", code: "wrong" }, { key: me.key })).wrong, true);
  const another = await ask({ do: "lost app", code: SETUP }, { key: me.key });
  assert.equal(another.state, "new");
  assert.equal((await ask({ do: "look" })).state, "new", "The old sign-in is over");
  const done = await ask({ do: "protect", secret: another.secret, code: codeAt(another.secret, stepAt(Date.now())) }, { key: me.key });
  me.pass = done.pass;
  assert.equal((await brain()).memories.length, 1);
});

test("deleting everything takes a new code and leaves nothing", async () => {
  await control("add", { text: "Gone soon" });
  const { key: ai } = await control("letIn", { name: "Claude", mayAdd: true });
  assert.match(await refused("wipe", { code: "000000" }), /isn’t right/);
  assert.equal((await brain()).memories.length, 1);
  await control("wipe", { code: await next() });
  assert.equal((await brain()).memories.length, 0);
  assert.equal((await rpc(ai, "ping")).status, 401);
  for (const table of ["boxes", "past", "tokens", "guests", "files", "pages"]) assert.equal((await entry.store.read(`SELECT count(*) AS n FROM ${table}`))[0].n, 0, table);
});

test("files go up in pieces, and AIs only read them", async () => {
  const file = async (what) => (await ask({ do: "file", file: what })).result;
  const bytes = randomBytes(PIECE + 10), { id } = await file({ begin: { name: "a.bin", type: "", size: bytes.length } });
  await file({ put: { id, number: 0, data: bytes.subarray(0, PIECE).toString("base64") } });
  assert.equal((await ask({ do: "file", file: { finish: { id } } })).status, 400);
  await file({ put: { id, number: 1, data: bytes.subarray(PIECE).toString("base64") } });
  await file({ finish: { id } });
  assert.equal((await file({ get: { id, number: 1 } })).data, bytes.subarray(PIECE).toString("base64"));
  const words = Buffer.from("Sleep: 7 hours"), { id: text } = await file({ begin: { name: "log.txt", type: "text/plain", size: words.length } });
  await file({ put: { id: text, number: 0, data: words.toString("base64") } });
  await file({ finish: { id: text } });
  const { id: image } = await file({ begin: { name: "cat.png", type: "image/png", size: 4 } });
  await file({ put: { id: image, number: 0, data: "iVBORw==" } });
  await file({ finish: { id: image } });
  assert.deepEqual((await brain()).images.map((one) => one.name), ["cat.png"]);
  const { key } = await control("letIn", { name: "Claude", mayAdd: true });
  assert.match((await use(key, "read_file", { id: text })).text, /7 hours/);
  assert.equal((await use(key, "read_file", { id: image })).result.content[1].mimeType, "image/png");
  assert.equal((await use(key, "read_file", { id })).failed, true);
  await file({ drop: { id } });
  assert.equal((await file({ list: {} })).files.length, 2);
});

test("the database alone shows no memory, title, category or key", async () => {
  await control("add", { text: "Zanzibar was wonderful", title: "Holiday in Zanzibar" });
  await control("makeShelf", { name: "Zanzibar" });
  const { key } = await control("letIn", { name: "Claude", mayAdd: true });
  await use(key, "remember", { text: "I want to see Zanzibar again" });
  await use(key, "show_brain");
  for (const name of readdirSync(folder)) if (name.startsWith(`${count - 1}.db`)) {
    const all = readFileSync(join(folder, name)).toString("latin1");
    for (const secret of ["Zanzibar", "wonderful", me.key, me.secret, key, SETUP]) assert.ok(!all.includes(secret), secret);
  }
});

test("an AI's link to the page asks for a code like any other", async () => {
  await control("add", { text: "Something" });
  const { key } = await control("letIn", { name: "Claude", mayAdd: false });
  const { text } = await use(key, "show_brain");
  assert.match(text, /https:\/\/brain\.example\/brain\n/);
  assert.doesNotMatch(text, /see\?of=|#/);
  assert.deepEqual([seeDoor().status, seeDoor().headers.get("Location")], [302, "/brain"]);
});

test("a search begins at the right note and follows its links, unless the whole brain is asked for", async () => {
  const add = async (text, linkTo = []) => (await control("add", { text, linkTo })).id;
  const boat = await add("The boat is called Heron"), engine = await add("Its engine needs a new belt", [boat]), shop = await add("The shop in Whitby sells a belt for the Heron", [engine]);
  await add("Whitby has good chips", [shop]);
  await add("Oak lasts longest", [engine]);
  const other = await add("A heron stood in the garden");
  const { key } = await control("letIn", { name: "Claude", mayAdd: false });
  const go = async (given) => JSON.parse((await use(key, "search_memory", given)).text);
  const way = await go({ query: "what is the boat Heron called" });
  assert.equal(way.startedAt.id, boat);
  // Linked directly, it is there without a word in common. Further away, only what fits is.
  assert.deepEqual(new Map(way.linked.map((one) => [one.id, [one.steps, one.through]])), new Map([[engine, [1, "The boat is called Heron"]], [shop, [2, "Its engine needs a new belt"]]]));
  assert.deepEqual(way.notLinked, [{ id: other, text: "A heron stood in the garden" }]);
  const short = await go({ query: "boat Heron", limit: 2 });
  assert.deepEqual([short.linked.length, short.moreLinked], [1, 1]);
  assert.deepEqual(await go({ query: "boat Heron", startAt: other }).then((one) => [one.startedAt.id, one.linked]), [other, []]);
  assert.equal((await use(key, "search_memory", { query: "boat", startAt: "nowhere" })).failed, true);
  assert.equal((await use(key, "search_memory", { query: "zebra" })).text, "Nothing was found.");
  assert.deepEqual((await go({ query: "boat Heron", everywhere: true })).map((one) => one.id).sort(), [boat, other, shop].sort());
  await control("sort", { id: boat, shelves: ["projects"] });
  const kept = await go({ query: "boat Heron", category: "Projects" });
  assert.deepEqual([kept.startedAt.id, kept.linked, kept.notLinked], [boat, [], []], "It stays in the category that was asked for");
  // Whoever connects is told so, whichever rule the owner chose.
  for (const freely of [false, true]) {
    await control("set", { freely });
    const { result } = await (await rpc(key, "initialize", { protocolVersion: "2025-11-25", capabilities: {} })).json();
    assert.match(result.instructions, /follows its links/);
  }
});

test("a new device gets the key from one that is signed in, and nobody else can give or read it", async () => {
  const point = (lead = 4) => Buffer.concat([Buffer.from([lead]), randomBytes(64)]).toString("base64url");
  const stranger = async (sent) => { const { status, ...answer } = await ask(sent, null); return status === 200 ? answer : status; };
  const to = point(), box = "x".repeat(200);
  assert.deepEqual(await stranger({ do: "meet", to }), squares(`${SITE}/brain#new.${to}`));
  for (const odd of [{ do: "meet", to: point(5) }, { do: "meet" }, { do: "fetch", to: "x" }]) assert.equal(await stranger(odd), 400);
  for (const sent of [{ do: "hand", to, box }, { do: "link" }]) {
    assert.deepEqual(await stranger(sent), { state: "gone" });
    assert.deepEqual(await ask(sent, { key: me.key }), { status: 200, state: "code" }, "Not without a code");
  }
  assert.deepEqual(await stranger({ do: "fetch", to }), {}, "Nothing was passed so far");
  for (const odd of [{ to: point(5), box }, { to, box: "short" }, { to, box: "<".repeat(200) }, { to }]) assert.equal((await ask({ do: "hand", ...odd })).status, 400);
  assert.equal((await ask({ do: "hand", to, box })).handed, true);
  assert.deepEqual(await stranger({ do: "fetch", to }), { box });
  assert.deepEqual(await stranger({ do: "fetch", to: point() }), {}, "Only for the device whose code was scanned");
  await entry.store.read("UPDATE handed SET at = at - 301000");
  assert.deepEqual(await stranger({ do: "fetch", to }), {}, "It ends after five minutes");
  await ask({ do: "hand", to: point(), box });
  assert.equal((await entry.store.read("SELECT count(*) AS n FROM handed"))[0].n, 1, "What is over is deleted");
});

test("the pass of an open page ends after half an hour without a word from it", async () => {
  assert.ok((await ask({ do: "look" })).pass, "Each answer has a new one");
  const old = passFor(me.secret, Date.now() - 1);
  assert.equal((await ask({ do: "look" }, { key: me.key, pass: old })).state, "code");
});

test("the page is whole and asks nobody else for anything", async () => {
  const html = page();
  assert.doesNotMatch(html, /<script src=|url\(\w+\.woff2\)/);
  assert.doesNotMatch(html.replace(/https?:\/\/(?:www\.w3\.org|github\.com|threejs\.org)[^\s"'`]*/g, ""), /(?:src|href)="https?:/);
  const reply = await brainDoor(new Request(`${SITE}/brain`), entry);
  assert.match(reply.headers.get("Content-Security-Policy"), /frame-ancestors 'none'/);
});

test("search finds what means the same", { skip: (await meaning()) === null && "The model isn't here" }, async () => {
  entry = new Entry(new Store(database), SETUP);
  await control("add", { text: "Priya cannot eat walnuts or almonds" });
  await control("add", { text: "The boiler was repaired in October" });
  const { key } = await control("letIn", { name: "Claude", mayAdd: false });
  assert.match(JSON.parse((await use(key, "search_memory", { query: "Who has a nut allergy?" })).text).startedAt.text, /Priya/);
});
