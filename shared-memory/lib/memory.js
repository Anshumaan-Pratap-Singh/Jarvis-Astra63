import { closeness, meaning, MODEL, partsOf } from "./meaning.js";
import { lockOf, Vault } from "./vault.js";
import { wordsOf } from "./words.js";

const MOST_WAITING = 500;

/** How much of a long note comes with a search. The rest is read with its id. */
const SHOWN = 900;

/** How much a match in words adds to closeness in meaning. Chosen on the exams in core/src/test. */
const WORDS_COUNT = 0.06;

/** Less close than this has nothing to do with the question, unless it shares its words. It is low, because an AI can tell for itself what helps. */
const CLOSE = 0.62;

const PLACING_MS = 8_000;
const LONGEST = 2_000;

/** A mistake in what was sent, in words that the sender may see. */
export class Refused extends Error {}

// Only ids, times of use and the names of the guests can be read here. Everything else is locked, see vault.js.
// `added` is 1 for what another AI added and the phone hasn't taken yet.
const SCHEMA = [
  `CREATE TABLE IF NOT EXISTS boxes(id TEXT PRIMARY KEY, mark TEXT, added INTEGER NOT NULL, item BLOB NOT NULL, finding BLOB NOT NULL, places BLOB, model TEXT)`,
  "CREATE TABLE IF NOT EXISTS pages(name TEXT PRIMARY KEY, box BLOB NOT NULL)",
  "CREATE TABLE IF NOT EXISTS keys(hash TEXT PRIMARY KEY, name TEXT NOT NULL, may_add INTEGER NOT NULL, used INTEGER)",
];

/** Added to `keys` since the first release: what its vault key goes behind, and that key once it is there. */
const LATER = ["lock BLOB", "vault BLOB"];

/** Until version 3 everything was readable, in these tables. */
const READABLE = ["items", "words", "links", "places", "members", "topics"];

/** The owner's database, which nobody can read without a key. */
export class SharedMemory {
  /**
   * @param database A client from libSQL.
   * @param model Search by meaning, or null where it isn't available.
   */
  constructor(database, model = meaning) {
    this.database = database;
    this.model = model;
  }

  /** Opens it with the phone's key. The first time, whatever was readable is locked or deleted. */
  async forPhone(key) {
    const memories = new Memories(this, Vault.ofPhone(key));
    await this.prepared();
    // Once for each time that the server wakes up is enough.
    if (this.checked !== memories.vault.mark("phone")) await memories.lockUp();
    this.checked = memories.vault.mark("phone");
    await this.letIn(memories.vault);
    return memories;
  }

  /** Whose key this is, or null. `memories` is null until the phone has been here since the key was first used. */
  async forGuest(key, hash) {
    const [guest] = await this.read("UPDATE keys SET used = ? WHERE hash = ? RETURNING name, may_add, lock, vault", Date.now(), hash);
    if (!guest) return null;
    if (!guest.lock) await this.read("UPDATE keys SET lock = unhex(?) WHERE hash = ?", hex(lockOf(key)), hash);
    return { name: guest.name, mayAdd: guest.may_add === 1, memories: guest.vault ? new Memories(this, Vault.ofGuest(key, guest.vault)) : null };
  }

  /** Puts the key to the memories behind the lock of every guest that has shown one. */
  async letIn(vault) {
    for (const { hash, lock } of await this.read("SELECT hash, lock FROM keys WHERE lock IS NOT NULL AND vault IS NULL")) {
      await this.read("UPDATE keys SET vault = unhex(?) WHERE hash = ?", hex(vault.behind(Buffer.from(lock))), hash);
    }
  }

  async prepared() {
    this.ready ??= this.prepare().catch((error) => {
      this.ready = undefined;
      throw error;
    });
    await this.ready;
  }

