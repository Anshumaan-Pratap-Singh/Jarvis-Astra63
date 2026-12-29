import { createHash } from "node:crypto";
import { deflateRawSync, inflateRawSync } from "node:zlib";
import { Refused } from "./refused.js";
import { lookedAt } from "./seen.js";

/*
 * From server 5.0 on, once the owner's phone has handed it over, the copy here is the real one. The phone and the PC are
 * clients: they send what the owner did there and take over what is here. Nothing waits for a phone any more.
 *
 * All of this works on a `Memories` (m) from memory.js and inside one of its transactions (sql).
 */

/** From so many deletions by one AI within a day on, the owner is asked first. The app and mcp.js have the same number. */
export const MANY = 5;
const DAY_MS = 86_400_000;

/** How many copies from before a change are kept, beside the one from when the phone handed everything over. */
const MOST_COPIES = 10;
const PART = 700_000;
const HAND_OVER = "handed over", DAILY = "daily", BEFORE = "before a large change";

const json = JSON.stringify;
const hex = (bytes) => Buffer.from(bytes).toString("hex");
const joined = (one, other) => json([one, other].sort());
const read = (links) => links.map((link) => JSON.parse(link));

/**
 * The hash that the app works out for the same memory, see Items.kt. The app writes JSON with Gson, which leaves out what is
 * null and writes a few more letters as codes.
 */
