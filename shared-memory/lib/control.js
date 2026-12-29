import { createHash, randomBytes } from "node:crypto";
import { SITE } from "./memory.js";
import { Refused } from "./refused.js";
import { holdsSecret } from "./secrets.js";
import { closedWith, keyOfPage, lockOf, openedWith } from "./vault.js";

/*
 * What the owner can do on the page that lasts, after a code. No AI gets any of it.
 *
 * The phone's copy stays the real one. What is done here counts at once for the page and for AIs, and waits as the PC's
 * changes do until the phone has done the same. Keys of AIs are the exception: a key that is cancelled here opens nothing
 * from that moment on, whatever the phone still says.
 */

/** As many as the phone takes, with one kept free for the owner's PC. */
const MOST_KEYS = 19;
const LONGEST_FACT = 300;
const LONGEST = 20_000;
const LONGEST_TITLE = 200;

const text = (value, most) => typeof value === "string" && value.length <= most;
const id = (value) => typeof value === "string" && value.length > 0 && value.length <= 64;
const list = (value, most, fine) => Array.isArray(value) && value.length <= most && value.every(fine);
const pair = (value) => list(value, 2, id) && value.length === 2 && value[0] !== value[1];
const hashOf = (words) => createHash("sha256").update(words).digest("hex");
const hex = (bytes) => Buffer.from(bytes).toString("hex");

function expect(fine, words = "The page sent something odd. Load it again.") {
  if (!fine) throw new Refused(words);
}

/** An older app would throw away what is done here, so it isn't taken at all until the phone says that it can do it. */
async function phoneReady(memories, sql = memories.read) {
  expect(await memories.page(sql, "site", false), "Your phone can’t do this yet. Install Saraswati preview 50 there and open it once.");
}

function checkedWords(words, title, kind = "note") {
  const said = words.trim(), called = title.replace(/\s+/g, " ").trim();
  const most = kind === "fact" ? LONGEST_FACT : LONGEST;
  expect(said, "Write something first.");
  expect(said.length <= most, `That is longer than ${most} letters.`);
  expect(called.length <= LONGEST_TITLE, `A title can have up to ${LONGEST_TITLE} letters.`);
  expect(!holdsSecret(`${called}\n${said}`), "Passwords, PINs and card numbers are never kept here.");
  return { text: said, title: called || undefined };
}

/** A memory as the phone takes it. */
const sent = ({ source, hash, ...item }) => ({ ...item, from: item.from ?? source });

const shelfIn = (layers, which) => {
  const shelf = id(which) && layers.find(which);
  expect(shelf, "That category isn’t there any more.");
  return shelf;
};

/** Puts one memory in exactly these categories. */
const sorted = (layers, which, shelves) => layers.shelves.map((shelf) => [shelf, shelves.includes(shelf), shelf.members.includes(which)]).filter(([, wanted, here]) => wanted !== here)
  .map(([shelf, wanted]) => layers.does({ op: wanted ? "put" : "off", shelf: shelf.id, ids: [which] }));

/** Changes the categories. [work] returns the orders for it. */
const arrange = async (memories, work) => {
  await phoneReady(memories);
  return memories.arrange(work, SITE);
};

/** What AIs asked for about these memories no longer counts, because the owner has said what they want. */
async function overrule(sql, memories, ids) {
  await memories.withdraw(sql, (await memories.requests(sql)).filter((one) => ids.includes(one.item)).map((one) => one.id));
}

