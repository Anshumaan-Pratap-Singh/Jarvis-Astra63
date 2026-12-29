import { wordsOf } from "./words.js";

/*
 * What the owner sees in Jarvis, worked out from the words of the notes: tasks, dates and numbers. The marks are the app's
 * own, from Tasks.kt, Birthdays.kt, Trackers.kt and Tables.kt in core/, so that a board looks the same wherever it is opened.
 */

const tick = /^(\s*)([-*+])\s+\[([ xX/])]\s*(.*)$/;
const dueMark = /\s*(?:📅|🗓️?|\bdue:)\s*(\d{4}-\d{2}-\d{2})(?:[ T](\d{1,2}:\d{2}))?/u;
const repeatMark = /\s*🔁\s*(every [\p{L}\d ]+?)(?=\s*(?:📅|🗓|✅|➕|⏳|🛫|\bdue:|$))/u;
const doneMark = /\s*✅\s*(\d{4}-\d{2}-\d{2})/u;

/** Words without the signs that only change how they look. */
export const plain = (text) => text.replace(/!\[([^\]]*)]\([^)]*\)/g, "$1").replace(/\[\[([^\]|]+)(?:\|([^\]]+))?]]/g, (_, name, words) => words ?? name)
  .replace(/\[([^\]]+)]\([^)]*\)/g, "$1").replace(/(\*\*|__|==|~~|`)(.+?)\1/g, "$2").replace(/(^|[^\p{L}\p{N}])([*_])(\S(?:.*?\S)?)\2(?![\p{L}\p{N}])/gu, "$1$3").trim();

const isDay = (day) => !Number.isNaN(Date.parse(`${day}T00:00:00Z`)) && new Date(`${day}T00:00:00Z`).toISOString().startsWith(day);

/** The tasks in one note, from top to bottom: every box that has words. */
export function tasksIn({ kind, file, text }) {
  if (kind === "fact" || file || !text.includes("[")) return [];
  const tasks = [];
  let code = false;
  for (const line of text.split("\n")) {
    if (line.trimStart().startsWith("```")) code = !code;
    const found = !code && tick.exec(line);
    if (!found) continue;
    const words = plain(found[4].replace(repeatMark, "").replace(dueMark, "").replace(doneMark, ""));
    if (!words) continue;
    const due = dueMark.exec(found[4]);
    tasks.push({
      words, state: { " ": "to do", "/": "doing" }[found[3]] ?? "done", due: due && isDay(due[1]) ? due[1] : undefined, time: due && isDay(due[1]) ? due[2]?.padStart(5, "0") : undefined,
      repeat: repeatMark.exec(found[4])?.[1], doneOn: doneMark.exec(found[4])?.[1],
    });
  }
  return tasks;
}

const MONTHS = "january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|jun|jul|aug|sept?|oct|nov|dec";
const WHEN = `(?:(?:the )?(\\d{1,2})(?:st|nd|rd|th)?(?: of)? (${MONTHS})\\b\\.?(?:,? (\\d{4}))?|(${MONTHS})\\b\\.? (?:the )?(\\d{1,2})(?:st|nd|rd|th)?\\b(?:,? (\\d{4}))?|(\\d{4})-(\\d{2})-(\\d{2}))`;
const WHO = "(?:^|[.!?;\\n]\\s*|\\band )(?:- )?((?:\\p{L}[\\p{L}'’-]* ){0,4}\\p{L}[\\p{L}'’-]*?)";
const named = new RegExp(`${WHO}['’]s? (?:birthday|bday|b-day) (?:is|falls|was)(?: on)? ${WHEN}`, "giu");
const born = new RegExp(`${WHO} (?:was|were|is) born (?:on )?${WHEN}`, "giu");
const birthdayLine = new RegExp(`^\\s*(?:[-*] )?\\**(?:birthday|born|date of birth)\\**\\s*:\\**\\s*(?:on )?${WHEN}`, "imu");
const notOthers = /^(?:i|we|my|our|he|she|they|it|that|this|who|his|her|their|which|and|the baby)$/i;

function birthday(who, found, from) {
  const [day, month, year, monthFirst, dayAfter, yearAfter, isoYear, isoMonth, isoDay] = found.slice(from, from + 9);
  const at = (word) => MONTHS.split("|").findIndex((name) => name.startsWith(word.toLowerCase().slice(0, 3))) + 1;
  const [m, d, y] = isoYear ? [+isoMonth, +isoDay, +isoYear] : day ? [at(month), +day, +year] : [at(monthFirst), +dayAfter, +yearAfter];
  if (m < 1 || m > 12 || d < 1 || d > new Date(Date.UTC(2024, m, 0)).getUTCDate()) return null;
  return { who, month: m, day: d, year: y >= 1880 ? y : undefined };
}

