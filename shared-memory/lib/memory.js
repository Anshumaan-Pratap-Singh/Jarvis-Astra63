import { createHash } from "node:crypto";
import { Files } from "./files.js";
import { Layers } from "./layers.js";
import { arrangeAsOnPhone, copyFirst, handOver, settle, tell, tooMany, withoutMemory } from "./main.js";
import { meaning, MODEL, partsOf } from "./meaning.js";
import { Moved, OtherPhone, Refused } from "./refused.js";
import { holdsSecret } from "./secrets.js";
import { brainOf, lookedAt, nameOf } from "./seen.js";
import { isPass, isSecret, passFor, stepOf } from "./codes.js";
import { closedWith, keyOfPage, lockOf, openedWith, Vault } from "./vault.js";
import { wordsOf } from "./words.js";

const MOST_WAITING = 500;
const MOST_ASKED = 50;

/** How many orders about categories may wait. */
const MOST_ORDERS = 1_000;

/** How often it is written down that the phone was here. It asks every few seconds, and the free plan counts writes. */
const SEEN_MS = 60_000;

/** How much of a long note comes with a search. The rest is read with its id. */
const SHOWN = 900;

/** How much a match in words adds to closeness in meaning. Chosen on the exams in core/src/test. */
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
const LONGEST = 2_000;

/** What the phone takes: a fact is a sentence, and a note may be long. */
const LONGEST_FACT = 300;
const LONGEST_CHANGE = 20_000;

/** How much text one reply to the owner's PC holds. Vercel turns away anything over 4.5 MB. */
const MOST_AT_ONCE = 1_000_000;
const MOST_CHANGES = 20_000;

/** How many memories one shelf holds, and how many may stand beside the shelves before they are put on one. */
const ON_A_SHELF = 250;
const BESIDE = 100;

/** The page is slow with more, and a reply may not be larger than 4.5 MB. */
const MOST_SEEN = 1_500;

/** How long the page that lasts stays open without asking the server anything, how many wrong codes it takes, and how long it is shut then. */
const SIGNED_IN_MS = 30 * 60_000;
const WRONG_CODES = 5;
const SHUT_MS = 15 * 60_000;
const LONGEST_SHUT_MS = 86_400_000;

/** Who did what the owner did on the page that lasts. No AI may be called that. The app knows this name too. */
export const SITE = "Your website";

/** How long the owner can put back what was changed or deleted, other than on the phone. */
const PAST_MS = 30 * 86_400_000;

// Only ids, times of use and the names of the guests can be read here. Everything else is locked, see vault.js.
// `added` is 1 for what another AI added and the phone hasn't taken yet, and 2 for what the PC changed.
// `shelves` holds what a search needs of many memories in one box, because opening one large box is far quicker than opening
// thousands. `shelf` says on which one a memory stands. A shelf is thrown away as soon as anything on it changes.
// `changes` holds what the PC did, in order, until the phone has dealt with it.
// `requests` holds what other AIs want forgotten or changed, until the phone has done it or the owner has answered there.
// `orders` holds what they did to the categories, in order, until the phone has done it too.
// `pictures` holds what can be looked at: pictures, sketches and the pages of PDFs, each page with its place in the file.
// `files` holds the files that the owner put here, and `pieces` what is in them, see files.js.
// `doors` holds what the owner did to the keys of AIs on the page that lasts, in order, until the phone has taken it over.
// `past` holds what a memory was before an AI or the owner on that page changed or deleted it, for 30 days.
const SCHEMA = [
  `CREATE TABLE IF NOT EXISTS boxes(id TEXT PRIMARY KEY, mark TEXT, added INTEGER NOT NULL, item BLOB NOT NULL, finding BLOB NOT NULL, places BLOB, model TEXT)`,
  "CREATE TABLE IF NOT EXISTS pages(name TEXT PRIMARY KEY, box BLOB NOT NULL)",
  "CREATE TABLE IF NOT EXISTS keys(hash TEXT PRIMARY KEY, name TEXT NOT NULL, may_add INTEGER NOT NULL, used INTEGER)",
  "CREATE TABLE IF NOT EXISTS changes(at INTEGER PRIMARY KEY AUTOINCREMENT, box BLOB NOT NULL)",
  "CREATE TABLE IF NOT EXISTS shelves(id TEXT PRIMARY KEY, box BLOB NOT NULL)",
  "CREATE TABLE IF NOT EXISTS requests(id TEXT PRIMARY KEY, box BLOB NOT NULL)",
  "CREATE TABLE IF NOT EXISTS orders(at INTEGER PRIMARY KEY AUTOINCREMENT, id TEXT NOT NULL, box BLOB NOT NULL)",
  "CREATE TABLE IF NOT EXISTS pictures(id TEXT NOT NULL, page INTEGER NOT NULL, mark TEXT NOT NULL, box BLOB NOT NULL, PRIMARY KEY(id, page))",
  // Until version 4.1 an AI could get a link here that opened everything for an hour without a code.
  "DROP TABLE IF EXISTS views",
  "CREATE TABLE IF NOT EXISTS files(id TEXT PRIMARY KEY, done INTEGER NOT NULL, at INTEGER NOT NULL, size INTEGER NOT NULL, box BLOB NOT NULL)",
  "CREATE TABLE IF NOT EXISTS pieces(id TEXT NOT NULL, number INTEGER NOT NULL, box BLOB NOT NULL, PRIMARY KEY(id, number))",
  "CREATE TABLE IF NOT EXISTS doors(at INTEGER PRIMARY KEY AUTOINCREMENT, id TEXT NOT NULL, box BLOB NOT NULL)",
  "CREATE TABLE IF NOT EXISTS past(id TEXT PRIMARY KEY, item TEXT NOT NULL, what TEXT NOT NULL, at INTEGER NOT NULL, box BLOB NOT NULL)",
  // Everything as it was at some moments, see main.js.
  "CREATE TABLE IF NOT EXISTS copies(at INTEGER NOT NULL, part INTEGER NOT NULL, count INTEGER NOT NULL, why TEXT NOT NULL, box BLOB NOT NULL, PRIMARY KEY(at, part))",
  // What one browser of the owner passes to another, locked so that only that one can open it.
  "CREATE TABLE IF NOT EXISTS handed(id TEXT PRIMARY KEY, at INTEGER NOT NULL, box TEXT NOT NULL)",
];

/**
 * Added since the first release. For `keys`: what its vault key goes behind, that key once it is there, and whether it is the
 * owner's PC (1) or a phone that was let in on the page that lasts (2). A key that opens the page that lasts also has the secret of the authenticator app, locked with the key itself,
 * how many wrong codes came since the last right one, until when none is taken, and the step of the last right one.
 */
