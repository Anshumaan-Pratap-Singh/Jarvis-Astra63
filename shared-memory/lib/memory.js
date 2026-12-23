import { closeness, meaning, MODEL, partsOf } from "./meaning.js";
import { wordsOf } from "./words.js";

const MOST_WAITING = 500;

/** How much of a long note comes with a search. The rest is read with its id. */
const SHOWN = 900;

/** How much a match in words adds to closeness in meaning. Chosen on the exams in core/src/test. */
const WORDS_COUNT = 0.12;

/** Less close than this has nothing to do with the question, unless it shares its words. */
const CLOSE = 0.45;
const PLACING_MS = 8_000;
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
  "CREATE TABLE IF NOT EXISTS places(item TEXT NOT NULL, part INTEGER NOT NULL, model TEXT NOT NULL, text TEXT NOT NULL, place BLOB NOT NULL, PRIMARY KEY(item, part))",
  "CREATE TABLE IF NOT EXISTS topics(id TEXT PRIMARY KEY, name TEXT NOT NULL, summary TEXT NOT NULL)",
  "CREATE TABLE IF NOT EXISTS members(topic TEXT NOT NULL, item TEXT NOT NULL, PRIMARY KEY(topic, item))",
  "CREATE TABLE IF NOT EXISTS keys(hash TEXT PRIMARY KEY, name TEXT NOT NULL, may_add INTEGER NOT NULL, used INTEGER)",
];

/** Added to `items` since the first release, whose database is still in use. */
const LATER = ["hash TEXT", "title TEXT", "file TEXT"];

/**
 * The owner's memories and notes, as his phone last sent them, and what other AIs added since.
 *
 * The phone decides what is true. Each sync replaces its whole side, so whatever was forgotten there goes from here too.
 * An addition waits here until the phone has taken it, and AIs can already find it meanwhile.
 */
export class SharedMemory {
  /**
   * @param database A client from libSQL.
   * @param model Search by meaning, or null where it isn't available.
   */
  constructor(database, model = meaning) {
    this.database = database;
    this.model = model;
  }

  /** Whose key this is, or null. */
  async whose(hash) {
    await this.prepared();
    const { rows: [key] } = await this.database.execute({ sql: "UPDATE keys SET used = ? WHERE hash = ? RETURNING name, may_add", args: [Date.now(), hash] });
    return key ? { name: key.name, mayAdd: key.may_add === 1 } : null;
  }

  // ---- For the phone ----

  /** For phones before 0.4.7, which send everything each time. */
  async sync({ items, links, keys, taken }) {
    await this.whole(async (sql) => {
      const here = new Map((await sql("SELECT id, kind, text, source, created, updated FROM items")).map((item) => [item.id, item]));
      // Rewriting only what changed keeps far below the free plan's writes.
      const changed = items.filter((item) => {
        const old = here.get(item.id);
        return !old || old.source !== null || ["kind", "text", "created", "updated"].some((part) => old[part] !== item[part]);
      });
      const sent = new Set(items.map((item) => item.id));
      const gone = lost(here, sent, taken);
      await this.remove(sql, [...gone, ...changed.map((item) => item.id)]);
      await this.insert(sql, changed.map((item) => ({ ...item, source: null })));
      await this.arrange(sql, sent, waitingIn(here, sent, gone), links, keys);
    });
    return this.news();
  }

  /**
   * What there is on the phone, without the words: `all` holds an id and a hash for each item. Whatever isn't in it is
   * forgotten at once. The reply names what the phone must send with [take], because it is new or has changed.
   */
  async compare({ all, links, keys, topics, taken }) {
    let missing;
    await this.whole(async (sql) => {
      const here = new Map((await sql("SELECT id, hash, source FROM items")).map((item) => [item.id, item]));
      const sent = new Map(all);
      const gone = lost(here, sent, taken);
      // An old text must not stay readable while the new one is on its way.
      missing = all.filter(([id, hash]) => here.get(id)?.hash !== hash || here.get(id).source !== null).map(([id]) => id);
      const waiting = waitingIn(here, sent, gone);
      await this.remove(sql, [...gone, ...missing.filter((id) => here.has(id))]);
      await this.arrange(sql, sent, waiting, links, keys);
      const old = await sql("SELECT id, name, summary, (SELECT json_group_array(item) FROM (SELECT item FROM members WHERE topic = topics.id ORDER BY item)) AS members FROM topics");
      const known = topics.map((topic) => JSON.stringify([topic.id, topic.name, topic.summary, [...topic.members].sort()]));
      if (JSON.stringify(old.map((topic) => JSON.stringify([topic.id, topic.name, topic.summary, JSON.parse(topic.members)])).sort()) !== JSON.stringify([...known].sort())) {
        await sql("DELETE FROM members");
        await sql("DELETE FROM topics");
        await sql("INSERT INTO topics SELECT value->>'id', value->>'name', value->>'summary' FROM json_each(?)", JSON.stringify(topics));
        await sql("INSERT OR IGNORE INTO members SELECT value->>0, value->>1 FROM json_each(?)", JSON.stringify(topics.flatMap((topic) => topic.members.map((item) => [topic.id, item]))));
      }
    });
    return { missing, ...(await this.news()) };
  }

