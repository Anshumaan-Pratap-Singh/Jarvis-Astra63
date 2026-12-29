import { Files } from "./files.js";
import { Layers } from "./layers.js";
import { meaning, MODEL, partsOf } from "./meaning.js";
import { Refused } from "./refused.js";
import { holdsSecret } from "./secrets.js";
import { brainOf } from "./seen.js";
import { wordsOf } from "./words.js";

const MOST_MEMORIES = 20_000;

/** How much of a long note comes with a search. The rest is read with its id. */
const SHOWN = 900;

/** How much a match in words adds to closeness in meaning. */
const WORDS_COUNT = 0.06;

/** Less close than this has nothing to do with the question, unless it shares its words. It is low, because an AI can tell for itself what helps. */
const CLOSE = 0.62;

/** How many links a search follows from where it began. */
const MOST_STEPS = 3;

/** How much closer to the question something has to be for each step that it is further away. */
const A_STEP = 0.02;

/** How many names a search gives of what fits too, but isn't linked to where it began. */
const OTHER_STARTS = 3;

const PLACING_MS = 8_000;

/** What an AI adds is one idea. What the owner writes may be a long note. */
const LONGEST = 2_000;
const LONGEST_NOTE = 20_000;
const LONGEST_TITLE = 200;

/** From so many deletions by AIs within a day on, the owner is asked first. */
export const MANY = 5;
const MOST_ASKED = 50;

/** How long what was changed or deleted can be put back, and how much of that there may be. */
const PAST_MS = 30 * 86_400_000;
const MOST_PAST = 1_000;

/** How much text one part of a backup holds. Vercel turns away anything over 4.5 MB. */
const MOST_AT_ONCE = 1_000_000;

/** How many memories one shelf holds, and how many may stand beside the shelves before they are put on one. */
const ON_A_SHELF = 250;
const BESIDE = 100;

/** The page is slow with more, and a reply may not be larger than 4.5 MB. */
const MOST_SEEN = 1_500;

const DAY = 86_400_000;

/** What every brain begins with. The owner can rename, move and remove them. */
const FIRST_SHELVES = [["People", "PEOPLE"], ["Projects", "PROJECTS"], ["Education", "EDUCATION"], ["Places", "PLACES"]];

// Only ids, sizes, times and the names of the AIs can be read here. Everything else is locked, see vault.js.
// `shelves` holds what a search needs of many memories in one box, because opening one large box is far quicker than opening
// thousands. `shelf` says on which one a memory stands. A shelf is thrown away as soon as anything on it changes.
// `past` holds what a memory was before it was changed or deleted, so that the owner can put it back.
// `requests` holds the deletions that wait for the owner's yes.
// `files` holds the files that the owner put here, and `pieces` what is in them, see files.js.
// `handed` holds what one browser of the owner passes to another for a few minutes, locked so that only that one can open it.
// `owner`, `guests`, `tokens` and `tries` say who gets in, see entry.js.
const SCHEMA = [
  "CREATE TABLE IF NOT EXISTS boxes(id TEXT PRIMARY KEY, item BLOB NOT NULL, finding BLOB NOT NULL, places BLOB, model TEXT, shelf TEXT)",
  "CREATE INDEX IF NOT EXISTS boxes_shelf ON boxes(shelf)",
  "CREATE TABLE IF NOT EXISTS pages(name TEXT PRIMARY KEY, box BLOB NOT NULL)",
  "CREATE TABLE IF NOT EXISTS shelves(id TEXT PRIMARY KEY, box BLOB NOT NULL)",
  "CREATE TABLE IF NOT EXISTS past(id TEXT PRIMARY KEY, at INTEGER NOT NULL, box BLOB NOT NULL)",
  "CREATE TABLE IF NOT EXISTS requests(id TEXT PRIMARY KEY, at INTEGER NOT NULL, box BLOB NOT NULL)",
  // Until version 1.1 an AI could get a link here that opened everything for an hour without a code.
  "DROP TABLE IF EXISTS views",
  "CREATE TABLE IF NOT EXISTS files(id TEXT PRIMARY KEY, done INTEGER NOT NULL, at INTEGER NOT NULL, size INTEGER NOT NULL, box BLOB NOT NULL)",
  "CREATE TABLE IF NOT EXISTS pieces(id TEXT NOT NULL, number INTEGER NOT NULL, box BLOB NOT NULL, PRIMARY KEY(id, number))",
  "CREATE TABLE IF NOT EXISTS owner(one INTEGER PRIMARY KEY CHECK(one = 1), hash TEXT NOT NULL, vault BLOB NOT NULL, codes BLOB, wrong INTEGER NOT NULL DEFAULT 0, shut INTEGER NOT NULL DEFAULT 0, step INTEGER NOT NULL DEFAULT 0, since INTEGER NOT NULL DEFAULT 0)",
  "CREATE TABLE IF NOT EXISTS guests(id TEXT PRIMARY KEY, name TEXT NOT NULL, may_add INTEGER NOT NULL, made INTEGER NOT NULL, used INTEGER)",
  "CREATE TABLE IF NOT EXISTS tokens(hash TEXT PRIMARY KEY, guest TEXT NOT NULL, kind TEXT NOT NULL, until INTEGER, vault BLOB NOT NULL, about TEXT)",
  "CREATE TABLE IF NOT EXISTS tries(name TEXT PRIMARY KEY, wrong INTEGER NOT NULL, shut INTEGER NOT NULL)",
  "CREATE TABLE IF NOT EXISTS handed(id TEXT PRIMARY KEY, at INTEGER NOT NULL, box TEXT NOT NULL)",
];

