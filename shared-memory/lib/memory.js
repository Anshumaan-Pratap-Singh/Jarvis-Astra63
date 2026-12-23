import { wordsOf } from "./words.js";

const MOST_WAITING = 500;
const LONGEST = 2_000;

/** A mistake in what was sent, in words that the sender may see. */
export class Refused extends Error {}

// `source` is null for what the phone sent, and otherwise the AI that added it. The words have a table of their own, because
// Turso's two kinds of database don't share a way to search text.
const SCHEMA = [
  `CREATE TABLE IF NOT EXISTS items(id TEXT PRIMARY KEY, kind TEXT NOT NULL, text TEXT NOT NULL, size INTEGER NOT NULL, source TEXT,
    created INTEGER NOT NULL, updated INTEGER NOT NULL)`,
  "CREATE INDEX IF NOT EXISTS items_updated ON items(updated)",
  "CREATE TABLE IF NOT EXISTS words(word TEXT NOT NULL, item TEXT NOT NULL, PRIMARY KEY(word, item))",
  "CREATE INDEX IF NOT EXISTS words_item ON words(item)",
  "CREATE TABLE IF NOT EXISTS links(first TEXT NOT NULL, second TEXT NOT NULL, PRIMARY KEY(first, second))",
  "CREATE INDEX IF NOT EXISTS links_second ON links(second)",
  "CREATE TABLE IF NOT EXISTS keys(hash TEXT PRIMARY KEY, name TEXT NOT NULL, may_add INTEGER NOT NULL, used INTEGER)",
];

/**
 * The owner's memories and notes, as his phone last sent them, and what other AIs added since.
 *
 * The phone decides what is true. Each sync replaces its whole side, so whatever was forgotten there goes from here too.
 * An addition waits here until the phone has taken it, and AIs can already find it meanwhile.
 */
export class SharedMemory {
  /** @param database A client from libSQL. */
  constructor(database) {
    this.database = database;
  }

  /** Whose key this is, or null. */
  async whose(hash) {
    await this.prepared();
    const { rows: [key] } = await this.database.execute({ sql: "UPDATE keys SET used = ? WHERE hash = ? RETURNING name, may_add", args: [Date.now(), hash] });
    return key ? { name: key.name, mayAdd: key.may_add === 1 } : null;
  }

  // ---- For the phone ----

  async sync({ items, links, keys, taken }) {
    await this.whole(async (sql) => {
      const here = new Map((await sql("SELECT id, kind, text, source, created, updated FROM items")).map((item) => [item.id, item]));
      const sent = new Set(items.map((item) => item.id));
      // Rewriting only what changed keeps far below the free plan's writes.
      const changed = items.filter((item) => {
        const old = here.get(item.id);
        return !old || old.source !== null || ["kind", "text", "created", "updated"].some((part) => old[part] !== item[part]);
      });
      const gone = [...here.values()].filter((item) => (item.source === null ? !sent.has(item.id) : taken.includes(item.id) && !sent.has(item.id))).map((item) => item.id);
      await this.remove(sql, [...gone, ...changed.map((item) => item.id)]);
      await this.insert(sql, changed.map((item) => ({ ...item, source: null })));

      const waiting = new Set([...here.values()].filter((item) => item.source !== null && !sent.has(item.id) && !gone.includes(item.id)).map((item) => item.id));
      const wanted = new Set(links.filter(([one, other]) => one !== other && [one, other].every((id) => sent.has(id) || waiting.has(id))).map(pair));
      const lost = [];
      for (const { first, second } of await sql("SELECT first, second FROM links")) {
        // A link to an addition stays for as long as the addition waits.
        const stays = [first, second].some((id) => waiting.has(id)) && [first, second].every((id) => waiting.has(id) || sent.has(id));
        if (!wanted.delete(pair([first, second])) && !stays) lost.push([first, second]);
      }
      await sql("DELETE FROM links WHERE (first, second) IN (SELECT value->>0, value->>1 FROM json_each(?))", JSON.stringify(lost));
      await sql("INSERT OR IGNORE INTO links SELECT value->>0, value->>1 FROM json_each(?)", `[${[...wanted].join()}]`);

      await sql("DELETE FROM keys WHERE hash NOT IN (SELECT value FROM json_each(?))", JSON.stringify(keys.map((key) => key.hash)));
      for (const key of keys) {
        await sql("INSERT INTO keys(hash, name, may_add) VALUES(?, ?, ?) ON CONFLICT(hash) DO UPDATE SET name = excluded.name, may_add = excluded.may_add", key.hash, key.name, key.mayAdd ? 1 : 0);
      }
    });
    const added = await this.read("SELECT id, text, source, created FROM items WHERE source IS NOT NULL ORDER BY created, id LIMIT 100");
    const others = await this.linkedTo(added.map((item) => item.id));
    return {
      added: added.map((item) => ({ ...item, links: others.get(item.id).map((other) => other.id) })),
      keys: await this.read("SELECT hash, used FROM keys"),
    };
  }

  /** Leaves nothing behind, keys included. */
  async wipe() {
    await this.whole(async (sql) => {
      for (const table of ["links", "words", "items", "keys"]) await sql(`DELETE FROM ${table}`);
    });
  }

  // ---- For other AIs ----

