import { Refused } from "./refused.js";

/*
 * What the owner can do on their page, and nobody else can: no AI has a tool for any of it that isn't in mcp.js.
 * Each control gets what the page sent, and who asks: `memories`, `entry` and the owner's `key`.
 */

const text = (value, most) => typeof value === "string" && value.length <= most;
const id = (value) => typeof value === "string" && /^[\w-]{1,64}$/.test(value);
const list = (value, most, fine) => Array.isArray(value) && value.length <= most && value.every(fine);
const pair = (value) => list(value, 2, id) && value.length === 2;
const time = (value) => Number.isSafeInteger(value) && value > 0;
const optional = (value, fine) => value === undefined || value === null || fine(value);

function expect(fine, words = "The page sent something odd. Load it again.") {
  if (!fine) throw new Refused(words);
}

const named = (name) => {
  const tidy = text(name, 200) ? name.replace(/\s+/g, " ").trim() : "";
  expect(tidy && tidy.length <= 40, "Give it a name of up to 40 letters.");
  return tidy;
};

const shelfIn = (layers, which) => {
  const shelf = id(which) && layers.find(which);
  expect(shelf, "That category isn’t there any more.");
  return shelf;
};

function checkedBackup({ memories = [], links, layers, settings }) {
  const odd = "That isn’t a backup of a brain, or it was changed.";
  const words = (value) => optional(value, (one) => text(one, 2_000));
  expect(list(memories, 2_000, (one) => id(one?.id) && text(one.text, 20_000) && one.text.trim() && optional(one.title, (title) => text(title, 200)) && optional(one.source, (source) => text(source, 40)) && time(one.created) && time(one.updated)), odd);
  expect(new Set(memories.map((one) => one.id)).size === memories.length, odd);
  expect(optional(links, (all) => list(all, 200_000, pair)), odd);
  const shelves = layers?.shelves;
  expect(optional(layers, () => list(shelves, 1_000, (one) => id(one?.id) && text(one.name, 200) && one.name.trim() && optional(one.parent, id) && text(one.kind, 20) && list(one.members, 20_000, id) && [one.goal, one.step, one.due].every(words))), odd);
  // A category that lies inside itself, or inside one that isn't there, could never be shown.
  for (const shelf of shelves ?? []) {
    let at = shelf;
    for (let deep = 1; at.parent; deep++) {
      at = shelves.find((one) => one.id === at.parent);
      expect(at && deep < 3, odd);
    }
  }
  expect(new Set(shelves?.map((one) => one.id)).size === (shelves?.length ?? 0), odd);
  return {
    memories: memories.map((one) => ({ id: one.id, kind: "note", title: one.title ?? undefined, text: one.text, source: one.source ?? undefined, created: one.created, updated: one.updated })),
    links: links ?? undefined,
    layers: shelves && { shelves: shelves.map(({ id, name, parent, kind, members, goal, step, due }) => ({ id, name, parent: parent ?? null, kind, members: [...new Set(members)], goal: goal ?? undefined, step: step ?? undefined, due: due ?? undefined })) },
    settings: settings ? { freely: settings.freely === true } : undefined,
  };
}