/** What the owner has said, and what they put here. Deleting everything empties all of these. */
const HELD = ["boxes", "pages", "shelves", "past", "requests", "files", "pieces"];

/** The owner's database, which nobody can read without a key. */
export class Store {
  /**
   * @param database A client from libSQL.
   * @param model Search by meaning, or null where it isn't available.
   */
  constructor(database, model = meaning) {
    this.database = database;
    this.model = model;
    // Shelves as they are stored, so still locked, by their ids. It saves fetching them for each search.
    this.shelves = new Map();
  }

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
}

/**
 * The owner's memories and notes. This is the only copy, so every change can be put back for a month, and the owner can
 * save a backup of everything.
 *
 * `by` is the name of the AI that does something, or null for the owner.
 */
export class Memories {
  constructor(shared, vault) {
    this.shared = shared;
    this.vault = vault;
    this.files = new Files(shared, vault);
  }

  // ---- Changing ----

  /** Adds something. The same words twice are kept once. */
  async add({ text, title, linkTo = [], to }, by) {
    this.expect(text, title, by ? LONGEST : LONGEST_NOTE);
    const done = await this.shared.whole(async (sql) => {
      const here = new Set((await sql("SELECT id FROM boxes")).map((box) => box.id));
      if (here.size >= MOST_MEMORIES) throw new Refused("The brain is full. Delete something first.");
      const mark = this.vault.mark(text.toLowerCase());
      const { shelves, beside } = await this.everything(sql);
      const same = [...shelves, beside].map(({ ids, same }) => ids[same.indexOf(mark)]).find((id) => here.has(id));
      if (same) return { id: same, known: true };
      const missing = linkTo.find((other) => !here.has(other));
      if (missing) throw new Refused(`There is no memory with the id ${missing.slice(0, 80)}.`);
      const id = crypto.randomUUID();
      const now = Date.now();
      await this.insert(sql, [{ id, kind: "note", title: title || undefined, text, source: by ?? undefined, created: now, updated: now }]);
      if (linkTo.length) await this.join(sql, linkTo.map((other) => [id, other]), []);
      let path;
      if (to) {
        const layers = await this.layers(sql);
        path = layers.put([id], to, false).path;
        await this.write(sql, "layers", layers.kept());
      }
      return { id, known: false, path };
    });
    if (!done.known) await this.placeSoon([done.id]);
    return done;
  }

  expect(text, title, most) {
    if (typeof text !== "string" || !text.trim()) throw new Refused("There is nothing in it.");
    if (text.length > most) throw new Refused(`That is longer than ${most.toLocaleString("en-GB")} characters.`);
    if (title && title.length > LONGEST_TITLE) throw new Refused(`Keep the title under ${LONGEST_TITLE} characters.`);
    if (holdsSecret(text) || (title && holdsSecret(title))) throw new Refused("Passwords, PINs and card numbers are never kept here.");
  }

  /**
   * Changes what a memory says.
   *
   * @param change Gets the memory as it is, and gives its new `text`, and its new `title` if that changes too.
   */
  async edit(id, change, by) {
    const done = await this.shared.whole(async (sql) => {
      const item = await this.standing(sql, id);
      const { text, title = item.title } = change(item);
      const next = { ...item, text: typeof text === "string" ? text.trim() : text, title: title?.trim() || undefined, updated: Date.now() };
      this.expect(next.text, next.title, LONGEST_NOTE);
      if (next.text === item.text && next.title === item.title) throw new Refused("It says that already.");
      await this.keepPast(sql, "changed", [item], by);
      await this.replace(sql, next);
      return next;
    });
    await this.placeSoon([id]);
    return done;
  }

  async replace(sql, item) {
    await this.remove(sql, [item.id]);
    await this.insert(sql, [item]);
    // What was changed must not stay behind a link.
  }

