import { Refused } from "./refused.js";
import { holdsSecret } from "./secrets.js";

/*
 * The owner's categories, with topics and subtopics inside them. The phone sends them, and what other AIs do to them
 * waits in orders until the phone has done the same. Whoever asks meanwhile gets the categories with those orders carried out.
 */

/** A category, a topic and a subtopic. */
const DEEP = 3;
const LONGEST_NAME = 60;
const LONGEST_PLAN = 300;
const BETWEEN = " › ";

/** The phone puts everything there by the names in it, so a note that is moved elsewhere stays in these as well. */
const BY_NAME = ["PEOPLE", "PLACES"];

const cleaned = (name) => name.replace(/\s+/g, " ").replace(/^[ .,:;"“”]+|[ .,:;"“”]+$/g, "").slice(0, LONGEST_NAME).trim().replaceAll("'", "’");

/** The same name, however it was typed. The app has the same rule. */
const keyOf = (name) => name.toLowerCase().replaceAll("’", "'").replace(/[^\p{L}\p{N}' ]+/gu, " ").replace(/\s+/g, " ").trim();
const plainKey = (name) => keyOf(name).replace(/^(?:my|the) /, "");

export class Layers {
  /**
   * @param sent What the phone sent: `shelves` in the order that they are shown, `undecided` with the shelves that a note could go on,
   *   and `settled`, which are sorted without lying on a shelf.
   * @param orders What other AIs did since.
   */
  constructor({ shelves, undecided = {}, settled = [] }, orders) {
    this.shelves = shelves.map((shelf) => ({ ...shelf, members: [...shelf.members] }));
    this.undecided = { ...undecided };
    this.settled = new Set(settled);
    for (const order of orders) this.carryOut(order);
  }

  find = (id) => this.shelves.find((shelf) => shelf.id === id);
  inside = (id) => this.shelves.filter((shelf) => (shelf.parent ?? null) === id);
  withInside = (shelf) => [shelf, ...this.inside(shelf.id).flatMap(this.withInside)];

  /** As it is stored. */
  stored = () => ({ shelves: this.shelves.map((shelf) => ({ ...shelf, members: [...shelf.members].sort() })), undecided: this.undecided, settled: [...this.settled] });

  /** From the category down to [shelf]. */
  above(shelf) {
    const line = [shelf];
    while (line[0].parent && line.length < DEEP) {
      const next = this.find(line[0].parent);
      if (!next) break;
      line.unshift(next);
    }
    return line;
  }

  pathOf = (shelf) => this.above(shelf).map((one) => one.name).join(BETWEEN);
  wordFor = (shelf) => ({ EDUCATION: ["category", "module", "topic"], PLACES: ["category", "country", "city"], PEOPLE: ["category", "person", "topic"] }[shelf.kind] ?? ["category", "topic", "subtopic"])[this.above(shelf).length - 1];

  /** Everything on [shelf] or on something inside it. */
  on = (shelf) => new Set(this.withInside(shelf).flatMap((one) => one.members));
  placesOf = (id) => this.shelves.filter((shelf) => shelf.members.includes(id)).map(this.pathOf);

  /** What lies on no shelf, of these ids. */
  unsorted(ids) {
    const sorted = new Set([...this.settled, ...this.shelves.flatMap((shelf) => shelf.members)]);
    return ids.filter((id) => !sorted.has(id));
  }

  /** The one with this id, or that is meant by this path or name. Undefined when there is none, and refused when it could be several. */
  called(asked) {
    const own = this.find(asked);
    if (own) return own;
    const single = this.among(this.shelves, asked);
    if (single) return single;
    const { last, rest } = this.follow(asked);
    return rest.length ? undefined : last;
  }

  among(some, name) {
    const wanted = plainKey(name);
    if (!wanted) return undefined;
    const exact = some.filter((shelf) => plainKey(shelf.name) === wanted).sort((one, other) => this.above(one).length - this.above(other).length);
    // "Projects" is the category, even when a topic is called that too.
    if (exact.length === 1 || (exact.length && this.above(exact[0]).length < this.above(exact[1]).length)) return exact[0];
    const part = exact.length ? exact : some.filter((shelf) => ` ${plainKey(shelf.name)} `.includes(` ${wanted} `));
    if (part.length > 1) {
      const categories = part.filter((shelf) => !shelf.parent);
      if (!exact.length && categories.length === 1) return categories[0];
      throw new Refused(`That could be any of these, so give the id or the whole path: ${part.slice(0, 10).map((shelf) => `${this.pathOf(shelf)} (${shelf.id})`).join("; ")}.`);
    }
    return part[0];
  }

  /** How far a path such as "Education › Statistics" leads, and what is missing of it. */
  follow(path) {
    const names = path.split(/\s*[›>/]\s*/).filter((name) => name.trim());
    let last;
    while (names.length) {
      const next = this.among(this.inside(last?.id ?? null), names[0]);
      if (!next) break;
      last = next;
      names.shift();
    }
    return { last, rest: names };
  }

  /** The tree, with how much lies in each. [here] are the ids of everything there is. */
  shown(here) {
    const all = new Set(here);
    const tree = (parent) => this.inside(parent).map((shelf) => {
      const within = tree(shelf.id);
      return {
        id: shelf.id, name: shelf.name, is: this.wordFor(shelf), memories: [...this.on(shelf)].filter((id) => all.has(id)).length,
        goal: shelf.goal ?? undefined, nextStep: shelf.step ?? undefined, due: shelf.due ?? undefined, madeByJarvis: shelf.byJarvis || undefined, inside: within.length ? within : undefined,
      };
    });
    const open = Object.entries(this.undecided).filter(([id]) => all.has(id)).map(([id, between]) => ({ memory: id, couldGoIn: between.map(this.find).filter(Boolean).map(this.pathOf) })).filter((one) => one.couldGoIn.length > 1);
    return { categories: tree(null), notSorted: this.unsorted(here).length, theOwnerShouldDecide: open.length ? open : undefined };
  }

  // ---- Changes. Each returns the orders for it, which are carried out here already. ----

  /** Puts [ids] on what [to] leads to, and makes the topics in that path that aren't there yet. */
  put(ids, to, keep) {
    const orders = [];
    let shelf = this.called(to);
    if (!shelf) {
      const { last, rest } = this.follow(to);
      if (!last) throw new Refused(`There is no category called “${to.slice(0, 80)}”. list_categories has them all. If the owner wants a new one, make it with change_category first.`);
      shelf = last;
      for (const name of rest) {
        orders.push(this.make(name, shelf));
        shelf = this.shelves.at(-1);
      }
    }
    if (!keep) for (const other of this.shelves) {
      if (other.id === shelf.id || (BY_NAME.includes(other.kind) && other.kind !== shelf.kind)) continue;
      const here = ids.filter((id) => other.members.includes(id));
      if (here.length) orders.push(this.does({ op: "off", shelf: other.id, ids: here }));
    }
    orders.push(this.does({ op: "put", shelf: shelf.id, ids }));
    return { orders, path: this.pathOf(shelf) };
  }

  /** Takes [ids] off [from] and whatever is inside it. */
  off(ids, from) {
    return this.withInside(from).map((shelf) => ({ op: "off", shelf: shelf.id, ids: ids.filter((id) => shelf.members.includes(id)) })).filter((order) => order.ids.length).map((order) => this.does(order));
  }

  make(name, inside) {
    if (inside && this.above(inside).length >= DEEP) throw new Refused("A subtopic can't have anything inside it but memories.");
    return this.does({ op: "make", shelf: crypto.randomUUID(), name: this.free(name, inside?.id ?? null), inside: inside?.id });
  }

  rename(shelf, name) {
    return this.does({ op: "rename", shelf: shelf.id, name: this.free(name, shelf.parent ?? null, shelf.id) });
  }

  move(shelf, inside) {
    if (inside && this.withInside(shelf).includes(inside)) throw new Refused("It can't go inside itself.");
    const height = (one) => 1 + Math.max(0, ...this.inside(one.id).map(height));
    if (height(shelf) + (inside ? this.above(inside).length : 0) > DEEP) throw new Refused("That would go deeper than a subtopic.");
    this.free(shelf.name, inside?.id ?? null, shelf.id);
    return this.does({ op: "move", shelf: shelf.id, inside: inside?.id });
  }

  remove = (shelf) => this.does({ op: "remove", shelf: shelf.id });

  /** What the owner wants with a project. Whatever isn't in [more] stays as it is, and empty words take it away. */
  plan(shelf, more) {
    const kept = (words, before) => (words === undefined ? before ?? undefined : words.replace(/\s+/g, " ").trim().slice(0, LONGEST_PLAN) || undefined);
    const order = { op: "plan", shelf: shelf.id, goal: kept(more.goal, shelf.goal), step: kept(more.nextStep, shelf.step), due: kept(more.due, shelf.due) };
    if (holdsSecret(`${order.goal ?? ""} ${order.step ?? ""}`)) throw new Refused("Passwords, PINs and card numbers are never kept here.");
    return this.does(order);
  }

  /** [name] as it is kept, if nothing beside it has that name. */
  free(name, parent, but) {
    const called = cleaned(name);
    if (!keyOf(called)) throw new Refused("Give it a name.");
    if (holdsSecret(called)) throw new Refused("Passwords, PINs and card numbers are never kept here.");
    const same = this.inside(parent).find((shelf) => shelf.id !== but && keyOf(shelf.name) === keyOf(called));
    if (same) throw new Refused(`There is already one called “${same.name}” there.`);
    return called;
  }

  does(order) {
    this.carryOut(order);
    return order;
  }

  carryOut({ op, shelf: id, ids, name, inside, goal, step, due }) {
    if (op === "make") {
      if (!this.find(id) && (!inside || this.find(inside))) this.shelves.push({ id, name, parent: inside ?? null, kind: this.find(inside)?.kind ?? "PLAIN", members: [] });
      return;
    }
    const shelf = this.find(id);
    // Gone since, on the phone.
    if (!shelf) return;
    if (op === "put") {
      shelf.members = [...new Set([...shelf.members, ...ids])];
      for (const one of ids) delete this.undecided[one];
    } else if (op === "off") shelf.members = shelf.members.filter((one) => !ids.includes(one));
    else if (op === "rename") shelf.name = name;
    else if (op === "plan") Object.assign(shelf, { goal, step, due });
    else if (op === "move") {
      shelf.parent = inside ?? null;
      for (const one of this.withInside(shelf)) one.kind = this.find(inside)?.kind ?? "PLAIN";
    } else if (op === "remove") {
      const gone = this.withInside(shelf);
      this.shelves = this.shelves.filter((one) => !gone.includes(one));
    }
  }
}