/** Everyone's birthday that the notes tell, each once, with the memory that says so. */
export function birthdaysIn(items) {
  const all = [];
  for (const item of items) if (!item.file) {
    if (!item.byJarvis) for (const found of [...item.text.matchAll(named), ...item.text.matchAll(born)]) {
      const who = found[1].trim().replace(/^my /i, "your ").replace(/^our /i, "your ");
      if (!notOthers.test(who)) all.push({ ...birthday(who, found, 2), id: item.id });
    }
    // A page about one person has only "Birthday: 3 May".
    const line = birthdayLine.exec(item.text);
    const whose = (item.title ?? /^#+\s*(?:person\s*:\s*)?(.+?)\s*#*\s*$/i.exec(item.text.split("\n")[0])?.[1])?.trim();
    if (line && whose && whose.length <= 40 && !whose.endsWith(":")) all.push({ ...birthday(whose, line, 1), id: item.id });
  }
  const seen = new Set();
  const once = all.filter((one) => one.who).reverse().filter((one) => {
    const key = `${one.who.toLowerCase()} ${one.month} ${one.day}`;
    return !seen.has(key) && seen.add(key);
  });
  // "Your sister Anna" and "Anna" with the same day are one person.
  return once.filter((one) => !once.some((other) => other !== one && other.month === one.month && other.day === one.day && one.who.toLowerCase().endsWith(` ${other.who.toLowerCase()}`)));
}

const TRACKING = /^tracking:\s*/i;
const amount = /(?<![\d.,:/-])([£$€])?(\d{1,3}(?:,\d{3})+|\d+)(\.\d+)?\s*(?:\/\s*10\b|out of (?:10|ten)\b|([\p{L}%°]+))?/u;
const datedLine = /^\s*[-*]?\s*\**(\d{4}-\d{2}-\d{2})\**\s*:?\s*(.*)$/;
const field = /^\s*(?:[-*+]\s+)?(?:\*\*([^*:|[\]]{1,30}?)\s*:\*\*|\*\*([^*:|[\]]{1,30}?)\*\*\s*:|(\p{L}[\p{L}\d /'’-]{0,29}?)\s*::?(?=\s))\s*(.+?)\s*$/u;
const UNITS = { hour: "hours", hr: "hours", hrs: "hours", h: "hours", minute: "minutes", min: "minutes", mins: "minutes", kilo: "kg", kilos: "kg", kilogram: "kg", kilograms: "kg", kgs: "kg", lbs: "lb", quid: "£", cup: "cups", page: "pages", step: "steps", mile: "miles" };
const KNOWN = new Set([...Object.keys(UNITS), ...Object.values(UNITS), ..."km kilometres metres metre m g gram grams stone litre litres l ml glass glasses reps sets calories kcal bpm % °c times points words pence".split(" ")]);
const LEAST_FIELDS = 3;

const reading = (words) => {
  const found = amount.exec(words);
  const unit = found?.[4]?.toLowerCase();
  return found && { value: Number((found[2] + (found[3] ?? "")).replaceAll(",", "")), unit: found[1] ?? (KNOWN.has(unit) ? UNITS[unit] ?? unit : "") };
};
const dayOf = (time) => new Date(time).toISOString().slice(0, 10);

/** Numbers by day: what the owner logs with Jarvis, and fields with a number that come back in several notes. */
export function tracksIn(items) {
  const tracks = new Map();
  const add = (name, day, words, id) => {
    const here = reading(words);
    if (!here) return;
    const key = wordsOf(name).sort().join(" ") || name.toLowerCase();
    const track = tracks.get(key) ?? tracks.set(key, { name: name[0].toUpperCase() + name.slice(1), points: [] }).get(key);
    track.points.push({ day, ...here, id });
    return track;
  };
  for (const item of items) if (!item.file && item.kind !== "fact") {
    const logged = item.title && TRACKING.test(item.title) ? item.title.replace(TRACKING, "").trim() : "";
    for (const line of item.text.split("\n")) {
      const dated = datedLine.exec(line);
      if (logged) {
        if (dated && isDay(dated[1])) (add(logged, dated[1], dated[2], item.id) ?? {}).logged = true;
        continue;
      }
      const found = !dated && !tick.test(line) && field.exec(line);
      const name = found && (found[1] ?? found[2] ?? found[3]).trim();
      if (name && name.split(" ").length <= 4 && amount.exec(found[4])?.index === 0) add(name, dayOf(item.created), found[4], item.id);
    }
  }
  return [...tracks.values()].filter((track) => track.logged || track.points.length >= LEAST_FIELDS).map(({ name, points }) => {
    const counted = new Map();
    for (const { unit } of points) if (unit) counted.set(unit, (counted.get(unit) ?? 0) + 1);
    const unit = [...counted].sort((one, other) => other[1] - one[1])[0]?.[0] ?? "";
    // Of several on one day the last one counts.
    const days = new Map(points.filter((point) => point.unit === unit || !point.unit).map((point) => [point.day, { day: point.day, value: point.value, id: point.id }]));
    return { name, unit, points: [...days.values()].sort((one, other) => (one.day < other.day ? -1 : 1)) };
  });
}

/** What a memory is called in a list, as in the app: its title, or else how it begins. */
export function nameOf({ title, text, kind }, most = 60) {
  const first = text.split("\n").find((line) => line.trim()) ?? "";
  const words = plain((title ?? (kind === "fact" ? text : first)).replace(/^\s*(?:#{1,6}\s+|[-*+]\s+(?:\[[ xX/]]\s*)?|>\s?)/, "")).replace(/\s+/g, " ").replace(/\.$/, "");
  return words.length <= most ? words || "Untitled" : `${words.slice(0, most).replace(/\s+\S*$/, "")}…`;
}

/** What of a memory can be looked at: the file that it was read from, and the sketches in it. */
export const lookedAt = ({ id, file, text }) => (file ? [id] : text.includes("(sketch:") ? [...new Set([...text.matchAll(/!\[[^\]\n]*]\(sketch:([0-9a-f]{8})\)/g)].map((found) => `sketch-${found[1]}`))] : []);

const BEGINNING = 160;

/** Everything that the page shows. Memories are named by their place in `memories`, which keeps it small. */
export function brainOf({ items, links, layers, topics, texts, pictures = new Map(), keys }) {
  const at = new Map(items.map((item, index) => [item.id, index]));
  const here = (ids) => [...new Set(ids)].map((id) => at.get(id)).filter((index) => index !== undefined);
  // With a link the page fetches them by itself, so it needs to know which they are, and the key to each.
  const seen = (item) => {
    const all = lookedAt(item).filter((id) => pictures.has(id));
    return all.length ? all.map((id) => (keys ? [pictures.get(id), id, keys.get(id)] : [pictures.get(id)])) : undefined;
  };
  return {
    made: Date.now(),
    memories: items.map((item) => ({
      id: item.id, name: nameOf(item), title: item.title ?? undefined, kind: item.kind, file: item.file ?? undefined, created: item.created, updated: item.updated,
      begins: plain(item.text.slice(0, BEGINNING * 2)).replace(/\s+/g, " ").slice(0, BEGINNING), text: texts ? item.text.slice(0, texts) : undefined,
      byJarvis: item.byJarvis || undefined, pictures: seen(item),
    })),
    links: links.map(here).filter((link) => link.length === 2),
    layers: layers && {
      shelves: layers.shelves.map((shelf) => ({ id: shelf.id, name: shelf.name, parent: shelf.parent ?? undefined, is: layers.wordFor(shelf), goal: shelf.goal ?? undefined, step: shelf.step ?? undefined, due: shelf.due ?? undefined, members: here(shelf.members) })),
      unsorted: here(layers.unsorted(items.map((item) => item.id))),
    },
    topics: topics.map(({ name, summary, members }) => ({ name, summary, members: here(members) })).filter((topic) => topic.members.length),
    tasks: items.flatMap((item, index) => tasksIn(item).map((task) => ({ ...task, in: index }))),
    birthdays: birthdaysIn(items).map(({ id, ...one }) => ({ ...one, in: at.get(id) })),
    tracks: tracksIn(items).map(({ points, ...track }) => ({ ...track, points: points.map(({ id, ...point }) => ({ ...point, in: at.get(id) })) })),
  };
}

// ---- The same in words, for an AI that can't show the page, and so that the others know what the owner is looking at ----

const MOST_LINES = 150;
const lines = (all) => (all.length > MOST_LINES ? [...all.slice(0, MOST_LINES), `… and ${all.length - MOST_LINES} more.`] : all).join("\n");
const counted = (count, one, many = `${one}s`) => `${count} ${count === 1 ? one : many}`;

export const VIEWS = ["map", "layers", "tasks", "calendar", "charts", "pictures"];

export function inWords(brain, view, month) {
  const name = (index) => `${brain.memories[index].name} [${brain.memories[index].id}]`;
  if (view === "map") {
    const beside = brain.memories.map(() => []);
    for (const [one, other] of brain.links) beside[one].push(other), beside[other].push(one);
    const linked = brain.memories.map((_, index) => index).filter((index) => beside[index].length).sort((one, other) => beside[other].length - beside[one].length);
    return `The brain map: ${counted(brain.memories.length, "memory", "memories")} and ${counted(brain.links.length, "link")}.\n${lines(linked.map((index) => `- ${name(index)} is linked to ${beside[index].map(name).join("; ")}`))}`;
  }
  if (view === "layers") {
    if (!brain.layers) return "The categories haven't come from the owner's phone yet.";
    const tree = (parent, depth) => brain.layers.shelves.filter((shelf) => shelf.parent === parent).flatMap((shelf) => [
      `${"  ".repeat(depth)}- ${shelf.name} (${shelf.is})${shelf.goal ? `, goal: ${shelf.goal}` : ""}${shelf.step ? `, next step: ${shelf.step}` : ""}${shelf.due ? `, due ${shelf.due}` : ""}`,
      ...tree(shelf.id, depth + 1), ...shelf.members.map((index) => `${"  ".repeat(depth + 1)}· ${name(index)}`),
    ]);
    return `The layers:\n${lines([...tree(undefined, 0), ...(brain.layers.unsorted.length ? ["- Not sorted", ...brain.layers.unsorted.map((index) => `  · ${name(index)}`)] : [])])}`;
  }
  if (view === "tasks") {
    const told = (task) => `- ${task.words}${task.due ? `, due ${task.due}${task.time ? ` ${task.time}` : ""}` : ""}${task.repeat ? `, ${task.repeat}` : ""} (in ${name(task.in)})`;
    const column = (state, title) => [`${title}:`, ...(brain.tasks.some((task) => task.state === state) ? brain.tasks.filter((task) => task.state === state).sort((one, other) => ((one.due ?? "9") < (other.due ?? "9") ? -1 : 1)).map(told) : ["- nothing"])];
    return `The task board:\n${lines([...column("to do", "To do"), ...column("doing", "Doing"), ...column("done", "Done")])}`;
  }
  if (view === "calendar") {
    const days = [];
    const add = (day, what) => day?.startsWith(month) && days.push([day, what]);
    for (const memory of brain.memories) add(dayOf(memory.created), `saved “${memory.name}” [${memory.id}]`);
    for (const task of brain.tasks) add(task.due, `${task.state === "done" ? "done" : "due"}: ${task.words}`);
    for (const one of brain.birthdays) add(`${month.slice(0, 4)}-${String(one.month).padStart(2, "0")}-${String(one.day).padStart(2, "0")}`, `birthday of ${one.who}`);
    for (const shelf of brain.layers?.shelves ?? []) add(shelf.due, `deadline of ${shelf.name}`);
    return `The calendar for ${month}:\n${days.length ? lines(days.sort((one, other) => (one[0] < other[0] ? -1 : one[0] > other[0] ? 1 : 0)).map(([day, what]) => `- ${day}: ${what}`)) : "Nothing in this month."}`;
  }
  if (view === "pictures") {
    const some = brain.memories.map((memory, index) => [index, (memory.pictures ?? []).reduce((sum, [pages]) => sum + pages, 0)]).filter(([, count]) => count);
    return some.length ? `What can be looked at with see_picture:\n${lines(some.map(([index, count]) => `- ${name(index)}: ${count}`))}` : "There are no pictures, sketches or PDFs here yet. They come from the owner's phone, with Jarvis Test 0.4.6 preview 35 or newer.";
  }
  const tops = (brain.layers?.shelves ?? []).filter((shelf) => !shelf.parent);
  const within = (shelf) => [...shelf.members, ...brain.layers.shelves.filter((one) => one.parent === shelf.id).flatMap(within)];
  return `The charts. Memories in each category: ${tops.map((shelf) => `${shelf.name} ${new Set(within(shelf)).size}`).join(", ") || "no categories yet"}.\n${brain.tracks.length ?
    lines(brain.tracks.map((track) => `- ${track.name}${track.unit ? ` (${track.unit})` : ""}: ${track.points.slice(-60).map((point) => `${point.day} ${point.value}`).join(", ")}`)) : "The owner tracks no numbers yet. They can say “log sleep 7 hours” to Jarvis."}`;
}