export const CONTROLS = {
  // ---- Memories ----
  async add({ text: words, title, linkTo, to }, { memories }) {
    expect(text(words, 100_000) && optional(title, (one) => text(one, 1_000)) && optional(linkTo, (all) => list(all, 50, id)) && optional(to, id));
    const { id: made, known } = await memories.add({ text: words.trim(), title: title?.trim(), linkTo: linkTo ?? [], to: to ?? undefined }, null);
    if (known) throw new Refused("You have exactly that already.");
    return { id: made };
  },
  async edit({ id: which, text: words, title }, { memories }) {
    expect(id(which) && text(words, 100_000) && text(title, 1_000));
    await memories.edit(which, () => ({ text: words, title }), null);
  },
  async forget({ ids }, { memories }) {
    expect(list(ids, 200, id) && ids.length);
    await memories.forget([...new Set(ids)], null);
  },
  async link({ add = [], away = [] }, { memories }) {
    expect(list(add, 50, pair) && list(away, 50, pair));
    await memories.link(add, away);
  },

  // ---- Categories ----
  /** Puts a memory in exactly these categories. */
  async sort({ id: which, shelves }, { memories }) {
    expect(id(which) && list(shelves, 50, id));
    await memories.arrange((layers, expectHere) => {
      expectHere([which]);
      const chosen = shelves.map((one) => shelfIn(layers, one));
      for (const shelf of layers.shelves) {
        const wanted = chosen.includes(shelf);
        if (wanted !== shelf.members.includes(which)) shelf.members = wanted ? [...shelf.members, which] : shelf.members.filter((one) => one !== which);
      }
    });
  },
  async makeShelf({ name, inside }, { memories }) {
    expect(text(name, 200));
    return { id: await memories.arrange((layers) => layers.make(name, inside == null ? undefined : shelfIn(layers, inside)).id) };
  },
  /** Its name, what it lies inside, and the plan of a project, all at once and all as they should be. */
  async changeShelf({ id: which, name, inside, goal = "", step = "", due = "" }, { memories }) {
    expect(text(name, 200) && [goal, step].every((one) => text(one, 1_000)));
    expect(due === "" || (/^\d{4}-\d\d-\d\d$/.test(due) && !Number.isNaN(Date.parse(`${due}T00:00:00Z`))), "Give the deadline as a day.");
    await memories.arrange((layers) => {
      const shelf = shelfIn(layers, which);
      const into = inside == null ? undefined : shelfIn(layers, inside);
      if ((shelf.parent ?? undefined) !== into?.id) layers.move(shelf, into);
      layers.rename(shelf, name);
      layers.plan(shelf, { goal, nextStep: step, due });
    });
  },
  async dropShelf({ id: which }, { memories }) {
    await memories.arrange((layers) => { layers.drop(shelfIn(layers, which)); });
  },

  // ---- AIs ----
  async letIn({ name, mayAdd }, { entry, memories }) {
    return entry.letIn({ name: named(name), mayAdd: mayAdd === true }, memories);
  },
  async allow({ id: which, mayAdd }, { entry }) {
    expect(id(which) && typeof mayAdd === "boolean");
    await entry.change(which, { mayAdd });
  },
  async sendAway({ id: which }, { entry }) {
    expect(id(which));
    await entry.sendAway(which);
  },
  async settle({ id: which, yes }, { memories }) {
    expect(id(which) && typeof yes === "boolean");
    await memories.settle(which, yes);
  },
  async set({ freely }, { memories }) {
    expect(typeof freely === "boolean");
    await memories.set({ freely });
  },

  // ---- What was changed, and backups ----
  async putBack({ id: which }, { memories }) {
    expect(id(which));
    await memories.putBack(which);
  },
  async emptyPast(_, { memories }) {
    await memories.emptyPast();
  },
  async backup({ from }, { memories }) {
    expect(from === "" || id(from));
    return memories.backup(from);
  },
  async restore(sent, { memories }) {
    await memories.restore(checkedBackup(sent));
  },

  // ---- The page itself ----
  /** Everything that the controls show. */
  async look(_, { memories, entry }) {
    // Whatever couldn't be placed in meaning when it was saved is placed now.
    const [status, guests, requests, past, settings] = await Promise.all([memories.status(), entry.guests(), memories.requests(), memories.past(), memories.settings()]);
    return {
      status, guests, requests, settings,
      past: past.slice(0, 100).map(({ id: which, at, what, by, item }) => ({ id: which, at, what, by, title: item.title, text: item.text.slice(0, 300) })),
    };
  },
  async place(_, { memories }) {
    return memories.placeAll();
  },
  /** Empties the brain and sends every AI away. It takes a new code. */
  async wipe({ code }, { memories, entry, key }) {
    await entry.confirm(key, code);
    await entry.sendAllAway();
    await memories.wipe();
  },
};