const LATER = { keys: ["lock BLOB", "vault BLOB", "device INTEGER NOT NULL DEFAULT 0", "codes BLOB", "wrong INTEGER NOT NULL DEFAULT 0", "shut INTEGER NOT NULL DEFAULT 0", "step INTEGER NOT NULL DEFAULT 0"], boxes: ["shelf TEXT"] };

/** So long can a new browser fetch what was passed to it. */
const HANDED_MS = 5 * 60_000;

/** Until version 3 everything was readable, in these tables. */
const READABLE = ["items", "words", "links", "places", "members", "topics"];

const secretIn = (key, box) => openedWith(keyOfPage(key), "codes", box).toString();
const signedIn = (secret, missed) => ({ state: "in", pass: passFor(secret, Date.now() + SIGNED_IN_MS), missed });

/** The owner's database, which nobody can read without a key. */
export class SharedMemory {
  /**
   * @param database A client from libSQL.
   * @param model Search by meaning, or null where it isn't available.
   */
  constructor(database, model = meaning) {
    this.database = database;
    this.model = model;
    // Shelves as they are stored, so still locked, by their ids. It saves fetching them for each search.
    this.shelves = new Map();
    this.seen = 0;
  }

  /**
   * Opens it with the phone's key. The first time, whatever was readable is locked or deleted.
   *
   * @param afresh The owner wants the memories of another phone deleted, which is the only way for this one to get in then.
   */
  async forPhone(key, afresh = false) {
    const memories = new Memories(this, Vault.ofPhone(key));
    await this.prepared();
    // Once for each time that the server wakes up is enough.
    if (this.checked !== memories.vault.mark("phone")) await memories.lockUp(afresh);
    this.checked = memories.vault.mark("phone");
    await this.letIn(memories.vault);
    if (Date.now() - this.seen > SEEN_MS) {
      await memories.write(memories.read, "seen", Date.now());
      this.seen = Date.now();
    }
    return memories;
  }

  /**
   * Whose key this is, or null. `memories` is null until the phone has been here since the key was first used. A key that
   * opens the page that lasts gets nobody in here, because the code would be worth nothing otherwise.
   */
  async forGuest(key, hash, device = false) {
    const [guest] = await this.read("UPDATE keys SET used = ? WHERE hash = ? AND device = ? AND codes IS NULL RETURNING name, may_add, lock, vault", Date.now(), hash, Number(device));
    if (!guest) return null;
    if (!guest.lock) await this.read("UPDATE keys SET lock = unhex(?) WHERE hash = ?", hex(lockOf(key)), hash);
    return { name: guest.name, mayAdd: guest.may_add === 1, memories: guest.vault ? new Memories(this, Vault.ofGuest(key, guest.vault)) : null };
  }

  /** Who stands before the page that lasts, or null if the phone never made this key or has taken it back. */
  async forPage(key, hash, pass) {
    const [guest] = await this.read("SELECT used, lock, vault, codes, wrong, shut FROM keys WHERE hash = ? AND device = 0", hash);
    if (!guest) return null;
    if (!guest.lock) await this.read("UPDATE keys SET lock = unhex(?) WHERE hash = ?", hex(lockOf(key)), hash);
    if (!guest.codes) return { state: guest.used !== null ? "taken" : guest.vault ? "new" : "waiting" };
    const secret = secretIn(key, guest.codes);
    if (!isPass(secret, pass)) return { state: "code", ...(guest.shut > Date.now() && { shut: guest.shut }) };
    if (!guest.vault) return { state: "waiting" };
    await this.read("UPDATE keys SET used = ? WHERE hash = ? AND coalesce(used, 0) < ?", Date.now(), hash, Date.now() - SEEN_MS);
    return { state: "in", pass: passFor(secret, Date.now() + SIGNED_IN_MS), memories: new Memories(this, Vault.ofGuest(key, guest.vault)) };
  }

  /** Puts a code before the page, once the owner has shown that their app gives the right one. It can't be replaced later. */
  async protect(key, hash, secret, code) {
    const step = isSecret(secret) ? stepOf(secret, code, 0) : null;
    if (step === null) return { state: "new", wrong: true };
    const [done] = await this.read("UPDATE keys SET codes = unhex(?), step = ? WHERE hash = ? AND device = 0 AND codes IS NULL AND used IS NULL RETURNING hash", hex(closedWith(keyOfPage(key), "codes", Buffer.from(secret))), step, hash);
    return done ? signedIn(secret, 0) : { state: "taken" };
  }

  /** Takes a code. Each wrong one is counted before the next is looked at, so guessing many at once doesn't help. */
  async enter(key, hash, code) {
    return this.whole(async (sql) => {
      const [guest] = await sql("SELECT codes, wrong, shut, step FROM keys WHERE hash = ? AND device = 0 AND codes IS NOT NULL", hash);
      if (!guest) return null;
      if (guest.shut > Date.now()) return { state: "code", shut: guest.shut };
      const secret = secretIn(key, guest.codes);
      const step = stepOf(secret, code, guest.step);
      if (step !== null) {
        await sql("UPDATE keys SET wrong = 0, shut = 0, step = ? WHERE hash = ?", step, hash);
        return signedIn(secret, guest.wrong);
      }
      const wrong = guest.wrong + 1;
      const shut = wrong % WRONG_CODES ? 0 : Date.now() + Math.min(SHUT_MS * 2 ** Math.min(wrong / WRONG_CODES - 1, 10), LONGEST_SHUT_MS);
      await sql("UPDATE keys SET wrong = ?, shut = ? WHERE hash = ?", wrong, shut, hash);
      return { state: "code", wrong: true, ...(shut && { shut }) };
    });
  }

  /** Keeps what a browser that is signed in passes to a new one, for a few minutes. */
  async hand(id, box) {
    await this.whole(async (sql) => {
      await sql("DELETE FROM handed WHERE at < ?", Date.now() - HANDED_MS);
      await sql("INSERT OR REPLACE INTO handed(id, at, box) VALUES(?, ?, ?)", id, Date.now(), box);
    });
  }

  /** What was passed to this browser, or undefined. */
  async handed(id) {
    return (await this.read("SELECT box FROM handed WHERE id = ? AND at > ?", id, Date.now() - HANDED_MS))[0]?.box;
  }

  /** The memories, for the owner's PC, or null. It has a key of its own, which the phone gave it. */
  async forDevice(key, hash) {
    const device = await this.forGuest(key, hash, true);
    if (device && !device.memories) throw new Refused("Open Jarvis on the phone first.");
    return device?.memories ?? null;
  }