  /** Deletes these, unless an AI wants so many gone that the owner must say yes first. */
  async forget(ids, by) {
    return this.shared.whole(async (sql) => {
      const items = [];
      for (const id of ids) items.push(await this.standing(sql, id));
      if (by) {
        const today = (await this.past(sql)).filter((one) => one.by && one.what === "deleted" && one.at > Date.now() - DAY).length;
        if (today + items.length >= MANY) {
          if ((await sql("SELECT count(*) AS n FROM requests"))[0].n >= MOST_ASKED) throw new Refused("Too much is waiting for the owner's yes already.");
          const id = crypto.randomUUID();
          await sql("INSERT INTO requests VALUES(?, ?, unhex(?))", id, Date.now(), hex(this.vault.close(`request ${id}`, { ids, by })));
          return { gone: 0, waiting: items.length };
        }
      }
      await this.erase(sql, items, by);
      return { gone: items.length, waiting: 0 };
    });
  }

  async erase(sql, items, by) {
    if (!items.length) return;
    const ids = new Set(items.map((item) => item.id));
    await this.keepPast(sql, "deleted", items, by);
    await this.remove(sql, [...ids]);
    await this.write(sql, "links", (await this.page(sql, "links", [])).filter((link) => !link.some((id) => ids.has(id))));
    const layers = await this.layers(sql);
    for (const shelf of layers.shelves) shelf.members = shelf.members.filter((id) => !ids.has(id));
    await this.write(sql, "layers", layers.kept());
  }

  /** The deletions that wait for the owner, with what each is about. */
  async requests() {
    const rows = await this.shared.read("SELECT id, at, box FROM requests ORDER BY at");
    return Promise.all(rows.map(async ({ id, at, box }) => {
      const { ids, by } = this.vault.open(`request ${id}`, box);
      return { id, at, by, items: (await this.items(ids)).map((item) => ({ id: item.id, title: item.title, text: item.text.slice(0, 300) })) };
    }));
  }

  /** The owner's answer to one of them. */
  async settle(id, yes) {
    await this.shared.whole(async (sql) => {
      const [row] = await sql("DELETE FROM requests WHERE id = ? RETURNING box", id);
      if (!row) throw new Refused("That was answered already.");
      const { ids, by } = this.vault.open(`request ${id}`, row.box);
      if (yes) await this.erase(sql, await this.items(ids, sql), by);
    });
  }

  async standing(sql, id) {
    const [item] = await this.items([id], sql);
    if (!item) throw new Refused(`There is no memory with the id ${String(id).slice(0, 80)}.`);
    return item;
  }

  /** Adds and takes away links. Both ends must be here. */
  async link(add, away) {
    await this.shared.whole(async (sql) => {
      const ids = [...new Set([...add, ...away].flat())];
      if ((await this.items(ids, sql)).length !== ids.length) throw new Refused("One of these memories isn't here.");
      await this.join(sql, add, away);
    });
  }

  async join(sql, add, away) {
    const joined = new Set((await this.page(sql, "links", [])).map(pair));
    for (const link of add) if (link[0] !== link[1]) joined.add(pair(link));
    for (const link of away) joined.delete(pair(link));
    await this.write(sql, "links", [...joined].sort().map((link) => JSON.parse(link)));
  }

  // ---- What was changed or deleted ----

  async keepPast(sql, what, items, by) {
    const [links, layers] = [await this.page(sql, "links", []), await this.layers(sql)];
    const at = Date.now();
    for (const item of items) {
      const id = crypto.randomUUID();
      const more = what === "deleted" && { links: links.filter((link) => link.includes(item.id)), shelves: layers.shelves.filter((shelf) => shelf.members.includes(item.id)).map((shelf) => shelf.id) };
      await sql("INSERT INTO past VALUES(?, ?, unhex(?))", id, at, hex(this.vault.close(`past ${id}`, { what, item, by: by ?? undefined, ...more })));
    }
    await sql("DELETE FROM past WHERE at < ? OR id NOT IN (SELECT id FROM past ORDER BY at DESC LIMIT ?)", at - PAST_MS, MOST_PAST);
  }

  /** The newest first. */
  async past(sql = this.read) {
    return (await sql("SELECT id, at, box FROM past WHERE at >= ? ORDER BY at DESC, id", Date.now() - PAST_MS)).map(({ id, at, box }) => ({ id, at, ...this.vault.open(`past ${id}`, box) }));
  }