export function hashOfItem({ id, kind, text, created, updated, title, file, from, byJarvis }) {
  const plain = json({ id, kind, text, created, updated, title: title ?? undefined, file: file ?? undefined, from: from ?? undefined, byJarvis: byJarvis || undefined });
  return createHash("sha256").update(plain.replace(/[<>&='\u2028\u2029]/g, (letter) => `\\u${letter.charCodeAt(0).toString(16).padStart(4, "0")}`)).digest("hex").slice(0, 32);
}

const whole = (text) => text.toWellFormed();
/** A memory as it is stored here, with its hash. What an AI added says so in `from`, as in the app. */
const kept = ({ hash, source, from, ...item }) => {
  const made = { ...item, text: whole(item.text), title: item.title == null ? undefined : whole(item.title), from: from ?? source ?? undefined };
  return { ...made, hash: hash ?? hashOfItem(made) };
};

/**
 * Takes over everything as the phone has it, if both have exactly the same and nothing waits. Otherwise nothing happens, and
 * the phone tries again after its next sync.
 */
export async function handOver(m, { all, links, made, gone, layers, topics }) {
  return m.shared.whole(async (sql) => {
    if (await m.isMain(sql)) return { main: true };
    const [left] = await sql("SELECT (SELECT count(*) FROM changes) + (SELECT count(*) FROM orders) + (SELECT count(*) FROM doors) + (SELECT count(*) FROM boxes WHERE added <> 0) AS n");
    const here = new Map((await sql("SELECT id, mark FROM boxes")).map((box) => [box.id, box.mark]));
    const same = left.n === 0 && here.size === all.length && all.every(([id, hash]) => here.get(id) === m.vault.mark(hash));
    const sorted = (some) => json(some.map(([one, other]) => joined(one, other)).sort());
    if (!same || sorted(links) !== sorted(await m.page(sql, "links", []))) return { main: false };
    for (const [name, thing] of Object.entries({ made, gone, layers, topics })) await m.write(sql, name, thing);
    // What the phone was still asked for has arrived, or both wouldn't be the same.
    await sql("DELETE FROM pages WHERE name IN ('awaited', 'waiting')");
    await m.write(sql, "main", { since: Date.now() });
    await copy(sql, m, HAND_OVER);
    await m.stamp(sql);
    return { main: true };
  });
}

/**
 * Does what the owner did somewhere, in order. When two devices changed the same thing before they heard of each other, the
 * later wording counts and the other one is kept as a memory beside it. What was forgotten stays forgotten, unless [again].
 *
 * @param by Who did it, for the list of what can be put back. Without it, whoever calls has written it there already.
 * @param again Something that was forgotten may come back, as after a backup on the phone.
 * @param once Something that says the same as another memory is that memory.
 */
export async function settle(sql, m, changes, { by, again = false, once = false } = {}) {
  const drops = changes.filter((change) => change.drop).length;
  await copyFirst(sql, m, drops >= MANY);
  const marks = new Map((await sql("SELECT id, mark FROM boxes")).map((box) => [box.id, box.mark]));
  const open = new Map((await itemsIn(sql, m, changes.map((change) => change.put?.id ?? change.drop).filter(Boolean))).map((item) => [item.id, item]));
  const gone = new Set(await m.page(sql, "gone", [])), links = new Set((await m.page(sql, "links", [])).map(([one, other]) => joined(one, other)));
  const made = new Set((await m.page(sql, "made", [])).map(([one, other]) => joined(one, other)));
  const before = { gone: gone.size, links: [...links] };
  const says = new Map(), called = new Map(), put = new Map(), lost = new Map();
  if (once) {
    const { shelves, beside } = await m.everything(sql);
    for (const { ids, same } of [...shelves, beside]) ids.forEach((id, at) => { if (id !== null) says.set(same[at], id); });
  }
  const item = async (id) => {
    if (!open.has(id) && marks.has(id)) open.set(id, (await itemsIn(sql, m, [id]))[0]);
    return open.get(id);
  };
  const sameAs = (id, { hash, was }) => (hash != null && marks.get(id) === m.vault.mark(hash)) || (was != null && createHash("sha256").update(open.get(id).text).digest("hex") === was);
  const place = (sent) => {
    const next = kept(sent);
    put.set(next.id, next);
    open.set(next.id, next);
    marks.set(next.id, m.vault.mark(next.hash));
    says.set(m.vault.mark(next.text.toLowerCase()), next.id);
    gone.delete(next.id);
    lost.delete(next.id);
  };
  const away = (id) => {
    if (!lost.has(id)) lost.set(id, open.get(id));
    for (const map of [put, open, marks]) map.delete(id);
    gone.add(id);
  };
  for (const { put: sent, drop, link, unlink, made: byJarvis, base, was } of changes) {
    if (drop) {
      const old = open.get(drop);
      if (!old || !marks.has(drop)) gone.add(drop);
      else if (old.kind === "fact" || sameAs(drop, { hash: base, was })) away(drop);
    } else if (sent) {
      const old = open.get(sent.id);
      let next = kept(sent);
      if (!old) {
        if (gone.has(sent.id) && (base == null ? !again : sent.kind === "fact")) continue;
      } else {
        if (marks.get(sent.id) === m.vault.mark(next.hash) || old.kind !== sent.kind) continue;
        if (!sameAs(sent.id, { hash: base, was })) {
          const later = sent.updated > old.updated;
          if (old.kind !== "fact" && old.text !== next.text) {
            const other = later ? old : next, beside = { ...other, id: idFrom(`${other.id} ${hashOfItem(other)}`), hash: undefined };
            if (!marks.has(beside.id) && !gone.has(beside.id)) {
              place(beside);
              links.add(joined(sent.id, beside.id));
              made.add(joined(sent.id, beside.id));
            }
          }
          if (!later) continue;
        }
        // A device whose clock is slow. Others only take over what is newer than theirs.
        if (next.updated <= old.updated) next = kept({ ...sent, hash: undefined, updated: old.updated + 1 });
      }
      const twin = once && says.get(m.vault.mark(next.text.toLowerCase())), other = twin && twin !== sent.id && marks.has(twin) && (await item(twin));
      if (other && other.kind === next.kind && (next.kind === "fact" || other.text === next.text)) {
        called.set(sent.id, twin);
        if (old) away(sent.id);
        gone.add(sent.id);
      } else place(next);
    } else {
      const [one, other] = (link ?? unlink).map((id) => called.get(id) ?? id);
      if (one === other || !marks.has(one) || !marks.has(other)) continue;
      const both = joined(one, other);
      if (unlink) {
        links.delete(both);
        made.delete(both);
      } else if (!links.has(both)) {
        links.add(both);
        if (byJarvis) made.add(both);
      }
    }
  }

  const forgotten = [...lost.keys()], touched = [...new Set([...forgotten, ...put.keys()])];
  if (by && forgotten.length) await recallAll(sql, m, [...lost.values()], by, before.links);
  await m.withdraw(sql, (await m.requests(sql)).filter((one) => touched.includes(one.item)).map((one) => one.id), false);
  await m.remove(sql, touched);
  await m.insert(sql, [...put.values()], 0);
  const stays = (link) => JSON.parse(link).every((id) => marks.has(id));
  await m.write(sql, "links", read([...links].filter(stays).sort()));
  await m.write(sql, "made", read([...made].filter((link) => links.has(link) && stays(link)).sort()));
  if (forgotten.length || gone.size !== before.gone) await m.write(sql, "gone", [...gone].sort());
  if (forgotten.length) {
    await sql("DELETE FROM pictures WHERE id IN (SELECT value FROM json_each(?))", json(forgotten));
    await sql("DELETE FROM past WHERE what = 'changed' AND item IN (SELECT value FROM json_each(?))", json(forgotten));
    const layers = await m.page(sql, "layers", null);
    if (layers) await m.write(sql, "layers", without(layers, new Set(forgotten)));
  }
  await sql("DELETE FROM past WHERE at < ?", Date.now() - 30 * DAY_MS);
  await m.stamp(sql);
}

/** Always the same id for the same words, so that nothing is kept twice. */
function idFrom(text) {
  const plain = createHash("sha256").update(text).digest("hex");
  return [plain.slice(0, 8), plain.slice(8, 12), plain.slice(12, 16), plain.slice(16, 20), plain.slice(20, 32)].join("-");
}

const without = (layers, ids) => ({
  ...layers, shelves: layers.shelves.map((shelf) => ({ ...shelf, members: shelf.members.filter((id) => !ids.has(id)) })),
  undecided: Object.fromEntries(Object.entries(layers.undecided ?? {}).filter(([id]) => !ids.has(id))), settled: (layers.settled ?? []).filter((id) => !ids.has(id)),
});

async function itemsIn(sql, m, ids) {
  if (!ids.length) return [];
  return (await sql("SELECT id, item FROM boxes WHERE id IN (SELECT value FROM json_each(?))", json([...new Set(ids)]))).map(({ id, item }) => ({ ...m.vault.open(`item ${id}`, item), id }));
}

/** Keeps what these were, all at once. */
async function recallAll(sql, m, items, by, links) {
  const beside = links.map((link) => JSON.parse(link)), shelves = (await m.page(sql, "layers", null))?.shelves ?? [], now = Date.now();
  const rows = items.map(({ hash, ...item }) => {
    const id = crypto.randomUUID();
    const thing = { by, item, links: beside.filter((link) => link.includes(item.id)).map(([one, other]) => (one === item.id ? other : one)), shelves: shelves.filter((shelf) => shelf.members.includes(item.id)).map((shelf) => shelf.id) };
    return [id, item.id, now, hex(m.vault.close(`past ${id}`, thing))];
  });
  await sql("INSERT INTO past SELECT value->>0, value->>1, 'deleted', value->>2, unhex(value->>3) FROM json_each(?)", json(rows));
}

// ---- What AIs do ----

/** Whether this many more deletions by [source] have to wait for the owner. */
export async function tooMany(sql, m, source, more) {
  const now = Date.now(), before = (await m.page(sql, "removed", [])).filter((one) => now - one.at < DAY_MS && now >= one.at);
  if (before.filter((one) => one.source === source).length + more >= MANY) return true;
  await m.write(sql, "removed", [...before, ...Array.from({ length: more }, () => ({ source, at: now }))]);
  return false;
}

/** What the phone tells the owner when it is next open. Only numbers, so that nothing is left of what was forgotten. */
export async function tell(sql, m, source, { changed = 0, forgotten = 0, sorted = 0, arranged = 0 }) {
  await m.write(sql, "done", [...(await m.page(sql, "done", [])), { source, changed, forgotten, sorted, arranged }].slice(-100));
}

// ---- Categories ----

const keyOf = (name) => name.toLowerCase().replaceAll("’", "'").replace(/[^\p{L}\p{N}' ]+/gu, " ").replace(/\s+/g, " ").trim();
const FIELDS = ["name", "parent", "kind", "byJarvis", "goal", "step", "due"];

/**
 * What the phone did to the categories since it last had the same as this server ([was]), done to what is here now.
 *
 * What stands in `undecided` and `settled` is worked out by the phone alone.
 */
export function merged(now, was, here, exists) {
  const shelves = here.shelves.map((shelf) => ({ ...shelf, members: [...shelf.members] }));
  const find = (id) => shelves.find((shelf) => shelf.id === id);
  const before = new Map(was.shelves.map((shelf) => [shelf.id, shelf])), mine = new Map(now.shelves.map((shelf) => [shelf.id, shelf]));
  // One with the same name may have been made on both sides, and then it is the same one.
  const called = new Map(), known = (id) => (id == null ? null : called.get(id) ?? id);
  for (const shelf of now.shelves) {
    const old = before.get(shelf.id);
    let one = find(shelf.id);
    if (!one) {
      // It was removed here since.
      if (old) continue;
      const parent = known(shelf.parent);
      if (parent !== null && !find(parent)) continue;
      one = shelves.find((other) => (other.parent ?? null) === parent && keyOf(other.name) === keyOf(shelf.name));
      if (one) called.set(shelf.id, one.id);
      else shelves.push(one = { ...shelf, parent, members: [] });
    } else if (old) for (const field of FIELDS) {
      if ((shelf[field] ?? null) === (old[field] ?? null)) continue;
      if (field === "parent" && !fits(shelves, one, known(shelf.parent))) continue;
      one[field] = field === "parent" ? known(shelf.parent) : shelf[field];
    }
    const had = new Set(old?.members ?? []), has = new Set(shelf.members);
    one.members = [...new Set([...one.members.filter((id) => has.has(id) || !had.has(id)), ...shelf.members.filter((id) => !had.has(id))])];
  }
  const removed = new Set([...before.keys()].filter((id) => !mine.has(id)));
  // Whatever is inside one that was removed goes with it, except what was put there on the other side.
  let left = shelves.filter((shelf) => !removed.has(shelf.id));
  for (let deep = 0; deep < 3; deep++) left = left.map((shelf) => (shelf.parent != null && !left.some((one) => one.id === shelf.parent) ? { ...shelf, parent: null } : shelf));
  const order = new Map(now.shelves.map((shelf, at) => [known(shelf.id), at]));
  const moved = json(now.shelves.map((shelf) => shelf.id).filter((id) => before.has(id))) !== json(was.shelves.map((shelf) => shelf.id).filter((id) => mine.has(id)));
  if (moved) left.sort((one, other) => (order.get(one.id) ?? Infinity) - (order.get(other.id) ?? Infinity) || 0);
  const on = new Set(left.flatMap((shelf) => shelf.members));
  return {
    shelves: left.map((shelf) => ({ ...shelf, members: shelf.members.filter(exists).sort() })),
    undecided: Object.fromEntries(Object.entries(now.undecided ?? {}).filter(([id]) => exists(id))), settled: (now.settled ?? []).filter((id) => exists(id) && !on.has(id)),
  };
}

/** Whether [shelf] may go inside [parent] without going deeper than a subtopic or inside itself. */
function fits(shelves, shelf, parent) {
  if (parent === null) return true;
  const height = (one) => 1 + Math.max(0, ...shelves.filter((other) => other.parent === one.id).map(height));
  let deep = 0;
  for (let at = shelves.find((one) => one.id === parent); at; at = shelves.find((one) => one.id === at.parent)) if (at.id === shelf.id || ++deep > 3) return false;
  return deep > 0 && deep + height(shelf) <= 3;
}

export async function arrangeAsOnPhone(m, { now, was }) {
  return m.shared.whole(async (sql) => {
    await copyFirst(sql, m);
    const here = await m.page(sql, "layers", { shelves: [] }), ids = new Set((await sql("SELECT id FROM boxes")).map((box) => box.id));
    if (await m.write(sql, "layers", merged(now, was, here, (id) => ids.has(id)))) await m.stamp(sql);
    return {};
  });
}

// ---- Pictures ----

/** Which of these pictures nothing is about any more. The phone may not have all of them, so that it lacks one says nothing. */
export async function withoutMemory(sql, m, ids) {
  if (!ids.length) return [];
  const wanted = new Set((await sql("SELECT id, item FROM boxes")).flatMap(({ id, item }) => lookedAt({ ...m.vault.open(`item ${id}`, item), id })));
  return ids.filter((id) => !wanted.has(id));
}

// ---- Copies, so that nothing can be lost by one mistake ----

/** Before the first change of a day, and before a large one, everything is kept as it was. */
export async function copyFirst(sql, m, large = false) {
  const [last] = await sql("SELECT max(at) AS at FROM copies");
  const age = Date.now() - (last?.at ?? 0);
  if (age > DAY_MS) await copy(sql, m, DAILY);
  else if (large && age > 600_000) await copy(sql, m, BEFORE);
}

async function copy(sql, m, why) {
  const items = (await sql("SELECT id, item FROM boxes ORDER BY id")).map(({ id, item }) => ({ ...m.vault.open(`item ${id}`, item), id }));
  const thing = { items, links: await m.page(sql, "links", []), made: await m.page(sql, "made", []), layers: await m.page(sql, "layers", null) };
  const [last] = await sql("SELECT max(at) AS at FROM copies"), at = Math.max(Date.now(), (last?.at ?? 0) + 1), bytes = deflateRawSync(Buffer.from(json(thing)));
  for (let part = 0; part * PART < bytes.length; part++) {
    await sql("INSERT INTO copies VALUES(?, ?, ?, ?, unhex(?))", at, part, items.length, why, hex(m.vault.closeBytes(`copy ${at} ${part}`, bytes.subarray(part * PART, (part + 1) * PART))));
  }
  await sql("DELETE FROM copies WHERE why <> ? AND at NOT IN (SELECT DISTINCT at FROM copies WHERE why <> ? ORDER BY at DESC LIMIT ?)", HAND_OVER, HAND_OVER, MOST_COPIES);
}

export const copies = (sql) => sql("SELECT at, max(count) AS memories, max(why) AS why FROM copies GROUP BY at ORDER BY at DESC");

/** Leaves only what there is now, for an owner who wants the rest gone for good. */
export async function forgetCopies(sql, m) {
  await sql("DELETE FROM copies");
  await copy(sql, m, DAILY);
}

export async function fromCopy(sql, m, at) {
  const rows = await sql("SELECT part, box FROM copies WHERE at = ? ORDER BY part", at);
  if (!rows.length) throw new Refused("That copy isn’t there any more.");
  return JSON.parse(inflateRawSync(Buffer.concat(rows.map(({ part, box }) => m.vault.openBytes(`copy ${at} ${part}`, box)))));
}

/**
 * Brings back what is missing. What is here now stays as it is, whatever the backup says.
 *
 * @param ids What an earlier part of the same backup brought back, as `[its id there, its id here]`.
 */
export async function bringBack(sql, m, { items = [], links = [], made = [], shelves = [], ids = [] }) {
  await copyFirst(sql, m, true);
  const here = new Set((await sql("SELECT id FROM boxes")).map((box) => box.id)), says = new Map();
  const all = await m.everything(sql);
  for (const { ids: some, same } of [...all.shelves, all.beside]) some.forEach((id, at) => { if (id !== null) says.set(same[at], id); });
  const called = new Map(ids), fresh = [];
  for (const { hash, ...item } of items) {
    if (here.has(item.id)) continue;
    const mark = m.vault.mark(whole(item.text).toLowerCase()), same = says.get(mark);
    // Something that says the same is it, but only what was missing gets its links and places back.
    if (same) continue;
    fresh.push(kept(item));
    here.add(item.id);
    says.set(mark, item.id);
    called.set(item.id, item.id);
  }
  if (fresh.length) {
    await m.insert(sql, fresh, 0);
    const back = new Set(fresh.map((item) => item.id));
    await m.write(sql, "gone", (await m.page(sql, "gone", [])).filter((id) => !back.has(id)));
  }
  const wanted = links.filter((link) => link.some((id) => called.has(id)) && link.every((id) => here.has(id)) && link[0] !== link[1]);
  if (wanted.length) {
    await m.write(sql, "links", read([...new Set([...(await m.page(sql, "links", [])), ...wanted].map(([one, other]) => joined(one, other)))].sort()));
    const byJarvis = new Set(made.map(([one, other]) => joined(one, other)));
    await m.write(sql, "made", read([...new Set([...(await m.page(sql, "made", [])), ...wanted.filter(([one, other]) => byJarvis.has(joined(one, other)))].map(([one, other]) => joined(one, other)))].sort()));
  }
  if (shelves.length && called.size) {
    const layers = await m.page(sql, "layers", { shelves: [] }), now = { ...layers, shelves: layers.shelves.map((shelf) => ({ ...shelf, members: [...shelf.members] })) }, as = new Map();
    // The ones above come first, whatever the order was.
    const deep = (shelf, all = shelves) => (shelf.parent == null ? 0 : 1 + deep(all.find((one) => one.id === shelf.parent) ?? {}));
    for (const shelf of [...shelves].sort((one, other) => deep(one) - deep(other))) {
      const members = shelf.members.filter((id) => called.has(id) && here.has(id)), parent = shelf.parent == null ? null : as.get(shelf.parent);
      if (parent === undefined) continue;
      let one = now.shelves.find((other) => other.id === shelf.id) ?? now.shelves.find((other) => (other.parent ?? null) === parent && keyOf(other.name) === keyOf(shelf.name));
      if (!one) now.shelves.push(one = { ...shelf, parent, members: [] });
      as.set(shelf.id, one.id);
      one.members = [...new Set([...one.members, ...members])].sort();
    }
    await m.write(sql, "layers", now);
  }
  await m.stamp(sql);
  return { ids: [...called], back: fresh.length };
}