  /** Rare words count for more, and a short memory that has them comes before a long one. */
  async search(query, limit) {
    const asked = JSON.stringify(wordsOf(query).slice(0, 20));
    const [{ all }] = await this.read("SELECT count(*) AS \"all\" FROM items");
    const seen = await this.read("SELECT word, count(*) AS times FROM words WHERE word IN (SELECT value FROM json_each(?)) GROUP BY word", asked);
    if (seen.length === 0) return [];
    const weights = JSON.stringify(seen.map(({ word, times }) => [word, Math.log(1 + all / times)]));
    return this.shown(await this.read(
      `SELECT items.* FROM json_each(?) AS asked JOIN words ON words.word = asked.value->>0
        JOIN items ON items.id = words.item GROUP BY items.id ORDER BY sum(asked.value->>1) * (1 + 1.0 / (4 + size)) DESC, updated DESC LIMIT ?`, weights, limit,
    ));
  }

  async recent(limit) {
    return this.shown(await this.read("SELECT * FROM items ORDER BY updated DESC, id LIMIT ?", limit));
  }

  async add(text, others, source) {
    if (text.length > LONGEST) throw new Refused(`Keep a memory to one idea, in ${LONGEST} characters or fewer.`);
    if (holdsSecret(text)) throw new Refused("Passwords, PINs and card numbers are never kept here.");
    return this.whole(async (sql) => {
      const [{ waiting }] = await sql("SELECT count(*) AS waiting FROM items WHERE source IS NOT NULL");
      if (waiting >= MOST_WAITING) throw new Refused("Too many additions are waiting for the owner's phone. Ask the owner to open Jarvis.");
      const [same] = await sql("SELECT id FROM items WHERE text = ? COLLATE NOCASE LIMIT 1", text);
      if (same) return { id: same.id, known: true };
      const known = (await sql("SELECT id FROM items WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(others))).map((item) => item.id);
      const missing = others.find((other) => !known.includes(other));
      if (missing) throw new Refused(`There is no memory with the id ${missing}.`);
      const id = crypto.randomUUID();
      const now = Date.now();
      await this.insert(sql, [{ id, kind: "note", text, source, created: now, updated: now }]);
      for (const other of known) await sql("INSERT OR IGNORE INTO links VALUES(?, ?)", ...[id, other].sort());
      return { id, known: false };
    });
  }

  // ---- Storage ----

  async prepared() {
    this.ready ??= this.database.batch(SCHEMA, "write").catch((error) => {
      this.ready = undefined;
      throw error;
    });
    await this.ready;
  }

  async read(sql, ...args) {
    await this.prepared();
    return plain(await this.database.execute({ sql, args }));
  }

  /** Does all of [work] or none of it. */
  async whole(work) {
    await this.prepared();
    const transaction = await this.database.transaction("write");
    try {
      const done = await work(async (sql, ...args) => plain(await transaction.execute({ sql, args })));
      await transaction.commit();
      return done;
    } finally {
      transaction.close();
    }
  }

  async insert(sql, items) {
    if (items.length === 0) return;
    const words = new Map(items.map((item) => [item.id, wordsOf(item.text)]));
    await sql(
      `INSERT INTO items(id, kind, text, size, source, created, updated)
        SELECT value->>'id', value->>'kind', value->>'text', value->>'size', value->>'source', value->>'created', value->>'updated' FROM json_each(?)`,
      JSON.stringify(items.map((item) => ({ ...item, size: words.get(item.id).length }))),
    );
    await sql("INSERT INTO words SELECT value->>0, value->>1 FROM json_each(?)", JSON.stringify([...words].flatMap(([id, all]) => all.map((word) => [word, id]))));
  }

  async remove(sql, ids) {
    if (ids.length === 0) return;
    await sql("DELETE FROM words WHERE item IN (SELECT value FROM json_each(?))", JSON.stringify(ids));
    await sql("DELETE FROM items WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(ids));
  }

  // ---- Reading ----

  /** What each of these is linked to, by id. */
  async linkedTo(ids) {
    const found = new Map(ids.map((id) => [id, []]));
    if (ids.length === 0) return found;
    const wanted = JSON.stringify(ids);
    const rows = await this.read(
      `SELECT near.one, items.id, items.text FROM (
        SELECT first AS one, second AS other FROM links WHERE first IN (SELECT value FROM json_each(?))
        UNION ALL SELECT second, first FROM links WHERE second IN (SELECT value FROM json_each(?))
      ) AS near JOIN items ON items.id = near.other ORDER BY items.created, items.id`, wanted, wanted,
    );
    for (const { one, id, text } of rows) found.get(one).push({ id, text });
    return found;
  }

  async shown(items) {
    const others = await this.linkedTo(items.map((item) => item.id));
    return items.map((item) => ({
      id: item.id, kind: item.kind, text: item.text, addedBy: item.source ?? "the owner's phone",
      updated: new Date(item.updated).toISOString().slice(0, 10), linkedTo: others.get(item.id),
    }));
  }
}

const pair = (link) => JSON.stringify([...link].sort());

/** Rows as ordinary objects, by the names of their columns. */
const plain = ({ rows, columns }) => rows.map((row) => Object.fromEntries(columns.map((column, at) => [column, row[at]])));

/** The phone checks again with stricter rules before it takes anything over. */
export function holdsSecret(text) {
  if (/\b(?:password|passcode|passphrase|pin(?: (?:code|number))?|cvv|cvc|security code|api key|secret key)\b\s*(?:is|are|=|:)/i.test(text)) return true;
  return (text.match(/\d(?:[ -]?\d){12,18}/g) ?? []).some((number) => {
    const digits = number.replace(/\D/g, "").split("").reverse().map(Number);
    return digits.reduce((sum, digit, at) => sum + (at % 2 ? (digit * 2 > 9 ? digit * 2 - 9 : digit * 2) : digit), 0) % 10 === 0;
  });
}