  /** Makes a memory again what it was before that change. */
  async putBack(id) {
    const item = await this.shared.whole(async (sql) => {
      const one = (await this.past(sql)).find((one) => one.id === id);
      if (!one) throw new Refused("That can't be put back any more.");
      const now = await this.items([one.item.id], sql);
      if (one.what === "changed" && !now.length) throw new Refused("That memory was deleted since. Put back the deleted one instead.");
      await this.replace(sql, one.item);
      if (one.what === "deleted") {
        const here = new Set((await sql("SELECT id FROM boxes")).map((box) => box.id));
        await this.join(sql, one.links.filter((link) => link.every((end) => here.has(end))), []);
        const layers = await this.layers(sql);
        for (const shelf of layers.shelves) if (one.shelves.includes(shelf.id) && !shelf.members.includes(one.item.id)) shelf.members.push(one.item.id);
        await this.write(sql, "layers", layers.kept());
      }
      await sql("DELETE FROM past WHERE id = ?", id);
      return one.item;
    });
    await this.placeSoon([item.id]);
  }

  async emptyPast() {
    await this.shared.read("DELETE FROM past");
  }

  // ---- Backup ----

  /** A part of everything that is remembered, from this id on. `next` says where to go on. Files aren't in it. */
  async backup(from) {
    const rest = (await this.shared.read("SELECT id FROM boxes WHERE id > ? ORDER BY id", from)).map((box) => box.id);
    const memories = [];
    let size = 0;
    for (let at = 0; at < rest.length && size < MOST_AT_ONCE; at += 20) {
      const some = await this.items(rest.slice(at, at + 20));
      memories.push(...some);
      size += some.reduce((sum, item) => sum + item.text.length * 3 + 400, 0);
    }
    const last = memories.at(-1)?.id;
    return {
      memories, next: last !== undefined && last !== rest.at(-1) ? last : undefined,
      ...(from === "" && { links: await this.links(), layers: (await this.layers()).kept(), settings: await this.settings() }),
    };
  }

  /** Puts a part of a backup back. What is here stays, unless the backup has the same memory, which then counts. */
  async restore({ memories = [], links, layers, settings }) {
    await this.shared.whole(async (sql) => {
      if (memories.length) {
        const known = await this.items(memories.map((item) => item.id), sql);
        const changed = known.filter((item) => { const next = memories.find((one) => one.id === item.id); return next.text !== item.text || next.title !== item.title; });
        if (changed.length) await this.keepPast(sql, "changed", changed, null);
        await this.remove(sql, memories.map((item) => item.id));
        await this.insert(sql, memories);
      }
      const here = new Set((await sql("SELECT id FROM boxes")).map((box) => box.id));
      if (here.size > MOST_MEMORIES) throw new Refused("That is more than a brain holds.");
      if (links) await this.join(sql, links.filter((link) => link.every((id) => here.has(id))), []);
      if (layers) {
        // The backup's categories count. What was made or sorted since stays as well.
        const now = await this.layers(sql);
        const back = layers.shelves.map((shelf) => ({ ...shelf, members: [...new Set([...shelf.members, ...(now.find(shelf.id)?.members ?? [])])].filter((id) => here.has(id)) }));
        const more = now.shelves.filter((shelf) => !back.some((one) => one.id === shelf.id));
        await this.write(sql, "layers", { shelves: [...back, ...more] });
      }
      if (settings) await this.write(sql, "settings", { ...(await this.settings(sql)), ...settings });
    });
  }

  /** Empties the brain. The owner's own way in stays, and so do the AIs, which then find nothing. */
  async wipe() {
    await this.shared.whole(async (sql) => {
      for (const table of HELD) await sql(`DELETE FROM ${table}`);
    });
    this.shared.shelves = new Map();
  }

  // ---- What the owner has set ----

  /** `freely` is whether AIs may use the brain whenever it helps, and not only when the owner asks for it. */
  async settings(sql = this.read) {
    return this.page(sql, "settings", { freely: false });
  }

  async set(settings) {
    await this.shared.whole(async (sql) => this.write(sql, "settings", { ...(await this.settings(sql)), ...settings }));
  }

  // ---- Finding ----

  /** The closest in the whole brain, whatever is linked to what. */
  async search(query, limit, only = {}) {
    const { ranked, words } = await this.ranked(query, only);
    const best = ranked.filter((one) => one.fits).slice(0, limit);
    return this.shown(await this.items(best.map((one) => one.id)), new Map(best.map(({ id, part }) => [id, part])), SHOWN, words);
  }