  async prepare() {
    await this.database.batch(SCHEMA, "write");
    const here = (await this.database.execute("SELECT * FROM keys LIMIT 0")).columns;
    for (const column of LATER.filter((one) => !here.includes(one.split(" ")[0]))) {
      // Two instances may start at the same moment, and then the other one has added it.
      await this.database.execute(`ALTER TABLE keys ADD COLUMN ${column}`).catch((error) => {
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
}

/**
 * The owner's memories and notes, as his phone last sent them, and what other AIs added since.
 *
 * The phone decides what is true. Each sync replaces its whole side, so whatever was forgotten there goes from here too.
 * An addition waits here until the phone has taken it, and AIs can already find it meanwhile.
 */
class Memories {
  constructor(shared, vault) {
    this.shared = shared;
    this.vault = vault;
  }

  // ---- For the phone ----

  /** Locks what an older server left readable. Only additions are kept, because the phone sends the rest again. */
  async lockUp() {
    const old = (await this.shared.read("SELECT name FROM sqlite_master WHERE type = 'table'")).map((table) => table.name).filter((name) => READABLE.includes(name));
    if (old.includes("items")) {
      await this.shared.whole(async (sql) => {
        const added = await sql("SELECT id, text, source, created, updated FROM items WHERE source IS NOT NULL");
        const links = (await sql("SELECT first, second FROM links")).map(({ first, second }) => [first, second]);
        await this.insert(sql, added.map((item) => ({ ...item, kind: "note" })), true);
        if (added.length) await this.write(sql, "waiting", links.filter((link) => link.some((id) => added.some((item) => item.id === id))));
        for (const table of old) await sql(`DROP TABLE ${table}`);
      });
    }
    // With another phone's key there is nothing here to read, so the phone starts afresh.
    const [page] = await this.shared.read("SELECT name, box FROM pages LIMIT 1");
    if (page) {
      try {
        this.vault.open(page.name, page.box);
      } catch {
        await this.shared.whole(async (sql) => {
          for (const table of ["boxes", "pages"]) await sql(`DELETE FROM ${table}`);
          await sql("UPDATE keys SET vault = NULL");
        });
      }
    }
  }

  /** For phones before 0.4.7, which send everything each time. */
  async sync({ items, links, keys, taken }) {
    const marked = items.map((item) => ({ ...item, hash: JSON.stringify([item.kind, item.text, item.created, item.updated]) }));
    const { missing } = await this.compare({ all: marked.map((item) => [item.id, item.hash]), links, keys, taken });
    const wanted = new Set(missing);
    if (wanted.size) await this.take(marked.filter((item) => wanted.has(item.id)));
    return this.news();
  }

  /**
   * What there is on the phone, without the words: `all` holds an id and a hash for each item. Whatever isn't in it is
   * forgotten at once. The reply names what the phone must send with [take], because it is new or has changed.
   *
   * @param fresh A key that the phone has just made, so that its owner can be let in before it is first used.
   */
  async compare({ all, links, keys, topics, taken, fresh }) {
    let missing;
    await this.shared.whole(async (sql) => {
      const here = new Map((await sql("SELECT id, mark, added FROM boxes")).map((box) => [box.id, box]));
      const sent = new Set(all.map(([id]) => id));
      // An addition only goes once the phone says that it has dealt with it.
      const gone = [...here.values()].filter((box) => !sent.has(box.id) && (!box.added || taken.includes(box.id))).map((box) => box.id);
      const waiting = new Set([...here.values()].filter((box) => box.added && !sent.has(box.id) && !gone.includes(box.id)).map((box) => box.id));
      // An old text must not stay behind while the new one is on its way.
      missing = all.filter(([id, hash]) => here.get(id)?.mark !== this.vault.mark(hash) || here.get(id).added).map(([id]) => id);
      await this.remove(sql, [...gone, ...missing.filter((id) => here.has(id))]);

      const isHere = (id) => sent.has(id) || waiting.has(id);
      // A link to an addition stays for as long as the addition waits.
      const kept = [...(await this.page(sql, "waiting", [])), ...(await this.page(sql, "links", []))].filter((link) => link.some((id) => waiting.has(id)));
      const joined = new Set([...links, ...kept].filter(([one, other]) => one !== other && isHere(one) && isHere(other)).map(pair));
      await this.write(sql, "links", [...joined].sort().map((link) => JSON.parse(link)));
      await sql("DELETE FROM pages WHERE name = 'waiting'");
      if (topics) await this.write(sql, "topics", topics);

      await sql("DELETE FROM keys WHERE hash NOT IN (SELECT value FROM json_each(?))", JSON.stringify(keys.map((key) => key.hash)));
      for (const key of keys) {
        await sql(`INSERT INTO keys(hash, name, may_add) VALUES(?, ?, ?) ON CONFLICT(hash) DO UPDATE SET name = excluded.name, may_add = excluded.may_add
          WHERE name <> excluded.name OR may_add <> excluded.may_add`, key.hash, key.name, key.mayAdd ? 1 : 0);
      }
      if (fresh) await sql("UPDATE keys SET vault = unhex(?), lock = unhex(?) WHERE hash = ?", hex(this.vault.behind(lockOf(fresh.key))), hex(lockOf(fresh.key)), fresh.hash);
    });
    return { missing, ...(await this.news()) };
  }

  /** The words of what [compare] asked for, in as many goes as the phone needs. */
  async take(items) {
    await this.shared.whole(async (sql) => {
      await this.remove(sql, items.map((item) => item.id));
      await this.insert(sql, items, false);
    });
    return {};
  }

  /** Works out where new texts lie in meaning, for a while. The phone calls this until nothing is left. */
  async placeAll(ms = PLACING_MS) {
    const model = await this.shared.model();
    if (!model) return { left: 0 };
    const until = Date.now() + ms;
    const without = "FROM boxes WHERE model IS NULL OR model <> ?";
    while (true) {
      const waiting = await this.shared.read(`SELECT id, item ${without} ORDER BY length(item) LIMIT 24`, MODEL);
      for (const { id, item } of waiting) {
        await this.place(model, { id, box: item, ...this.vault.open(`item ${id}`, item) });
        if (Date.now() > until) return { left: (await this.shared.read(`SELECT count(*) AS left ${without}`, MODEL))[0].left };
      }
      if (waiting.length < 24) return { left: 0 };
    }
  }

  async place(model, item) {
    const parts = [];
    for (const part of partsOf(item.text)) parts.push(await model.place(item.title ? `${item.title}: ${part}` : part));
    // It may have changed or gone meanwhile, and then this is of no use.
    await this.shared.read("UPDATE boxes SET places = unhex(?), model = ? WHERE id = ? AND item = unhex(?)",
      hex(this.vault.close(`places ${item.id}`, parts.map(coded))), MODEL, item.id, hex(item.box));
  }

  /** What other AIs added that the phone hasn't taken yet, and when each was last here. Cheap enough to ask every few seconds. */
  async news() {
    // Without this page the phone has never told what it has, so it should.
    if ((await this.shared.read("SELECT 1 FROM pages WHERE name = 'links'")).length === 0) throw new Refused("Send everything first.");
    const added = (await this.shared.read("SELECT id, item FROM boxes WHERE added = 1")).map(({ id, item }) => ({ id, ...this.vault.open(`item ${id}`, item) }))
      .sort((one, other) => one.created - other.created || (one.id < other.id ? -1 : 1)).slice(0, 100);
    const links = added.length ? await this.links() : [];
    return {
      added: added.map(({ id, text, source, created }) => ({ id, text, source, created, links: neighbours(links, id) })),
      keys: await this.shared.read("SELECT hash, used FROM keys"),
    };
  }

  /** Leaves nothing behind, keys included. */
  async wipe() {
    await this.shared.whole(async (sql) => {
      for (const table of ["boxes", "pages", "keys"]) await sql(`DELETE FROM ${table}`);
    });
  }

  // ---- For other AIs ----

  /** The closest in meaning, with something extra for the same words. Rare words count for more. */
  async search(query, limit) {
    const model = await this.shared.model();
    const asked = model && (await model.ask(query));
    const all = (await this.shared.read("SELECT id, finding, places, model FROM boxes")).map(({ id, finding, places, model: by }) => {
      const { words } = this.vault.open(`finding ${id}`, finding);
      return { id, words: new Set(words), ...(asked && places && by === MODEL ? closest(asked, this.vault.open(`places ${id}`, places)) : { near: 0 }) };
    });
    const words = wordsOf(query).slice(0, 20);
    const weights = words.map((word) => Math.log(1 + all.length / (all.filter((one) => one.words.has(word)).length || 0.5)));
    const whole = weights.reduce((sum, weight) => sum + weight, 0) || 1;
    const best = all.map(({ id, words: here, near, part }) => {
      const shared = words.reduce((sum, word, at) => sum + (here.has(word) ? weights[at] : 0), 0) / whole;
      return { id, part, fits: near > CLOSE || shared > 0, score: Math.max(near, CLOSE) + WORDS_COUNT * shared };
    }).filter((one) => one.fits).sort((one, other) => other.score - one.score).slice(0, limit);
    const items = await this.items(best.map((one) => one.id));
    return this.shown(items, new Map(best.map(({ id, part }) => [id, part])));
  }

  /** What Jarvis has grouped, with his own short summary of each. */
  async topics() {
    const here = new Set((await this.shared.read("SELECT id FROM boxes")).map((box) => box.id));
    return (await this.page(this.read, "topics", [])).map(({ id, name, summary, members }) => ({ id, name, summary, memories: members.filter((member) => here.has(member)).length }))
      .filter((topic) => topic.memories > 0).sort((one, other) => other.memories - one.memories || one.name.localeCompare(other.name));
  }

  /** Everything in a topic, in full, with its links. Null when there is no such topic. */
  async topic(asked) {
    const topics = await this.page(this.read, "topics", []);
    const words = wordsOf(asked);
    const topic = topics.find((one) => one.id === asked) ?? topics.find((one) => one.name.toLowerCase() === asked.trim().toLowerCase()) ??
      topics.map((one) => [one, wordsOf(one.name).filter((word) => words.includes(word)).length]).filter(([, shared]) => shared).sort((one, other) => other[1] - one[1])[0]?.[0];
    if (!topic) return null;
    const items = (await this.items(topic.members)).sort((one, other) => one.created - other.created);
    return { name: topic.name, summaryByJarvis: topic.summary, memories: await this.shown(items, new Map(), 4_000) };
  }

  /** One memory or note in full, a stretch at a time. Null when it isn't here. */
  async one(id, from) {
    const [item] = await this.items([id]);
    if (!item) return null;
    const [shown] = await this.shown([{ ...item, text: item.text.slice(from) }], new Map(), 20_000);
    return { ...shown, goesOnAt: item.text.length > from + 20_000 ? from + 20_000 : undefined };
  }

  async recent(limit) {
    const newest = (await this.shared.read("SELECT id, finding FROM boxes")).map(({ id, finding }) => ({ id, updated: this.vault.open(`finding ${id}`, finding).updated }))
      .sort((one, other) => other.updated - one.updated).slice(0, limit);
    return this.shown(await this.items(newest.map((one) => one.id)));
  }

  async add(text, others, source) {
    if (text.length > LONGEST) throw new Refused(`Keep a memory to one idea, in ${LONGEST} characters or fewer.`);
    if (holdsSecret(text)) throw new Refused("Passwords, PINs and card numbers are never kept here.");
    const done = await this.shared.whole(async (sql) => {
      const here = await sql("SELECT id, added, finding FROM boxes");
      if (here.filter((box) => box.added).length >= MOST_WAITING) throw new Refused("Too many additions are waiting for the owner's phone. Ask the owner to open Jarvis.");
      const same = here.find((box) => this.vault.open(`finding ${box.id}`, box.finding).same === this.vault.mark(text.toLowerCase()));
      if (same) return { id: same.id, known: true };
      const missing = others.find((other) => !here.some((box) => box.id === other));
      if (missing) throw new Refused(`There is no memory with the id ${missing}.`);
      const id = crypto.randomUUID();
      const now = Date.now();
      await this.insert(sql, [{ id, kind: "note", text, source, created: now, updated: now }], true);
      if (others.length) {
        const joined = new Set([...(await this.page(sql, "links", [])), ...others.map((other) => [id, other])].map(pair));
        await this.write(sql, "links", [...joined].map((link) => JSON.parse(link)));
      }
      return { id, known: false };
    });
    const model = done.known ? null : await this.shared.model();
    if (model) {
      const [{ item }] = await this.shared.read("SELECT item FROM boxes WHERE id = ?", done.id);
      await this.place(model, { id: done.id, text, box: item });
    }
    return done;
  }

  // ---- Storage ----

  read = (sql, ...args) => this.shared.read(sql, ...args);

  async page(sql, name, otherwise) {
    const [page] = await sql("SELECT box FROM pages WHERE name = ?", name);
    return page ? this.vault.open(name, page.box) : otherwise;
  }

  /** Leaves an unchanged page alone, which keeps far below the free plan's writes. */
  async write(sql, name, thing) {
    if (JSON.stringify(await this.page(sql, name, null)) !== JSON.stringify(thing)) await sql("INSERT OR REPLACE INTO pages VALUES(?, unhex(?))", name, hex(this.vault.close(name, thing)));
  }

  links() {
    return this.page(this.read, "links", []);
  }

  async insert(sql, items, added) {
    if (items.length === 0) return;
    const rows = items.map(({ id, hash, ...item }) => {
      const finding = { words: wordsOf([item.title ?? "", item.text].join(" ")), updated: item.updated, same: this.vault.mark(item.text.toLowerCase()) };
      return [id, hash === undefined ? null : this.vault.mark(hash), added ? 1 : 0, hex(this.vault.close(`item ${id}`, item)), hex(this.vault.close(`finding ${id}`, finding))];
    });
    await sql("INSERT INTO boxes(id, mark, added, item, finding) SELECT value->>0, value->>1, value->>2, unhex(value->>3), unhex(value->>4) FROM json_each(?)", JSON.stringify(rows));
  }

  async remove(sql, ids) {
    if (ids.length) await sql("DELETE FROM boxes WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(ids));
  }

  /** These items in the same order, without those that aren't here. */
  async items(ids) {
    if (ids.length === 0) return [];
    const found = new Map((await this.shared.read("SELECT id, item FROM boxes WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(ids))).map(({ id, item }) => [id, { id, ...this.vault.open(`item ${id}`, item) }]));
    return ids.map((id) => found.get(id)).filter(Boolean);
  }

  /** @param parts For a long text, which part to show instead of its beginning. */
  async shown(items, parts = new Map(), most = SHOWN) {
    const links = await this.links();
    const others = new Map((await this.items([...new Set(items.flatMap((item) => neighbours(links, item.id)))])).map((item) => [item.id, item]));
    return items.map((item) => {
      const long = item.text.length > most;
      return {
        id: item.id, kind: item.kind, title: item.title ?? undefined, from: item.file ? `a file (${item.file.toLowerCase()})` : undefined,
        text: long ? partsOf(item.text)[parts.get(item.id)] ?? item.text.slice(0, most) : item.text, onlyPart: long || undefined, addedBy: item.source ?? "the owner's phone",
        updated: new Date(item.updated).toISOString().slice(0, 10),
        linkedTo: neighbours(links, item.id).map((id) => others.get(id)).filter(Boolean).sort((one, other) => one.created - other.created)
          .map(({ id, title, text }) => ({ id, text: title ?? (text.length > 200 ? `${text.slice(0, 200)}…` : text) })),
      };
    });
  }
}

/** How close the best part is, and which one. */
function closest(asked, parts) {
  let near = -1, part = 0;
  parts.forEach((place, at) => {
    const here = closeness(asked, uncoded(place));
    if (here > near) [near, part] = [here, at];
  });
  return { near, part };
}

const coded = (place) => Buffer.from(place.buffer, place.byteOffset, place.length).toString("base64");
const uncoded = (text) => new Int8Array(Buffer.from(text, "base64"));
const hex = (bytes) => Buffer.from(bytes).toString("hex");
const pair = (link) => JSON.stringify([...link].sort());
const neighbours = (links, id) => links.filter((link) => link.includes(id)).map(([one, other]) => (one === id ? other : one));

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