const CONTROLS = {
  // ---- Memories ----
  async add({ text: words, title = "" }, { memories }) {
    expect(text(words, 100_000) && text(title, 1_000));
    const now = Date.now(), made = crypto.randomUUID(), put = { id: made, kind: "note", ...checkedWords(words, title), created: now, updated: now };
    await memories.shared.whole(async (sql) => {
      await phoneReady(memories, sql);
      const mark = memories.vault.mark(put.text.toLowerCase());
      const here = new Set((await sql("SELECT id FROM boxes")).map((box) => box.id));
      const { shelves, beside } = await memories.everything(sql);
      expect(![...shelves, beside].some(({ ids, same }) => ids.some((one, at) => here.has(one) && same[at] === mark)), "You have exactly that already.");
      await memories.changeIn(sql, [{ put }]);
    });
    return { id: made };
  },
  async edit({ id: which, text: words, title = "" }, { memories }) {
    expect(id(which) && text(words, 200_000) && text(title, 1_000));
    await memories.shared.whole(async (sql) => {
      await phoneReady(memories, sql);
      const item = await memories.standing(sql, which);
      expect(!item.file, "The words of a file can’t be changed.");
      expect(item.text.length <= LONGEST, "That is too long to change here. Change it in the app.");
      const next = checkedWords(words, item.kind === "fact" ? "" : title, item.kind);
      if (next.text === item.text && next.title === (item.title ?? undefined)) return;
      await overrule(sql, memories, [which]);
      await memories.recall(sql, item, "changed", null);
      await replace(sql, memories, item, next);
    });
  },
  async forget({ ids }, { memories }) {
    expect(list(ids, 200, id) && ids.length);
    await memories.shared.whole(async (sql) => {
      await phoneReady(memories, sql);
      await drop(sql, memories, [...new Set(ids)], true);
    });
  },
  async link({ add = [], away = [] }, { memories }) {
    expect(list(add, 50, pair) && list(away, 50, pair));
    await memories.shared.whole(async (sql) => {
      await phoneReady(memories, sql);
      for (const one of new Set([...add, ...away].flat())) await memories.standing(sql, one);
      await memories.changeIn(sql, [...add.map((link) => ({ link })), ...away.map((unlink) => ({ unlink }))]);
    });
  },

  // ---- Categories ----
  async sort({ id: which, shelves }, { memories }) {
    expect(id(which) && list(shelves, 50, id));
    await arrange(memories, (layers, expectHere) => {
      expectHere([which]);
      return { orders: sorted(layers, which, shelves.map((one) => shelfIn(layers, one))) };
    });
  },
  async makeShelf({ name, inside }, { memories }) {
    expect(text(name, 200));
    return arrange(memories, (layers) => {
      const made = layers.make(name, inside == null ? undefined : shelfIn(layers, inside));
      return { orders: [made], id: made.shelf };
    });
  },
  async changeShelf({ id: which, name, inside, goal = "", step = "", due = "" }, { memories }) {
    expect(text(name, 200) && text(goal, 1_000) && text(step, 1_000) && text(due, 10));
    expect(due === "" || (/^\d{4}-\d\d-\d\d$/.test(due) && !Number.isNaN(Date.parse(`${due}T00:00:00Z`))), "Give the deadline as a day.");
    await arrange(memories, (layers) => {
      const shelf = shelfIn(layers, which), into = inside == null ? undefined : shelfIn(layers, inside), orders = [];
      if ((shelf.parent ?? undefined) !== into?.id) orders.push(layers.move(shelf, into));
      if (name !== shelf.name) orders.push(layers.rename(shelf, name));
      if (goal !== (shelf.goal ?? "") || step !== (shelf.step ?? "") || due !== (shelf.due ?? "")) orders.push(layers.plan(shelf, { goal, nextStep: step, due }));
      return { orders };
    });
  },
  async dropShelf({ id: which }, { memories }) {
    await arrange(memories, (layers) => ({ orders: [layers.remove(shelfIn(layers, which))] }));
  },

  // ---- AIs ----
  /** Makes a key, which is shown once and kept nowhere. */
  async letIn({ name, mayAdd }, { memories }) {
    const called = text(name, 200) ? name.replace(/\s+/g, " ").trim() : "";
    expect(called && called.length <= 40, "Give it a name of up to 40 letters.");
    expect(called.toLowerCase() !== SITE.toLowerCase() && called !== "PC", "That name is taken. Choose another one.");
    const key = randomBytes(32).toString("base64url"), hash = hashOf(key);
    await memories.shared.whole(async (sql) => {
      // An older app would throw away what this AI adds.
      if (mayAdd === true) await phoneReady(memories, sql);
      const here = await sql("SELECT name FROM keys WHERE device = 0");
      expect(here.length < MOST_KEYS, "Too many AIs have a key. Disconnect one first.");
      expect(!here.some((one) => one.name.toLowerCase() === called.toLowerCase()), `${called} has a key already. Disconnect it first to make a new one.`);
      await sql("INSERT INTO keys(hash, name, may_add, lock, vault) VALUES(?, ?, ?, unhex(?), unhex(?))", hash, called, mayAdd === true ? 1 : 0, hex(lockOf(key)), hex(memories.vault.behind(lockOf(key))));
      await memories.door(sql, { op: "open", hash, name: called, mayAdd: mayAdd === true });
    });
    return { key };
  },
  async allow({ id: which, mayAdd }, { memories }) {
    expect(typeof mayAdd === "boolean");
    await memories.shared.whole(async (sql) => {
      if (mayAdd) await phoneReady(memories, sql);
      const { name } = await guest(sql, which);
      await sql("UPDATE keys SET may_add = ? WHERE hash = ?", mayAdd ? 1 : 0, which);
      await memories.door(sql, { op: "allow", hash: which, name, mayAdd });
    });
  },
  async sendAway({ id: which }, { memories, hash }) {
    expect(which !== hash, "That is the key to this page. Make a new link instead.");
    await memories.shared.whole(async (sql) => {
      const { name } = await guest(sql, which, true);
      await sql("DELETE FROM keys WHERE hash = ?", which);
      await memories.door(sql, { op: "shut", hash: which, name, mayAdd: false });
    });
  },
  /** Says yes or no to what an AI asked for. */
  async settle({ ids, yes }, { memories }) {
    expect(list(ids, 200, id) && typeof yes === "boolean");
    await memories.shared.whole(async (sql) => {
      if (yes) await phoneReady(memories, sql);
      const asked = (await memories.requests(sql)).filter((one) => ids.includes(one.id));
      if (!yes) return memories.withdraw(sql, asked.map((one) => one.id));
      // What it was stays in `past`, under the name of the AI.
      await sql("DELETE FROM requests WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(asked.map((one) => one.id)));
      for (const one of asked) {
        const [box] = await sql("SELECT id FROM boxes WHERE id = ?", one.item);
        const item = box && await memories.standing(sql, one.item);
        // The phone would refuse it too when it says something else by now.
        if (!item || hashOf(item.text) !== one.was) continue;
        if (one.text === undefined) await drop(sql, memories, [one.item], false);
        else await replace(sql, memories, item, { text: one.text, title: item.title ?? undefined });
      }
    });
  },

  // ---- What was changed, and a copy ----
  async putBack({ id: which }, { memories }) {
    expect(id(which));
    await memories.shared.whole(async (sql) => {
      await phoneReady(memories, sql);
      const [row] = await sql("SELECT what, box FROM past WHERE id = ?", which);
      expect(row, "That can’t be put back any more.");
      const { item, links, shelves } = memories.vault.open(`past ${which}`, row.box);
      const here = new Set((await sql("SELECT id FROM boxes")).map((box) => box.id));
      await sql("DELETE FROM past WHERE id = ?", which);
      if (here.has(item.id)) {
        await overrule(sql, memories, [item.id]);
        const now = await memories.standing(sql, item.id);
        await memories.recall(sql, now, "changed", null);
        return replace(sql, memories, now, { text: item.text, title: item.title ?? undefined });
      }
      // What was forgotten stays forgotten on the phone, so it comes back as a new one. A file's pages went with it.
      const { file, ...rest } = item, made = crypto.randomUUID();
      await memories.changeIn(sql, [{ put: sent({ ...rest, id: made, updated: Date.now() }) }, ...links.filter((other) => here.has(other)).map((other) => ({ link: [made, other] }))]);
      const layers = await memories.layers(sql);
      for (const shelf of shelves) if (layers?.find(shelf)) await order(sql, memories, { op: "put", shelf, ids: [made] });
    });
  },
  async emptyPast(_, { memories }) {
    await memories.shared.whole((sql) => sql("DELETE FROM past"));
  },
  /** Everything in words, in as many goes as the page needs. */
  async copy({ from }, { memories }) {
    expect(from === "" || id(from));
    const { items, next, links, layers } = await memories.back(from, true);
    return { memories: items.map(({ hash, ...item }) => item), next, ...(from === "" && { links, categories: (await memories.layers())?.shelves ?? layers?.shelves ?? [] }) };
  },

  // ---- The page itself ----
  async look(_, { shared, memories, hash }) {
    const { status, ready, past, requests, guests } = await shared.whole(async (sql) => ({
      ready: await memories.page(sql, "site", false),
      guests: await sql("SELECT hash, name, may_add, used, codes IS NOT NULL AS page FROM keys WHERE device = 0 ORDER BY name COLLATE NOCASE"),
      requests: await memories.requests(sql),
      past: await sql("SELECT past.id, past.item AS of, what, at, past.box, boxes.item AS now FROM past LEFT JOIN boxes ON boxes.id = past.item WHERE at > ? ORDER BY at DESC LIMIT 200", Date.now() - 30 * 86_400_000),
    }));
    const boxes = new Map((await memories.items([...new Set(requests.map((one) => one.item))])).map((item) => [item.id, item]));
    const opened = (which, box) => memories.vault.open(`item ${which}`, box);
    return {
      status: await memories.status(), ready,
      guests: guests.map((one) => ({ id: one.hash, name: one.name, mayAdd: one.may_add === 1, used: one.used, page: one.page === 1, mine: one.hash === hash })),
      requests: requests.filter((one) => boxes.has(one.item)).map(({ id: which, item, text: words, source }) => { const old = boxes.get(item); return { id: which, by: source, title: old.title, was: old.text.slice(0, 300), text: words?.slice(0, 300) }; }),
      // What was only asked for, or has been put back since, isn't in the past yet.
      past: past.flatMap(({ id: which, of, what, at, box, now }) => {
        const { by, item } = memories.vault.open(`past ${which}`, box), here = now && opened(of, now);
        if (what === "deleted" ? here : !here || (here.text === item.text && (here.title ?? "") === (item.title ?? ""))) return [];
        return [{ id: which, at, what, by, title: item.title, text: item.text.slice(0, 300) }];
      }),
    };
  },
  async place(_, { memories }) {
    return memories.placeAll();
  },
  /** Makes the owner's link worth nothing and gives them another one. The authenticator app stays as it is. */
  async newLink({ code }, { shared, memories, key, hash }) {
    const answer = await shared.enter(key, hash, code);
    expect(!answer?.shut, "Too many wrong codes. Wait a quarter of an hour.");
    expect(answer?.state === "in", "That code isn’t right. Each code works once, so wait for the next one.");
    const next = randomBytes(32).toString("base64url"), made = hashOf(next);
    await shared.whole(async (sql) => {
      const [old] = await sql("SELECT name, codes, step FROM keys WHERE hash = ?", hash);
      expect(old, "This page was closed meanwhile.");
      const secret = openedWith(keyOfPage(key), "codes", old.codes);
      await sql("DELETE FROM keys WHERE hash = ?", hash);
      await sql("INSERT INTO keys(hash, name, may_add, lock, vault, codes, step) VALUES(?, ?, 0, unhex(?), unhex(?), unhex(?), ?)", made, old.name, hex(lockOf(next)), hex(memories.vault.behind(lockOf(next))), hex(closedWith(keyOfPage(next), "codes", secret)), old.step);
      await memories.door(sql, { op: "shut", hash, name: old.name, mayAdd: false });
      await memories.door(sql, { op: "open", hash: made, name: old.name, mayAdd: false });
    });
    return { key: next };
  },
};

async function guest(sql, which, any = false) {
  const [found] = id(which) ? await sql("SELECT name, codes IS NOT NULL AS page FROM keys WHERE hash = ? AND device = 0", which) : [];
  expect(found && (any || !found.page), "That AI isn’t connected any more.");
  return found;
}

/** Gives a memory other words. `was` tells the phone which words the owner saw. */
async function replace(sql, memories, item, next) {
  const [{ added }] = await sql("SELECT added FROM boxes WHERE id = ?", item.id);
  const { title, ...rest } = sent(item);
  const links = added === 1 ? (await memories.page(sql, "links", [])).filter((link) => link.includes(item.id)) : [];
  await memories.changeIn(sql, [{ put: { ...rest, ...next, updated: Date.now() }, was: hashOf(item.text) }, ...links.map((link) => ({ link }))]);
  // Nor may what it said before stay behind a link that an AI got.
  await sql("DELETE FROM views");
}

async function drop(sql, memories, ids, kept) {
  const items = [];
  for (const one of ids) items.push(await memories.standing(sql, one));
  if (kept) {
    await overrule(sql, memories, ids);
    for (const item of items) await memories.recall(sql, item, "deleted", null);
  }
  await memories.changeIn(sql, items.map((item) => ({ drop: item.id, was: hashOf(item.text) })));
  await sql("DELETE FROM views");
  await sql("DELETE FROM pictures WHERE id IN (SELECT value FROM json_each(?))", JSON.stringify(ids));
}

async function order(sql, memories, what) {
  const own = crypto.randomUUID();
  await sql("INSERT INTO orders(id, box) VALUES(?, unhex(?))", own, hex(memories.vault.close(`order ${own}`, { ...what, source: SITE, created: Date.now() })));
}

/** @param who `shared` with everything stored, the owner's `memories`, and the `key` of the page with its `hash`. */
export async function control(name, given, who) {
  expect(typeof name === "string" && Object.hasOwn(CONTROLS, name) && (given === undefined || (typeof given === "object" && given !== null)));
  return CONTROLS[name](given ?? {}, who);
}