  /** The memories, for a phone that the owner let in on the page that lasts, or null. */
  async forOtherPhone(key, hash) {
    const phone = await this.forGuest(key, hash, 2);
    if (!phone?.memories) return null;
    await this.letIn(phone.memories.vault);
    if (Date.now() - this.seen > SEEN_MS) {
      await phone.memories.write(phone.memories.read, "seen", Date.now());
      this.seen = Date.now();
    }
    return phone.memories;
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
    for (const [table, columns] of Object.entries(LATER)) {
      const here = (await this.database.execute(`SELECT * FROM ${table} LIMIT 0`)).columns;
      for (const column of columns.filter((one) => !here.includes(one.split(" ")[0]))) {
        // Two instances may start at the same moment, and then the other one has added it.
        await this.database.execute(`ALTER TABLE ${table} ADD COLUMN ${column}`).catch((error) => {
          if (!/duplicate column/i.test(error.message)) throw error;
        });
      }
    }
    await this.database.execute("CREATE INDEX IF NOT EXISTS boxes_shelf ON boxes(shelf)");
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
 * The owner's memories and notes.
 *
 * Once the phone has handed them over (see main.js), the copy here is the real one. Until then the phone decides what is
 * true: each sync replaces its whole side, so whatever was forgotten there goes from here too, and an addition waits here
 * until the phone has taken it.
 */
class Memories {
  constructor(shared, vault) {
    this.shared = shared;
    this.vault = vault;
    this.files = new Files(shared, vault);
  }

  /** Whether the copy here is the real one. It never goes back to the phone. */
  async isMain(sql = this.read) {
    this.shared.main ||= (await sql("SELECT 1 FROM pages WHERE name = 'main'")).length > 0;
    return this.shared.main;
  }

  // ---- For the phone ----

  /** Locks what an older server left readable. Only additions are kept, because the phone sends the rest again. */
  async lockUp(afresh) {
    const old = (await this.shared.read("SELECT name FROM sqlite_master WHERE type = 'table'")).map((table) => table.name).filter((name) => READABLE.includes(name));
    if (old.includes("items")) {
      await this.shared.whole(async (sql) => {
        const added = await sql("SELECT id, text, source, created, updated FROM items WHERE source IS NOT NULL");
        const links = (await sql("SELECT first, second FROM links")).map(({ first, second }) => [first, second]);
        await this.insert(sql, added.map((item) => ({ ...item, kind: "note" })), 1);
        if (added.length) await this.write(sql, "waiting", links.filter((link) => link.some((id) => added.some((item) => item.id === id))));
        for (const table of old) await sql(`DROP TABLE ${table}`);
      });
    }
    // A phone that was set up anew has another key and may be empty, while this may be the only copy that is left.
    const [page] = await this.shared.read("SELECT name, box FROM pages LIMIT 1");
    if (page) {
      try {
        this.vault.open(page.name, page.box);
      } catch {
        // No phone may delete the real copy, and this one needs a key from the page.
        if (await this.isMain()) throw new Moved();
        if (!afresh) throw new OtherPhone();
        await this.shared.whole(async (sql) => {
          for (const table of ["copies", "boxes", "pages", "changes", "shelves", "requests", "orders", "pictures", "files", "pieces", "doors", "past"]) await sql(`DELETE FROM ${table}`);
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
   * @param gone What was forgotten on the phone, so that the PC can tell it from what the phone lost.
   * @param made The links that Jarvis made by himself.
   * @param settled The changes from the PC that the phone has dealt with.
   * @param answered The requests that the owner has said yes or no to, and the orders that the phone has dealt with.
   * @param site Whether this phone does what the owner did on the page that lasts, as from preview 50 on.
   * @param layers The categories, see layers.js. A phone from before 0.4.6, preview 32 doesn't send them.
   */
  async compare({ all, links, keys, topics, taken, fresh, gone: forgotten, made, settled = [], answered = [], layers, site }) {
    let missing;
    await this.shared.whole(async (sql) => {
      if (settled.length) await sql("DELETE FROM changes WHERE at IN (SELECT value FROM json_each(?))", JSON.stringify(settled));
      if (answered.length) for (const table of ["requests", "orders", "doors"]) await sql(`DELETE FROM ${table} WHERE id IN (SELECT value FROM json_each(?))`, JSON.stringify(answered));
      if (layers) await this.write(sql, "layers", layers);
      await this.write(sql, "site", site === true);
      const changes = await this.changes(sql);
      const open = new Set(changes.map(changed).filter(Boolean));
      const here = new Map((await sql("SELECT id, mark, added FROM boxes")).map((box) => [box.id, box]));
      const sent = new Set(all.map(([id]) => id));
      // An addition only goes once the phone says that it has dealt with it.
      const gone = [...here.values()].filter((box) => !sent.has(box.id) && !open.has(box.id) && (box.added !== 1 || taken.includes(box.id))).map((box) => box.id);
      const waiting = new Set([...here.values()].filter((box) => box.added && !sent.has(box.id) && !gone.includes(box.id)).map((box) => box.id));
      // An old text must not stay behind while the new one is on its way.
      // What the PC changed stays as it is there, until the phone has seen it.
      missing = all.filter(([id, hash]) => !open.has(id) && (here.get(id)?.mark !== this.vault.mark(hash) || here.get(id).added)).map(([id]) => id);
      if (gone.length) await sql("DELETE FROM pictures WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(gone));
      await this.remove(sql, [...gone, ...missing.filter((id) => here.has(id))]);

      const isHere = (id) => sent.has(id) || waiting.has(id);
      // A link to an addition stays for as long as the addition waits.
      const kept = [...(await this.page(sql, "waiting", [])), ...(await this.page(sql, "links", []))].filter((link) => link.some((id) => waiting.has(id)));
      const joined = new Set([...links, ...kept].filter(([one, other]) => one !== other && isHere(one) && isHere(other)).map(pair));
      const written = [await this.write(sql, "links", rejoined(joined, changes))];
      await sql("DELETE FROM pages WHERE name = 'waiting'");
      if (topics) written.push(await this.write(sql, "topics", topics));
      if (made) written.push(await this.write(sql, "made", made));
      if (forgotten) written.push(await this.write(sql, "gone", forgotten));
      await this.write(sql, "awaited", missing);
      if (written.includes(true) || settled.length || gone.length || missing.length) await this.stamp(sql);

      // What was asked for and not done, or forgotten on the phone since, can't be put back either.
      const same = all.map(([id]) => id).filter((id) => !missing.includes(id));
      if (answered.length) await sql("DELETE FROM past WHERE id IN (SELECT value FROM json_each(?)) AND item IN (SELECT value FROM json_each(?))", JSON.stringify(answered), JSON.stringify(same));
      if (gone.length) await sql("DELETE FROM past WHERE what = 'changed' AND item IN (SELECT value FROM json_each(?))", JSON.stringify(gone));
      await sql("DELETE FROM past WHERE at < ?", Date.now() - PAST_MS);

      const allowed = this.withDoors(keys, await this.doors(sql));
      await sql("DELETE FROM keys WHERE hash NOT IN (SELECT value FROM json_each(?))", JSON.stringify(allowed.map((key) => key.hash)));
      for (const key of allowed) {
        await sql(`INSERT INTO keys(hash, name, may_add, device) VALUES(?, ?, ?, ?) ON CONFLICT(hash) DO UPDATE SET name = excluded.name, may_add = excluded.may_add, device = excluded.device
          WHERE name <> excluded.name OR may_add <> excluded.may_add OR device <> excluded.device`, key.hash, key.name, key.mayAdd ? 1 : 0, key.device ? 1 : 0);
      }
      if (fresh) await sql("UPDATE keys SET vault = unhex(?), lock = unhex(?) WHERE hash = ?", hex(this.vault.behind(lockOf(fresh.key))), hex(lockOf(fresh.key)), fresh.hash);
    });
    return { missing, ...(await this.news()) };
  }

  /**
   * Everything that the phone last sent, for one that was set up anew with the key that it had. Changes nothing. What the PC
   * and other AIs did since comes with [news] as always, or here with [also]. As much as fits comes at once, and `next` says where to go on.
   */
  async back(from, also = false) {
    const rest = (await this.shared.read("SELECT id FROM boxes WHERE (added = 0 OR ?) AND id > ? ORDER BY id", also ? 1 : 0, from)).map((box) => box.id);
    const items = [];
    let size = 0;
    for (let at = 0; at < rest.length && size < MOST_AT_ONCE; at += 20) {
      const some = await this.items(rest.slice(at, at + 20));
      items.push(...some);
      size += some.reduce((sum, item) => sum + weight(item), 0);
    }
    const last = items.at(-1)?.id;
    const page = (name) => this.page(this.read, name, []);
    return {
      items, next: last !== undefined && last !== rest.at(-1) ? last : undefined,
      ...(from === "" && { links: await page("links"), made: await page("made"), topics: await page("topics"), gone: await page("gone"), layers: await this.page(this.read, "layers", null) }),
    };
  }

  /** The words of what [compare] asked for, in as many goes as the phone needs. */
  async take(items) {
    await this.shared.whole(async (sql) => {
      // The PC may have changed one of them since the phone was asked for it.
      const open = new Set((await this.changes(sql)).map(changed));
      const fine = items.filter((item) => !open.has(item.id));
      await this.remove(sql, fine.map((item) => item.id));
      await this.insert(sql, fine, 0);
      await this.stamp(sql);
    });
    return {};
  }

  /**
   * What can be looked at on the phone: `[id, state, pages]` for each picture, PDF and sketch, where the state changes when it
   * looks different. Whatever isn't in it goes from here. The reply names those that the phone must send with [takePictures].
   */
  async comparePictures(all) {
    return this.shared.whole(async (sql) => {
      if (await this.isMain(sql)) all = [...all, ...(await this.picturesElsewhere(sql, new Set(all.map(([id]) => id))))];
      const wanted = new Map(all.map(([id, state, pages]) => [id, { mark: this.vault.mark(`${id} ${state}`), pages }]));
      const here = await sql("SELECT id, mark, count(*) AS pages FROM pictures GROUP BY id, mark");
      const old = here.filter((one) => wanted.get(one.id)?.mark !== one.mark);
      if (old.length) {
        await sql("DELETE FROM pictures WHERE EXISTS (SELECT 1 FROM json_each(?) WHERE value->>0 = pictures.id AND value->>1 = pictures.mark)", JSON.stringify(old.map((one) => [one.id, one.mark])));
      }
      await this.write(sql, "pictures", all);
      const whole = new Set(here.filter((one) => wanted.get(one.id)?.mark === one.mark && one.pages === wanted.get(one.id).pages).map((one) => one.id));
      return { missing: [...wanted.keys()].filter((id) => !whole.has(id)) };
    });
  }

  /** Those that this phone doesn't have, but that a memory still needs. */
  async picturesElsewhere(sql, sent) {
    const others = (await this.page(sql, "pictures", [])).filter(([id]) => !sent.has(id));
    const away = new Set(await withoutMemory(sql, this, others.map(([id]) => id)));
    const whole = new Map((await sql("SELECT id, mark, count(*) AS pages FROM pictures GROUP BY id, mark")).map((one) => [`${one.id} ${one.mark}`, one.pages]));
    // One that never arrived whole can't be asked of a phone that doesn't have it.
    return others.filter(([id, state, pages]) => !away.has(id) && whole.get(`${id} ${this.vault.mark(`${id} ${state}`)}`) === pages);
  }

  async takePictures(pictures) {
    await this.shared.whole(async (sql) => {
      const known = new Map((await this.page(sql, "pictures", [])).map(([id, state, pages]) => [id, { state, pages }]));
      for (const { id, state, page, data } of pictures) {
        // It may have gone or changed meanwhile.
        if (known.get(id)?.state !== state || page >= known.get(id).pages) continue;
        const box = closedWith(this.vault.keyFor(`${id} ${state}`), `picture ${id} ${page}`, Buffer.from(data, "base64"));
        await sql("INSERT OR REPLACE INTO pictures VALUES(?, ?, ?, unhex(?))", id, page, this.vault.mark(`${id} ${state}`), hex(box));
      }
    });
    return {};
  }

  // ---- For the owner's PC ----

  /**
   * What the owner did on the PC. The phone decides what becomes of it, so it waits here in order. AIs see it at once.
   *
   * Each is one of `{ put, base }`, `{ drop, base }`, `{ link, made }` and `{ unlink }`. `base` is the hash of what the PC
   * had before, so that the phone can tell whether it was changed there too.
   */
  async change(changes, how = { by: "your PC", once: true }) {
    await this.shared.whole((sql) => this.changeIn(sql, changes, how));
    return {};
  }

  async changeIn(sql, changes, how) {
    if (await this.isMain(sql)) return settle(sql, this, changes, how);
    await this.known(sql);
    if ((await sql("SELECT count(*) AS n FROM changes"))[0].n + changes.length > MOST_CHANGES) throw new Refused("Too much is waiting for the owner's phone.");
    await sql("INSERT INTO changes(box) SELECT unhex(value) FROM json_each(?)", JSON.stringify(changes.map((change) => hex(this.vault.close("change", change)))));
    const last = new Map(changes.filter(changed).map((change) => [changed(change), change]));
    await this.remove(sql, [...last.keys()]);
    await this.insert(sql, [...last.values()].filter((change) => change.put).map(({ put: { hash, ...item } }) => item), 2);
    if (changes.some((change) => change.link || change.unlink)) await this.write(sql, "links", rejoined(new Set((await this.page(sql, "links", [])).map(pair)), changes));
    await this.stamp(sql);
  }

  /**
   * What the PC should have, as the phone last told it. `have` holds an id and a hash for each item that the PC knows from here.
   *
   * `gone` was forgotten on the phone. `lost` is here no more without having been forgotten, so the PC should send it again.
   * `open` is still being settled, so the PC leaves it alone.
   */
  async mirror({ since, have }, phone = false) {
    // Nearly always nothing is new, and then this is all it costs.
    const stamp = await this.page(this.read, "stamp", null);
    const also = phone ? await this.forItsScreen() : {};
    if (stamp && stamp === since) return { stamp, ...also };
    return this.shared.whole(async (sql) => {
      await this.known(sql);
      const stamp = await this.page(sql, "stamp", null);
      const here = new Map((await sql("SELECT id, mark, added FROM boxes")).map((box) => [box.id, box]));
      const open = new Set((await this.changes(sql)).map(changed).filter(Boolean));
      for (const id of await this.page(sql, "awaited", [])) if (here.get(id)?.added !== 0) open.add(id);
      const forgotten = new Set(await this.page(sql, "gone", []));
      const known = new Map(have);
      const news = [...here.values()].filter((box) => box.added === 0 && !open.has(box.id) && (!known.has(box.id) || this.vault.mark(known.get(box.id)) !== box.mark));
      const items = [];
      let size = 0;
      for (let from = 0; from < news.length && size < MOST_AT_ONCE; from += 50) {
        for (const { id, item } of await sql("SELECT id, item FROM boxes WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(news.slice(from, from + 50).map((box) => box.id)))) {
          const opened = { id, ...this.vault.open(`item ${id}`, item) };
          if (size && size + weight(opened) > 3 * MOST_AT_ONCE) continue;
          items.push(opened);
          size += weight(opened);
        }
      }
      const away = [...known.keys()].filter((id) => !here.has(id) && !open.has(id));
      return {
        stamp, more: items.length < news.length, items, gone: away.filter((id) => forgotten.has(id)), lost: away.filter((id) => !forgotten.has(id)), open: [...open],
        links: await this.page(sql, "links", []), made: await this.page(sql, "made", []), topics: await this.page(sql, "topics", []),
        ...(phone && { layers: await this.page(sql, "layers", null) }), ...also,
      };
    });
  }

  // ---- For the owner's phone, once the copy here is the real one ----

  handOver = (all) => handOver(this, all);
  arrangeAsOnPhone = (layers) => arrangeAsOnPhone(this, layers);

  /** Whether anything is new since [stamp], for a phone where nothing has happened either. */
  async peek(stamp) {
    return { same: (await this.page(this.read, "stamp", null)) === stamp, ...(await this.forItsScreen()) };
  }

  /** The keys of AIs, what waits for the owner's yes, and what AIs did since the phone was last here. */
  async forItsScreen() {
    const done = await this.page(this.read, "done", []);
    if (done.length) await this.shared.whole((sql) => this.write(sql, "done", []));
    return {
      done, requests: await this.requests(this.read),
      keys: (await this.shared.read("SELECT hash, name, may_add, used FROM keys WHERE device = 0 ORDER BY name COLLATE NOCASE")).map((key) => ({ hash: key.hash, name: key.name, mayAdd: key.may_add === 1, used: key.used })),
    };
  }

  /** The topics that the phone found. Nobody else looks for any. */
  async group(topics) {
    await this.shared.whole(async (sql) => { if (await this.write(sql, "topics", topics)) await this.stamp(sql); });
    return {};
  }

  /** Gives or takes a key, as the phone says. `key` is there when the phone has just made it. */
  async doorFromPhone({ op, hash, name, mayAdd, key }) {
    const device = op === "pc" ? 1 : 0;
    await this.shared.whole(async (sql) => {
      if (op === "shut") return sql("DELETE FROM keys WHERE hash = ? AND device < 2", hash);
      if (op === "allow") return sql("UPDATE keys SET may_add = ? WHERE hash = ? AND device = 0", mayAdd ? 1 : 0, hash);
      // There is one PC, and it gets a new key each time.
      if (device) await sql("DELETE FROM keys WHERE device = 1");
      if (key) await sql("INSERT OR REPLACE INTO keys(hash, name, may_add, device, lock, vault) VALUES(?, ?, ?, ?, unhex(?), unhex(?))", hash, name, mayAdd ? 1 : 0, device, hex(lockOf(key)), hex(this.vault.behind(lockOf(key))));
    });
    return {};
  }

  async known(sql) {
    if ((await sql("SELECT 1 FROM pages WHERE name = 'links'")).length === 0) throw new Refused("The phone hasn't sent anything yet.");
  }

  async changes(sql) {
    return (await sql("SELECT at, box FROM changes ORDER BY at")).map(({ at, box }) => ({ at, ...this.vault.open("change", box) }));
  }

  /** Another one after every change, so that the PC can ask often whether there is anything new. */
  stamp(sql) {
    return this.write(sql, "stamp", crypto.randomUUID());
  }

  // ---- For both ----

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

  /** What other AIs added that the phone hasn't taken yet, and when each was last here. Cheap enough to ask every few seconds. */
  async news() {
    // Without this page the phone has never told what it has, so it should.
    if ((await this.shared.read("SELECT 1 FROM pages WHERE name = 'links'")).length === 0) throw new Refused("Send everything first.");
    const added = (await this.shared.read("SELECT id, item FROM boxes WHERE added = 1")).map(({ id, item }) => ({ id, ...this.vault.open(`item ${id}`, item) }))
      .sort((one, other) => one.created - other.created || (one.id < other.id ? -1 : 1)).slice(0, 100);
    const links = added.length ? await this.links() : [];
    const changes = await this.waitingChanges();
    const requests = await this.requests(this.read);
    const orders = await this.orders(this.read);
    const doors = await this.doors(this.read);
    return {
      ...(doors.length && { doors }),
      ...(orders.length && { orders }),
      ...(requests.length && { requests }),
      ...(changes.length && { changes }),
      added: added.map(({ id, text, source, created }) => ({ id, text, source, created, links: neighbours(links, id) })),
      keys: await this.shared.read("SELECT hash, used FROM keys"),
    };
  }

  /** The oldest of what the PC did, as much as fits. The rest comes once these are settled. */
  async waitingChanges() {
    const changes = await this.changes(this.read);
    let size = 0;
    const end = changes.findIndex((change) => (size += weight(change.put)) > MOST_AT_ONCE);
    return end === -1 ? changes : changes.slice(0, Math.max(end, 1));
  }

  /** Leaves nothing behind, keys included. */
  async wipe() {
    await this.shared.whole(async (sql) => {
      for (const table of ["copies", "boxes", "pages", "keys", "handed", "changes", "shelves", "requests", "orders", "pictures", "files", "pieces", "doors", "past"]) await sql(`DELETE FROM ${table}`);
    });
    this.shared.seen = 0;
  }

  // ---- For other AIs ----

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

  /** What Jarvis has grouped, with his own short summary of each. */
  async topics() {
    const here = new Set((await this.shared.read("SELECT id FROM boxes")).map((box) => box.id));
    return (await this.page(this.read, "topics", [])).map(({ id, name, summary, members }) => ({ id, name, summary, memories: members.filter((member) => here.has(member)).length }))
      .filter((topic) => topic.memories > 0).sort((one, other) => other.memories - one.memories || one.name.localeCompare(other.name));
  }

  /** Everything in a topic, in full, with its links. Null when there is no such topic. */
  async topic(asked) {
    const topic = await this.topicCalled(asked);
    if (!topic) return null;
    const items = (await this.items(topic.members)).sort((one, other) => one.created - other.created);
    return { name: topic.name, summaryByJarvis: topic.summary, memories: await this.shown(items, new Map(), 4_000) };
  }

  /** The topic with this id or name, or else the one that shares most words with it. */
  async topicCalled(asked) {
    const topics = await this.page(this.read, "topics", []);
    const words = wordsOf(asked);
    return topics.find((one) => one.id === asked) ?? topics.find((one) => one.name.toLowerCase() === asked.trim().toLowerCase()) ??
      topics.map((one) => [one, wordsOf(one.name).filter((word) => words.includes(word)).length]).filter(([, shared]) => shared).sort((one, other) => other[1] - one[1])[0]?.[0];
  }

  /**
   * The ids of what may be found, or null when that is everything.
   *
   * @param topic One from [topicCalled].
   * @param from With [until], when it was first saved, or last changed when `by` is "changed".
   */
  async allowed({ topic, from, until, by }) {
    if (!topic && from === undefined && until === undefined) return null;
    const members = topic && new Set(topic.members);
    const { shelves, beside } = await this.everything();
    const times = new Map([...shelves, beside].flatMap(({ ids, updated, created }) => ids.map((id, at) => [id, by === "saved" ? created?.[at] : updated[at]])).filter(([id]) => id !== null && (!members || members.has(id))));
    // What was stored before the server kept this time beside the words only has it inside.
    const unknown = [...times].filter(([, time]) => time == null).map(([id]) => id);
    for (const { id, created } of await this.items(unknown)) times.set(id, created);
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

  async add(text, others, source) {
    if (text.length > LONGEST) throw new Refused(`Keep a memory to one idea, in ${LONGEST} characters or fewer.`);
    if (holdsSecret(text)) throw new Refused("Passwords, PINs and card numbers are never kept here.");
    const done = await this.shared.whole(async (sql) => {
      const main = await this.isMain(sql);
      const here = await sql("SELECT id, added FROM boxes");
      if (here.filter((box) => box.added === 1).length >= MOST_WAITING) throw new Refused("Too many additions are waiting for the owner's phone. Ask the owner to open Jarvis.");
      const mark = this.vault.mark(text.toLowerCase());
      const { shelves, beside } = await this.everything(sql);
      const same = [...shelves, beside].map(({ ids, same }) => ids[same.indexOf(mark)]).find((id) => here.some((box) => box.id === id));
      if (same) return { id: same, known: true };
      const missing = others.find((other) => !here.some((box) => box.id === other));
      if (missing) throw new Refused(`There is no memory with the id ${missing}.`);
      const id = crypto.randomUUID();
      const now = Date.now();
      if (main) {
        await settle(sql, this, [{ put: { id, kind: "note", text, from: source, created: now, updated: now } }, ...others.map((other) => ({ link: [id, other] }))]);
        return { id, known: false };
      }
      await this.insert(sql, [{ id, kind: "note", text, source, created: now, updated: now }], 1);
      if (others.length) {
        const joined = new Set([...(await this.page(sql, "links", [])), ...others.map((other) => [id, other])].map(pair));
        await this.write(sql, "links", [...joined].sort().map((link) => JSON.parse(link)));
      }
      return { id, known: false };
    });
    if (!done.known) await this.placeNow(done.id);
    return done;
  }

  /** So that it is found by its meaning at once. */
  async placeNow(id) {
    const model = await this.shared.model();
    if (!model) return;
    // It is remembered already, so a failure here must not look as if it weren't. The next visit of a device places it.
    try {
      const [box] = await this.shared.read("SELECT item FROM boxes WHERE id = ?", id);
      if (box) await this.place(model, { id, box: box.item, ...this.vault.open(`item ${id}`, box.item) });
    } catch (error) {
      console.error("Not placed yet:", error?.code ?? error?.name);
    }
  }

  /**
   * Forgets all of these [ids] for an AI. When it is many, the owner is asked first.
   *
   * While the phone's copy is the real one, this only leaves word for the phone, and what comes of it arrives with a sync.
   * They are all left at once, so that it can count them.
   */
  async forget(ids, source) {
    return this.shared.whole(async (sql) => {
      const waiting = await this.requests(sql);
      // What was going to be changed goes now, so the change is no longer wanted.
      const changes = waiting.filter((one) => ids.includes(one.item) && one.text !== undefined).map((one) => one.id);
      await this.withdraw(sql, changes);
      const fresh = ids.filter((id) => !waiting.some((one) => one.item === id && one.text === undefined));
      if (await this.isMain(sql)) {
        const items = [];
        for (const id of fresh) items.push(await this.standing(sql, id));
        if (fresh.length && !(await tooMany(sql, this, source, fresh.length))) {
          await settle(sql, this, items.map((item) => ({ drop: item.id, was: hashed(item.text) })), { by: source });
          await tell(sql, this, source, { forgotten: fresh.length });
          return { left: 0, done: fresh.length, waiting: waiting.filter((one) => one.text === undefined).length };
        }
      }
      if (waiting.length - changes.length + fresh.length > MOST_ASKED) throw new Refused("Too much is waiting for the owner's phone. Ask the owner to open Jarvis.");
      for (const id of fresh) await this.leave(sql, await this.standing(sql, id), undefined, source);
      return { left: fresh.length, waiting: waiting.filter((one) => one.text === undefined).length + fresh.length };
    });
  }

  /**
   * Changes what a memory says for an AI, or leaves word for the phone to do it while the phone's copy is the real one.
   *
   * @param change Gets the words as they are, with what was asked before, and gives the new ones.
   */
  async edit(id, change, source) {
    const done = await this.shared.whole(async (sql) => {
      const item = await this.standing(sql, id);
      if (item.file) throw new Refused("The words of a file can't be changed. The owner can add a corrected file in Jarvis.");
      const waiting = await this.requests(sql);
      const before = waiting.filter((one) => one.item === id);
      if (before.some((one) => one.text === undefined)) throw new Refused("That memory is about to be forgotten, so it can't be changed.");
      // A second change before the phone was here goes on from the first.
      const now = before.at(-1)?.text ?? item.text;
      const text = change(now).trim();
      const most = item.kind === "fact" ? LONGEST_FACT : LONGEST_CHANGE;
      if (!text) throw new Refused("Nothing would be left of it. Use forget_memories if the owner wants it gone.");
      if (text.length > most) throw new Refused(`That would be longer than ${most} characters.`);
      if (holdsSecret(text)) throw new Refused("Passwords, PINs and card numbers are never kept here.");
      if (text === now) throw new Refused("It says that already.");
      if (waiting.length - before.length >= MOST_ASKED) throw new Refused("Too much is waiting for the owner's phone. Ask the owner to open Jarvis.");
      await this.withdraw(sql, before.map((one) => one.id));
      if (await this.isMain(sql)) {
        if (text === item.text) return { text, done: true };
        await this.recall(sql, item, "changed", source);
        await settle(sql, this, [{ put: { ...item, hash: undefined, text, updated: Math.max(Date.now(), item.updated + 1) }, was: hashed(item.text) }]);
        await tell(sql, this, source, { changed: 1 });
        return { text, done: true };
      }
      if (text !== item.text) await this.leave(sql, item, text, source);
      return { text };
    });
    if (done.done) await this.placeNow(id);
    return done;
  }

  async standing(sql, id) {
    const [box] = await sql("SELECT item FROM boxes WHERE id = ?", id);
    if (!box) throw new Refused(`There is no memory with the id ${String(id).slice(0, 80)}.`);
    return { ...this.vault.open(`item ${id}`, box.item), id };
  }

  async leave(sql, item, text, source) {
    const own = crypto.randomUUID();
    // The phone compares `was` with what it has, so that nothing else than was meant is changed or forgotten.
    const asked = { item: item.id, text, was: hashed(item.text), source, created: Date.now() };
    await sql("INSERT INTO requests VALUES(?, unhex(?))", own, hex(this.vault.close(`request ${own}`, asked)));
    await this.recall(sql, item, text === undefined ? "deleted" : "changed", source, own);
  }

  /** Takes back what an AI asked for, so that the phone never does it. */
  async withdraw(sql, ids, past = true) {
    if (ids.length) for (const table of past ? ["requests", "past"] : ["requests"]) await sql(`DELETE FROM ${table} WHERE id IN (SELECT value FROM json_each(?))`, JSON.stringify(ids));
  }

  /** Keeps what a memory is now, so that the owner can put it back. */
  async recall(sql, { hash, ...item }, what, by, own = crypto.randomUUID()) {
    const kept = { by, item, links: neighbours(await this.page(sql, "links", []), item.id), shelves: ((await this.layers(sql))?.shelves ?? []).filter((shelf) => shelf.members.includes(item.id)).map((shelf) => shelf.id) };
    await sql("INSERT INTO past VALUES(?, ?, ?, ?, unhex(?))", own, item.id, what, Date.now(), hex(this.vault.close(`past ${own}`, kept)));
  }

  // ---- The keys of AIs, which the owner can also give and take on the page that lasts, see control.js ----

  /** What the owner did there that the phone hasn't taken over yet, in order. */
  async doors(sql) {
    return (await sql("SELECT id, box FROM doors ORDER BY at")).map(({ id, box }) => ({ id, ...this.vault.open(`door ${id}`, box) }));
  }

  /** The phone's [keys] as they are once it has taken that over. */
  withDoors(keys, doors) {
    const all = new Map(keys.map((key) => [key.hash, key]));
    for (const { op, hash, name, mayAdd } of doors) {
      if (op === "shut") all.delete(hash);
      else if (op === "open") all.set(hash, { hash, name, mayAdd });
      else if (all.has(hash)) all.set(hash, { ...all.get(hash), mayAdd });
    }
    return [...all.values()];
  }

  async door(sql, order) {
    // Then the list here is the real one, and nobody has to take it over.
    if (await this.isMain(sql)) return;
    const id = crypto.randomUUID();
    await sql("INSERT INTO doors(id, box) VALUES(?, unhex(?))", id, hex(this.vault.close(`door ${id}`, order)));
  }

  /** What other AIs want done, the oldest first. */
  async requests(sql) {
    return (await sql("SELECT id, box FROM requests")).map(({ id, box }) => ({ id, ...this.vault.open(`request ${id}`, box) }))
      .sort((one, other) => one.created - other.created || (one.id < other.id ? -1 : 1));
  }

  // ---- Categories, for other AIs ----

  /** What other AIs did to the categories that the phone hasn't done yet, in order. */
  async orders(sql) {
    return (await sql("SELECT id, box FROM orders ORDER BY at")).map(({ id, box }) => ({ id, ...this.vault.open(`order ${id}`, box) }));
  }

  /** The categories as they are with every order, or null while the phone hasn't sent any. */
  async layers(sql = this.read) {
    const sent = await this.page(sql, "layers", null);
    return sent && new Layers(sent, await this.orders(sql));
  }

  async knownLayers(sql = this.read) {
    const layers = await this.layers(sql);
    if (!layers) throw new Refused("The categories haven't come from the owner's phone yet. They need Jarvis Test 0.4.6, preview 32 or newer, opened once with sharing on.");
    return layers;
  }

  async categories() {
    return (await this.knownLayers()).shown((await this.shared.read("SELECT id FROM boxes")).map((box) => box.id));
  }

  /** What is in one category, topic or subtopic, or what is not sorted when [asked] is null. A stretch of [limit] at a time. */
  async category(asked, from, limit) {
    const layers = await this.knownLayers();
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
   * Changes the categories at once, and leaves word for the phone to do the same.
   *
   * @param work Gets the categories, does something to them and returns the orders for it.
   */
  async arrange(work, source) {
    return this.shared.whole(async (sql) => {
      const layers = await this.knownLayers(sql);
      const here = new Set((await sql("SELECT id FROM boxes")).map((box) => box.id));
      const main = await this.isMain(sql);
      if (main) await copyFirst(sql, this);
      const { orders, ...done } = work(layers, (ids) => {
        const missing = ids.find((id) => !here.has(id));
        if (missing) throw new Refused(`There is no memory with the id ${missing.slice(0, 80)}.`);
      });
      if (main) {
        if (!(await this.write(sql, "layers", layers.stored()))) return done;
        await this.stamp(sql);
        const moved = orders.filter((order) => order.op === "put" || order.op === "off");
        if (source !== SITE) await tell(sql, this, source, { sorted: new Set(moved.flatMap((order) => order.ids)).size, arranged: orders.length - moved.length });
        return done;
      }
      if ((await sql("SELECT count(*) AS n FROM orders"))[0].n + orders.length > MOST_ORDERS) throw new Refused("Too much is waiting for the owner's phone. Ask the owner to open Jarvis.");
      for (const order of orders) {
        const id = crypto.randomUUID();
        await sql("INSERT INTO orders(id, box) VALUES(?, unhex(?))", id, hex(this.vault.close(`order ${id}`, { ...order, source, created: Date.now() })));
      }
      return done;
    });
  }

  // ---- The page, see page.js ----

  /** Everything that the page shows, of the newest memories. */
  async brain() {
    const pictures = await this.page(this.read, "pictures", []);
    const items = (await this.shared.read("SELECT id, item FROM boxes")).map(({ id, item }) => ({ id, ...this.vault.open(`item ${id}`, item) }))
      .sort((one, other) => other.updated - one.updated || (one.id < other.id ? -1 : 1)).slice(0, MOST_SEEN);
    return brainOf({ items, links: await this.links(), layers: await this.layers(), topics: await this.page(this.read, "topics", []), pictures: new Map(pictures.map(([id, , pages]) => [id, pages])) });
  }

  /** One of the pictures of a memory, counted from 0 through all of them. Null when there is no such memory. */
  async picture(id, number) {
    const [item] = await this.items([id]);
    if (!item) return null;
    const known = new Map((await this.page(this.read, "pictures", [])).map(([id, state, pages]) => [id, { state, pages }]));
    const all = lookedAt(item).filter((one) => known.has(one)).flatMap((one) => Array.from({ length: known.get(one).pages }, (_, page) => ({ one, page })));
    const wanted = all[number];
    const [row] = wanted ? await this.shared.read("SELECT box FROM pictures WHERE id = ? AND page = ?", wanted.one, wanted.page) : [];
    return { name: nameOf(item), count: all.length, picture: row && openedWith(this.vault.keyFor(`${wanted.one} ${known.get(wanted.one).state}`), `picture ${wanted.one} ${wanted.page}`, row.box) };
  }

  /** Whether everything works, in numbers and without a word of what is remembered. */
  async status() {
    const [counted] = await this.shared.read(`SELECT count(*) AS memories, coalesce(sum(added = 1), 0) AS additions, coalesce(sum(model IS NULL OR model <> ?), 0) AS unplaced,
      (SELECT count(*) FROM changes) AS changes, (SELECT count(*) FROM requests) AS requests, (SELECT count(*) FROM orders) AS orders, (SELECT count(*) FROM files WHERE done = 1) AS files FROM boxes`, MODEL);
    const seen = await this.page(this.read, "seen", null);
    const works = (await this.shared.model()) !== null, main = await this.isMain();
    return {
      memories: counted.memories, files: counted.files, topics: (await this.topics()).length,
      mainCopy: main ? "here, on the owner's website" : "on the phone",
      phoneLastHere: seen === null ? "not known" : new Date(seen).toISOString(),
      ...(main ? { waitingForTheOwnersYes: counted.requests } : { waitingForThePhone: { additions: counted.additions, changesFromThePc: counted.changes, requestsForTheOwner: counted.requests, changesToCategories: counted.orders } }),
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

  /** Leaves an unchanged page alone, which keeps far below the free plan's writes. */
  async write(sql, name, thing) {
    if (JSON.stringify(await this.page(sql, name, null)) === JSON.stringify(thing)) return false;
    await sql("INSERT OR REPLACE INTO pages VALUES(?, unhex(?))", name, hex(this.vault.close(name, thing)));
    return true;
  }

  links() {
    return this.page(this.read, "links", []);
  }

  async insert(sql, items, added) {
    if (items.length === 0) return;
    const rows = items.map(({ id, hash, ...item }) => {
      const finding = { words: wordsOf([item.title ?? "", item.text].join(" ")), updated: item.updated, created: item.created, same: this.vault.mark(item.text.toLowerCase()) };
      return [id, hash === undefined ? null : this.vault.mark(hash), added, hex(this.vault.close(`item ${id}`, item)), hex(this.vault.close(`finding ${id}`, finding))];
    });
    await sql("INSERT INTO boxes(id, mark, added, item, finding) SELECT value->>0, value->>1, value->>2, unhex(value->>3), unhex(value->>4) FROM json_each(?)", JSON.stringify(rows));
  }

  async remove(sql, ids) {
    if (ids.length === 0) return;
    await this.clear(sql, ids);
    await sql("DELETE FROM boxes WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(ids));
  }

  /** These items in the same order, without those that aren't here. */
  async items(ids) {
    if (ids.length === 0) return [];
    const found = new Map((await this.shared.read("SELECT id, item FROM boxes WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(ids))).map(({ id, item }) => [id, { id, ...this.vault.open(`item ${id}`, item) }]));
    return ids.map((id) => found.get(id)).filter(Boolean);
  }

  /**
   * @param parts For a long text, which part to show instead of its beginning.
   * @param words What was searched for, which finds the part when [parts] doesn't have it.
   */
  async shown(items, parts = new Map(), most = SHOWN, words = []) {
    const [links, layers] = [await this.links(), await this.layers()];
    const pictures = items.some((item) => lookedAt(item).length) ? new Map((await this.page(this.read, "pictures", [])).map(([id, , pages]) => [id, pages])) : new Map();
    const others = new Map((await this.items([...new Set(items.flatMap((item) => neighbours(links, item.id)))])).map((item) => [item.id, item]));
    return items.map((item) => {
      const long = item.text.length > most;
      return {
        id: item.id, kind: item.kind, title: item.title ?? undefined, from: item.file ? `a file (${item.file.toLowerCase()})` : undefined,
        text: long ? partsOf(item.text)[parts.get(item.id)] ?? partWith(words, item.text) ?? item.text.slice(0, most) : item.text, onlyPart: long || undefined, pictures: lookedAt(item).reduce((sum, one) => sum + (pictures.get(one) ?? 0), 0) || undefined, addedBy: item.source ?? item.from ?? "the owner", categories: layers?.placesOf(item.id),
        saved: new Date(item.created).toISOString().slice(0, 10), updated: new Date(item.updated).toISOString().slice(0, 10),
        linkedTo: neighbours(links, item.id).map((id) => others.get(id)).filter(Boolean).sort((one, other) => one.created - other.created)
          .map((other) => ({ id: other.id, text: called(other) })),
      };
    });
  }
}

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

/** What stands for an item where there is no room for all of it. */
const called = ({ title, text }) => title ?? (text.length > 200 ? `${text.slice(0, 200)}…` : text);

const coded = (place) => Buffer.from(place.buffer, place.byteOffset, place.length).toString("base64");
const hex = (bytes) => Buffer.from(bytes).toString("hex");
const hashed = (text) => createHash("sha256").update(text).digest("hex");
const pair = (link) => JSON.stringify([...link].sort());
/** About how many bytes an item takes in a reply. */
const weight = (item) => (item?.text.length ?? 0) * 3 + 400;

/** Which item a change is about, if it is about one. */
const changed = (change) => change.put?.id ?? change.drop;

/** [joined] after what the PC did to links, as sorted pairs. */
function rejoined(joined, changes) {
  for (const { link, unlink } of changes) {
    if (link) joined.add(pair(link));
    if (unlink) joined.delete(pair(unlink));
  }
  return [...joined].sort().map((link) => JSON.parse(link));
}

const neighbours = (links, id) => links.filter((link) => link.includes(id)).map(([one, other]) => (one === id ? other : one));

/** Rows as ordinary objects, by the names of their columns. */
const plain = ({ rows, columns }) => rows.map((row) => Object.fromEntries(columns.map((column, at) => [column, row[at]])));