  /** The words of what [compare] asked for, in as many goes as the phone needs. */
  async take(items) {
    await this.whole(async (sql) => {
      await this.remove(sql, items.map((item) => item.id));
      await this.insert(sql, items.map((item) => ({ ...item, source: null })));
    });
    return {};
  }

  /** Works out where new texts lie in meaning, for a while. The phone calls this until nothing is left. */
  async placeAll(ms = PLACING_MS) {
    const model = await this.model();
    if (!model) return { left: 0 };
    const until = Date.now() + ms;
    await this.read("DELETE FROM places WHERE model <> ?", MODEL);
    while (true) {
      const waiting = await this.read("SELECT id, text, title, hash FROM items WHERE id NOT IN (SELECT item FROM places) ORDER BY size LIMIT 24");
      for (const item of waiting) {
        await this.place(model, item);
        if (Date.now() > until) return { left: (await this.read("SELECT count(*) AS left FROM items WHERE id NOT IN (SELECT item FROM places)"))[0].left };
      }
      if (waiting.length < 24) return { left: 0 };
    }
  }

  async place(model, item) {
    // Something without a word in it still needs a place, or it would wait for one for ever.
    const parts = partsOf(item.text).length ? partsOf(item.text) : [item.title ?? "-"];
    const places = [];
    for (const part of parts) places.push(await model.place(item.title ? `${item.title}: ${part}` : part));
    await this.whole(async (sql) => {
      // It may have changed or gone meanwhile.
      const [now] = await sql("SELECT text FROM items WHERE id = ?", item.id);
      if (now?.text !== item.text) return;
      await sql("INSERT OR REPLACE INTO places SELECT ?, key, ?, value->>0, unhex(value->>1) FROM json_each(?)", item.id, MODEL, JSON.stringify(places.map((place, part) => [parts[part], Buffer.from(place.buffer).toString("hex")])));
    });
  }

  /** The links and keys as the phone has them. */
  async arrange(sql, sent, waiting, links, keys) {
    const wanted = new Set(links.filter(([one, other]) => one !== other && [one, other].every((id) => sent.has(id) || waiting.has(id))).map(pair));
    const cut = [];
    for (const { first, second } of await sql("SELECT first, second FROM links")) {
      // A link to an addition stays for as long as the addition waits.
      const stays = [first, second].some((id) => waiting.has(id)) && [first, second].every((id) => waiting.has(id) || sent.has(id));
      if (!wanted.delete(pair([first, second])) && !stays) cut.push([first, second]);
    }
    if (cut.length) await sql("DELETE FROM links WHERE (first, second) IN (SELECT value->>0, value->>1 FROM json_each(?))", JSON.stringify(cut));
    if (wanted.size) await sql("INSERT OR IGNORE INTO links SELECT value->>0, value->>1 FROM json_each(?)", `[${[...wanted].join()}]`);
    await sql("DELETE FROM keys WHERE hash NOT IN (SELECT value FROM json_each(?))", JSON.stringify(keys.map((key) => key.hash)));
    for (const key of keys) {
      await sql(`INSERT INTO keys(hash, name, may_add) VALUES(?, ?, ?) ON CONFLICT(hash) DO UPDATE SET name = excluded.name, may_add = excluded.may_add
        WHERE name <> excluded.name OR may_add <> excluded.may_add`, key.hash, key.name, key.mayAdd ? 1 : 0);
    }
  }