  /**
   * The one that fits [query] best, and then only what its links lead to, as the owner wants it.
   *
   * What it is linked to directly always counts. Further along, only what fits the question does. Null when nothing fits.
   *
   * @param start The id of the one to begin at, instead of the best.
   */
  async follow(query, limit, only = {}, start) {
    const { ranked, words } = await this.ranked(query, only);
    const links = await this.links();
    const known = new Map(ranked.map((one) => [one.id, one]));
    const first = start === undefined ? ranked.find((one) => one.fits) : known.get(start);
    if (!first) return null;
    const beside = new Map();
    for (const [one, other] of links) for (const [from, to] of [[one, other], [other, one]]) beside.set(from, [...(beside.get(from) ?? []), to]);
    const steps = new Map([[first.id, 0]]), through = new Map();
    // The list grows while it is gone through, so what is nearer always comes first.
    const way = [first.id];
    for (const id of way) {
      if (steps.get(id) === MOST_STEPS) continue;
      for (const next of (beside.get(id) ?? []).filter((other) => known.has(other) && !steps.has(other))) {
        steps.set(next, steps.get(id) + 1);
        through.set(next, id);
        way.push(next);
      }
    }
    const worth = (one) => one.score - A_STEP * steps.get(one.id);
    const linked = ranked.filter((one) => one !== first && steps.has(one.id) && (one.fits || steps.get(one.id) === 1)).sort((one, other) => worth(other) - worth(one));
    const chosen = [first, ...linked.slice(0, limit - 1)];
    const others = ranked.filter((one) => one.fits && !steps.has(one.id)).slice(0, OTHER_STARTS);
    const items = await this.items(chosen.map((one) => one.id));
    const [startedAt, ...found] = await this.shown(items, new Map(chosen.map(({ id, part }) => [id, part])), SHOWN, words);
    const named = await this.items([...others.map((one) => one.id), ...new Set(found.map((one) => through.get(one.id)))]);
    const names = new Map(named.map((item) => [item.id, called(item)]));
    return {
      startedAt, linked: found.map((one) => ({ steps: steps.get(one.id), through: names.get(through.get(one.id)), ...one })), moreLinked: linked.length - found.length || undefined,
      notLinked: others.map(({ id }) => ({ id, text: names.get(id) })),
    };
  }

  /** Everything that [only] allows, the closest in meaning first, with something extra for the same words. Rare words count for more. */
  async ranked(query, only) {
    const words = wordsOf(query).slice(0, 20);
    // The model works on another thread, so everything can be fetched meanwhile.
    const [asked, { shelves, beside }] = await Promise.all([this.shared.model().then((model) => model && model.ask(query)), this.everything()]);
    const all = [];
    for (const { ids, words: here, parts, places } of [...shelves, beside]) {
      const having = words.map((word) => ` ${word} `);
      let from = 0;
      ids.forEach((id, at) => {
        if (id !== null) all.push({ id, has: having.map((word) => here[at].includes(word)), ...(asked && parts[at] ? closest(asked, places, from, parts[at]) : { near: 0 }) });
        from += parts[at];
      });
    }
    const weights = words.map((_, at) => Math.log(1 + all.length / (all.filter((one) => one.has[at]).length || 0.5)));
    const whole = weights.reduce((sum, weight) => sum + weight, 0) || 1;
    const allowed = await this.allowed(only);
    const ranked = all.filter((one) => !allowed || allowed.has(one.id)).map(({ id, has, near, part }) => {
      const shared = weights.reduce((sum, weight, at) => sum + (has[at] ? weight : 0), 0) / whole;
      // Where nothing is close in meaning, the words say which part it was.
      return { id, part: near > CLOSE ? part : undefined, fits: near > CLOSE || shared > 0, score: Math.max(near, CLOSE) + WORDS_COUNT * shared };
    }).sort((one, other) => other.fits - one.fits || other.score - one.score || (one.id < other.id ? -1 : 1));
    // Whoever asked has their answer either way, and the next one tries again.
    if (beside.ids.length > ON_A_SHELF) await this.shelve().catch(() => {});
    return { ranked, words };
  }

  /**
   * The ids of what may be found, or null when that is everything.
   *
   * @param topic Something whose `members` are the only ones to look at.
   * @param from With [until], when it was first saved, or last changed when `by` is "changed".
   */
  async allowed({ topic, from, until, by }) {
    if (!topic && from === undefined && until === undefined) return null;
    const members = topic && new Set(topic.members);
    const { shelves, beside } = await this.everything();
    const times = new Map([...shelves, beside].flatMap(({ ids, updated, created }) => ids.map((id, at) => [id, by === "saved" ? created[at] : updated[at]])).filter(([id]) => id !== null && (!members || members.has(id))));
    return new Set([...times].filter(([, time]) => time >= (from ?? -Infinity) && time <= (until ?? Infinity)).map(([id]) => id));
  }

  /** One memory or note in full, a stretch at a time. Null when it isn't here. */
  async one(id, from) {
    const [item] = await this.items([id]);
    if (!item) return null;
    const [shown] = await this.shown([{ ...item, text: item.text.slice(from) }], new Map(), 20_000);
    return { ...shown, goesOnAt: item.text.length > from + 20_000 ? from + 20_000 : undefined };
  }