  /** What other AIs added that the phone hasn't taken yet, and when each was last here. Cheap enough to ask every few seconds. */
  async news() {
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
      for (const table of ["links", "words", "places", "members", "topics", "items", "keys"]) await sql(`DELETE FROM ${table}`);
    });
  }

  // ---- For other AIs ----

  /** The closest in meaning, with something extra for the same words. Rare words count for more. */
  async search(query, limit) {
    const byWord = await this.matching(query);
    const close = new Map();
    const parts = new Map();
    const model = await this.model();
    if (model) {
      const asked = await model.ask(query);
      for (const { item, part, place } of await this.read("SELECT item, part, place FROM places WHERE model = ?", MODEL)) {
        const near = closeness(asked, new Int8Array(place));
        if (near > (close.get(item) ?? CLOSE)) {
          close.set(item, near);
          parts.set(item, part);
        }
      }
    }
    const score = (id) => (close.get(id) ?? CLOSE) + WORDS_COUNT * (byWord.get(id) ?? 0);
    const best = [...new Set([...close.keys(), ...byWord.keys()])].sort((one, other) => score(other) - score(one)).slice(0, limit);
    const items = new Map((await this.read("SELECT * FROM items WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(best))).map((item) => [item.id, item]));
    const texts = new Map((await this.read(
      "SELECT places.item, places.text FROM json_each(?) JOIN places ON places.item = value->>0 AND places.part = value->>1", JSON.stringify(best.filter((id) => parts.has(id)).map((id) => [id, parts.get(id)])),
    )).map((row) => [row.item, row.text]));
    return this.shown(best.map((id) => items.get(id)).filter(Boolean), texts);
  }

  /** From 0 to 1 for each item: how much of what was asked is in it, word for word. */
  async matching(query) {
    const words = wordsOf(query).slice(0, 20);
    const asked = JSON.stringify(words);
    const [{ all }] = await this.read("SELECT count(*) AS \"all\" FROM items");
    const seen = new Map((await this.read("SELECT word, count(*) AS times FROM words WHERE word IN (SELECT value FROM json_each(?)) GROUP BY word", asked)).map((row) => [row.word, row.times]));
    if (seen.size === 0) return new Map();
    const weight = (word) => Math.log(1 + all / (seen.get(word) ?? 0.5));
    const whole = words.reduce((sum, word) => sum + weight(word), 0);
    const rows = await this.read(
      `SELECT words.item, sum(asked.value->>1) AS score FROM json_each(?) AS asked JOIN words ON words.word = asked.value->>0
        GROUP BY words.item ORDER BY score DESC LIMIT 200`, JSON.stringify([...seen.keys()].map((word) => [word, weight(word)])),
    );
    return new Map(rows.map((row) => [row.item, row.score / whole]));
  }

  /** What Jarvis has grouped, with his own short summary of each. */
  async topics() {
    return this.read("SELECT id, name, summary, (SELECT count(*) FROM members JOIN items ON items.id = item WHERE topic = topics.id) AS memories FROM topics ORDER BY memories DESC, name");
  }

  /** Everything in a topic, in full, with its links. Null when there is no such topic. */
  async topic(asked) {
    const topics = await this.topics();
    const words = wordsOf(asked);
    const topic = topics.find((one) => one.id === asked) ?? topics.find((one) => one.name.toLowerCase() === asked.trim().toLowerCase()) ??
      topics.map((one) => [one, wordsOf(one.name).filter((word) => words.includes(word)).length]).filter(([, shared]) => shared).sort((one, other) => other[1] - one[1])[0]?.[0];
    if (!topic) return null;
    const items = await this.read("SELECT items.* FROM members JOIN items ON items.id = item WHERE topic = ? ORDER BY created, items.id", topic.id);
    return { name: topic.name, summaryByJarvis: topic.summary, memories: await this.shown(items, new Map(), 4_000) };
  }

  /** One memory or note in full, a stretch at a time. Null when it isn't here. */
  async one(id, from) {
    const [item] = await this.read("SELECT * FROM items WHERE id = ?", id);
    if (!item) return null;
    const [shown] = await this.shown([{ ...item, text: item.text.slice(from) }], new Map(), 20_000);
    return { ...shown, goesOnAt: item.text.length > from + 20_000 ? from + 20_000 : undefined };
  }

  async recent(limit) {
    return this.shown(await this.read("SELECT * FROM items ORDER BY updated DESC, id LIMIT ?", limit));
  }

  async add(text, others, source) {
    if (text.length > LONGEST) throw new Refused(`Keep a memory to one idea, in ${LONGEST} characters or fewer.`);
    if (holdsSecret(text)) throw new Refused("Passwords, PINs and card numbers are never kept here.");
    const done = await this.whole(async (sql) => {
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
    const model = done.known ? null : await this.model();
    if (model) await this.place(model, { id: done.id, text });
    return done;
  }

  // ---- Storage ----

  async prepared() {
    this.ready ??= this.prepare().catch((error) => {
      this.ready = undefined;
      throw error;
    });
    await this.ready;
  }

  async prepare() {
    await this.database.batch(SCHEMA, "write");
    const here = (await this.database.execute("SELECT * FROM items LIMIT 0")).columns;
    for (const column of LATER.filter((one) => !here.includes(one.split(" ")[0]))) {
      // Two instances may start at the same moment, and then the other one has added it.
      await this.database.execute(`ALTER TABLE items ADD COLUMN ${column}`).catch((error) => {
        if (!/duplicate column/i.test(error.message)) throw error;
      });
    }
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
    const words = new Map(items.map((item) => [item.id, wordsOf(`${item.title ?? ""} ${item.text}`)]));
    await sql(
      `INSERT INTO items(id, kind, text, size, source, created, updated, hash, title, file)
        SELECT value->>'id', value->>'kind', value->>'text', value->>'size', value->>'source', value->>'created', value->>'updated', value->>'hash', value->>'title', value->>'file' FROM json_each(?)`,
      JSON.stringify(items.map((item) => ({ ...item, size: words.get(item.id).length }))),
    );
    await sql("INSERT INTO words SELECT value->>0, value->>1 FROM json_each(?)", JSON.stringify([...words].flatMap(([id, all]) => all.map((word) => [word, id]))));
  }

  async remove(sql, ids) {
    if (ids.length === 0) return;
    await sql("DELETE FROM words WHERE item IN (SELECT value FROM json_each(?))", JSON.stringify(ids));
    await sql("DELETE FROM places WHERE item IN (SELECT value FROM json_each(?))", JSON.stringify(ids));
    await sql("DELETE FROM items WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(ids));
  }

  // ---- Reading ----

  /** What each of these is linked to, by id. */
  async linkedTo(ids) {
    const found = new Map(ids.map((id) => [id, []]));
    if (ids.length === 0) return found;
    const wanted = JSON.stringify(ids);
    const rows = await this.read(
      `SELECT near.one, items.id, items.title, substr(items.text, 1, 201) AS text FROM (
        SELECT first AS one, second AS other FROM links WHERE first IN (SELECT value FROM json_each(?))
        UNION ALL SELECT second, first FROM links WHERE second IN (SELECT value FROM json_each(?))
      ) AS near JOIN items ON items.id = near.other ORDER BY items.created, items.id`, wanted, wanted,
    );
    for (const { one, id, title, text } of rows) found.get(one).push({ id, text: title ?? (text.length > 200 ? `${text.slice(0, 200)}…` : text) });
    return found;
  }

  /** @param parts For a long text, the part to show instead of its beginning. */
  async shown(items, parts = new Map(), most = SHOWN) {
    const others = await this.linkedTo(items.map((item) => item.id));
    return items.map((item) => {
      const long = item.text.length > most;
      return {
        id: item.id, kind: item.kind, title: item.title ?? undefined, from: item.file ? `a file (${item.file.toLowerCase()})` : undefined,
        text: long ? parts.get(item.id) ?? item.text.slice(0, most) : item.text, onlyPart: long || undefined, addedBy: item.source ?? "the owner's phone",
        updated: new Date(item.updated).toISOString().slice(0, 10), linkedTo: others.get(item.id),
      };
    });
  }
}

/** What the phone no longer has. An addition only goes once the phone says that it has dealt with it. */
const lost = (here, sent, taken) => [...here.values()].filter((item) => !sent.has(item.id) && (item.source === null || taken.includes(item.id))).map((item) => item.id);

/** Additions that the phone hasn't seen. */
const waitingIn = (here, sent, gone) => new Set([...here.values()].filter((item) => item.source !== null && !sent.has(item.id) && !gone.includes(item.id)).map((item) => item.id));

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