  /** The newest, or the newest of what [only] allows. */
  async recent(limit, only = {}) {
    const allowed = await this.allowed(only);
    const { shelves, beside } = await this.everything();
    const newest = [...shelves, beside].flatMap(({ ids, updated }) => ids.map((id, at) => ({ id, updated: updated[at] })))
      .filter((one) => one.id !== null && (!allowed || allowed.has(one.id))).sort((one, other) => other.updated - one.updated || (one.id < other.id ? -1 : 1)).slice(0, limit);
    return this.shown(await this.items(newest.map((one) => one.id)));
  }

  /** Works out where these lie in meaning. They are saved already, so a failure here must not look as if they weren't. */
  async placeSoon(ids) {
    try {
      const model = await this.shared.model();
      if (model) for (const { id, item } of await this.shared.read("SELECT id, item FROM boxes WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(ids))) await this.place(model, { id, box: item, ...this.vault.open(`item ${id}`, item) });
    } catch (error) {
      console.error("Not placed yet:", error?.code ?? error?.name);
    }
  }

  /** Does the same for whatever has no place yet, for a while. The owner's page calls this until nothing is left. */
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
      if (waiting.length < 24) {
        await this.shelve();
        return { left: 0 };
      }
    }
  }

  async place(model, item) {
    const parts = [];
    for (const part of partsOf(item.text)) parts.push(await model.place(item.title ? `${item.title}: ${part}` : part));
    // It may have changed or gone meanwhile, and then this is of no use.
    await this.clear(this.read, [item.id]);
    await this.shared.read("UPDATE boxes SET places = unhex(?), model = ? WHERE id = ? AND item = unhex(?)",
      hex(this.vault.close(`places ${item.id}`, parts.map(coded))), MODEL, item.id, hex(item.box));
  }

  // ---- Categories ----

  async layers(sql = this.read) {
    return new Layers(await this.page(sql, "layers", null) ?? { shelves: FIRST_SHELVES.map(([name, kind]) => ({ id: kind.toLowerCase(), name, parent: null, kind, members: [] })) });
  }

  async categories() {
    return (await this.layers()).shown((await this.shared.read("SELECT id FROM boxes")).map((box) => box.id));
  }

  /** What is in one category, topic or subtopic, or what is not sorted when [asked] is null. A stretch of [limit] at a time. */
  async category(asked, from, limit) {
    const layers = await this.layers();
    const shelf = asked === null ? null : layers.called(asked);
    if (shelf === undefined) return null;
    const { shelves, beside } = await this.everything();
    const times = new Map([...shelves, beside].flatMap(({ ids, updated }) => ids.map((id, at) => [id, updated[at]])).filter(([id]) => id !== null));
    const within = (shelf ? [...layers.on(shelf)].filter((id) => times.has(id)) : layers.unsorted([...times.keys()])).sort((one, other) => times.get(other) - times.get(one) || (one < other ? -1 : 1));
    return {
      name: shelf ? layers.pathOf(shelf) : "Not sorted", goal: shelf?.goal ?? undefined, nextStep: shelf?.step ?? undefined, due: shelf?.due ?? undefined, count: within.length,
      memories: await this.shown(await this.items(within.slice(from, from + limit))), goesOnAt: within.length > from + limit ? from + limit : undefined,
    };
  }

  /**
   * Changes the categories.
   *
   * @param work Gets the categories and a check that memories are here, does something to the categories and says what.
   */
  async arrange(work) {
    return this.shared.whole(async (sql) => {
      const layers = await this.layers(sql);
      const here = new Set((await sql("SELECT id FROM boxes")).map((box) => box.id));
      const said = work(layers, (ids) => {
        const missing = ids.find((id) => !here.has(id));
        if (missing) throw new Refused(`There is no memory with the id ${missing.slice(0, 80)}.`);
      });
      await this.write(sql, "layers", layers.kept());
      return said;
    });
  }

  // ---- The page, see page.js ----

  /** Everything that the page shows, of the newest memories. */
  async brain() {
    const items = (await this.shared.read("SELECT id, item FROM boxes")).map(({ id, item }) => ({ id, ...this.vault.open(`item ${id}`, item) }))
      .sort((one, other) => other.updated - one.updated || (one.id < other.id ? -1 : 1)).slice(0, MOST_SEEN);
    return brainOf({ items, links: await this.links(), layers: await this.layers(), images: await this.files.images() });
  }

  /** Whether everything works, in numbers and without a word of what is remembered. */
  async status() {
    const [counted] = await this.shared.read(`SELECT count(*) AS memories, coalesce(sum(model IS NULL OR model <> ?), 0) AS unplaced,
      (SELECT count(*) FROM requests) AS requests, (SELECT count(*) FROM files WHERE done = 1) AS files FROM boxes`, MODEL);
    const works = (await this.shared.model()) !== null;
    return {
      memories: counted.memories, files: counted.files, deletionsWaitingForTheOwner: counted.requests,
      searchByMeaning: works ? "on" : "off, so searches only go by words", notYetSearchedByMeaning: works ? counted.unplaced : undefined,
    };
  }

  // ---- What a search needs of every memory ----

  /**
   * All shelves, and what stands beside them, each with a list for every property and the places one after another. An id
   * that is null has something newer elsewhere.
   */
  async everything(sql = this.read, again = true) {
    const known = this.shared.shelves;
    // Both at once, because something may move from one to the other at any moment.
    const rows = await sql("SELECT id, finding, places, model, 0 AS shelf FROM boxes WHERE shelf IS NULL UNION ALL SELECT id, NULL, NULL, NULL, 1 FROM shelves");
    const loose = rows.filter((row) => !row.shelf);
    const ids = rows.filter((row) => row.shelf).map((row) => row.id);
    const missing = ids.filter((id) => !known.has(id));
    const boxes = new Map(ids.map((id) => [id, known.get(id)]));
    if (missing.length) {
      for (const { id, box } of await sql("SELECT id, box FROM shelves WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(missing))) boxes.set(id, box);
      // One was thrown away meanwhile, so what stood on it is somewhere else now.
      if (again && missing.some((id) => !boxes.get(id))) return this.everything(sql, false);
    }
    this.shared.shelves = new Map([...boxes].filter(([, box]) => box));
    const beside = this.shelf(loose);
    const newer = new Set(beside.ids);
    const shelves = [...this.shared.shelves].map(([id, box]) => this.taken(id, box));
    for (const shelf of shelves) shelf.ids = shelf.ids.map((id) => (newer.has(id) ? null : id));
    return { shelves, beside };
  }

  /** These rows as one shelf. */
  shelf(rows) {
    const shelf = { ids: [], words: [], updated: [], created: [], same: [], parts: [] };
    const places = [];
    for (const { id, finding, places: box, model } of rows) {
      const { words, updated, created, same } = this.vault.open(`finding ${id}`, finding);
      const parts = box && model === MODEL ? this.vault.open(`places ${id}`, box) : [];
      for (const part of parts) places.push(Buffer.from(part, "base64"));
      for (const [name, value] of Object.entries({ ids: id, words: ` ${words.join(" ")} `, updated, created, same, parts: parts.length })) shelf[name].push(value);
    }
    const all = Buffer.concat(places);
    return { ...shelf, places: new Int8Array(all.buffer, all.byteOffset, all.length) };
  }

  /** What [shelve] stored. */
  taken(id, box) {
    const bytes = this.vault.openBytes(`shelf ${id}`, box);
    const length = bytes.readUInt32LE();
    const { model, ...shelf } = JSON.parse(bytes.toString("utf8", 4, 4 + length));
    const places = new Int8Array(bytes.buffer, bytes.byteOffset + 4 + length, bytes.length - 4 - length);
    return { ...shelf, places, parts: model === MODEL ? shelf.parts : shelf.parts.map(() => 0) };
  }

  /** Puts what stands beside the shelves on new ones, once it is worth it. What has no place in meaning yet will change soon, so it waits. */
  async shelve() {
    for (;;) {
      const more = await this.shared.whole(async (sql) => {
        const rows = await sql("SELECT id, finding, places, model FROM boxes WHERE shelf IS NULL AND model = ? LIMIT ?", MODEL, ON_A_SHELF);
        if (rows.length <= BESIDE) return false;
        const id = crypto.randomUUID();
        const { places, ...shelf } = this.shelf(rows);
        const words = Buffer.from(JSON.stringify({ model: MODEL, ...shelf }));
        const length = Buffer.alloc(4);
        length.writeUInt32LE(words.length);
        await sql("INSERT INTO shelves VALUES(?, unhex(?))", id, hex(this.vault.closeBytes(`shelf ${id}`, Buffer.concat([length, words, Buffer.from(places.buffer, places.byteOffset, places.length)]))));
        await sql("UPDATE boxes SET shelf = ? WHERE id IN (SELECT value FROM json_each(?))", id, JSON.stringify(shelf.ids));
        return rows.length === ON_A_SHELF;
      });
      if (!more) return;
    }
  }

  /** Throws away the shelves that these stand on, so that nothing old or forgotten is left there. */
  async clear(sql, ids) {
    const shelves = JSON.stringify((await sql("SELECT DISTINCT shelf FROM boxes WHERE shelf IS NOT NULL AND id IN (SELECT value FROM json_each(?))", JSON.stringify(ids))).map((box) => box.shelf));
    if (shelves === "[]") return;
    await sql("DELETE FROM shelves WHERE id IN (SELECT value FROM json_each(?))", shelves);
    await sql("UPDATE boxes SET shelf = NULL WHERE shelf IN (SELECT value FROM json_each(?))", shelves);
  }

  // ---- Storage ----

  read = (sql, ...args) => this.shared.read(sql, ...args);

  async page(sql, name, otherwise) {
    const [page] = await sql("SELECT box FROM pages WHERE name = ?", name);
    return page ? this.vault.open(name, page.box) : otherwise;
  }

  async write(sql, name, thing) {
    if (JSON.stringify(await this.page(sql, name, null)) === JSON.stringify(thing)) return;
    await sql("INSERT OR REPLACE INTO pages VALUES(?, unhex(?))", name, hex(this.vault.close(name, thing)));
  }

  links() {
    return this.page(this.read, "links", []);
  }

  async insert(sql, items) {
    if (items.length === 0) return;
    const rows = items.map(({ id, ...item }) => {
      const finding = { words: wordsOf([item.title ?? "", item.text].join(" ")), updated: item.updated, created: item.created, same: this.vault.mark(item.text.toLowerCase()) };
      return [id, hex(this.vault.close(`item ${id}`, item)), hex(this.vault.close(`finding ${id}`, finding))];
    });
    await sql("INSERT INTO boxes(id, item, finding) SELECT value->>0, unhex(value->>1), unhex(value->>2) FROM json_each(?)", JSON.stringify(rows));
  }

  async remove(sql, ids) {
    if (ids.length === 0) return;
    await this.clear(sql, ids);
    await sql("DELETE FROM boxes WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(ids));
  }

  /** These items in the same order, without those that aren't here. */
  async items(ids, sql = this.read) {
    if (ids.length === 0) return [];
    const found = new Map((await sql("SELECT id, item FROM boxes WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(ids))).map(({ id, item }) => [id, { id, ...this.vault.open(`item ${id}`, item) }]));
    return ids.map((id) => found.get(id)).filter(Boolean);
  }

  /**
   * @param parts For a long text, which part to show instead of its beginning.
   * @param words What was searched for, which finds the part when [parts] doesn't have it.
   */
  async shown(items, parts = new Map(), most = SHOWN, words = []) {
    const [links, layers] = [await this.links(), await this.layers()];
    const others = new Map((await this.items([...new Set(items.flatMap((item) => neighbours(links, item.id)))])).map((item) => [item.id, item]));
    return items.map((item) => {
      const long = item.text.length > most;
      return {
        id: item.id, kind: item.kind, title: item.title ?? undefined,
        text: long ? partsOf(item.text)[parts.get(item.id)] ?? partWith(words, item.text) ?? item.text.slice(0, most) : item.text, onlyPart: long || undefined, addedBy: item.source ?? "the owner", categories: layers.placesOf(item.id),
        saved: new Date(item.created).toISOString().slice(0, 10), updated: new Date(item.updated).toISOString().slice(0, 10),
        linkedTo: neighbours(links, item.id).map((id) => others.get(id)).filter(Boolean).sort((one, other) => one.created - other.created)
          .map((other) => ({ id: other.id, text: called(other) })),
      };
    });
  }
}

const called = ({ title, text }) => title ?? (text.length > 200 ? `${text.slice(0, 200)}…` : text);

/** How close the best of [parts] is, and which one. The first of them is at [from] in [places]. */
function closest(asked, places, from, parts) {
  let near = -1, part = 0;
  const size = asked.length;
  for (let one = 0; one < parts; one++) {
    const start = (from + one) * size;
    let product = 0, mine = 0, theirs = 0;
    for (let at = 0; at < size; at++) {
      const a = asked[at], b = places[start + at];
      product += a * b;
      mine += a * a;
      theirs += b * b;
    }
    const here = mine && theirs ? product / Math.sqrt(mine * theirs) : -1;
    if (here > near) [near, part] = [here, one];
  }
  return { near, part };
}

/** The first of the parts of [text] with the most of these words, or undefined when none has any. */
function partWith(words, text) {
  if (words.length === 0) return undefined;
  let best, most = 0;
  for (const part of partsOf(text)) {
    const here = new Set(wordsOf(part));
    const shared = words.filter((word) => here.has(word)).length;
    if (shared > most) [best, most] = [part, shared];
  }
  return best;
}

const coded = (place) => Buffer.from(place.buffer, place.byteOffset, place.length).toString("base64");
const hex = (bytes) => Buffer.from(bytes).toString("hex");
const pair = (link) => JSON.stringify([...link].sort());
const neighbours = (links, id) => links.filter((link) => link.includes(id)).map(([one, other]) => (one === id ? other : one));

/** Rows as ordinary objects, by the names of their columns. */
const plain = ({ rows, columns }) => rows.map((row) => Object.fromEntries(columns.map((column, at) => [column, row[at]])));
