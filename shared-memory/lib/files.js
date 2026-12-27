import { Refused } from "./refused.js";

/*
 * Files that the owner put here: any kind, whole, and stored nowhere else by Jarvis. Only the owner puts them here, from the
 * phone or the page behind the code, and only one that they picked. There is no tool for it, so an AI can't.
 *
 * A file comes and goes in pieces, because Vercel turns away anything over 4.5 MB. Each piece is locked by itself, with its
 * place in the file, so that none can be swapped for another. Until all are here, nobody sees the file.
 */

/** How large a piece is. All but the last are exactly this long. */
export const PIECE = 1_048_576;
export const LARGEST_FILE = 100_000_000;

/** Turso's free plan holds 5 GB, and the memories need room too. */
export const ROOM = 3_000_000_000;
const MOST_FILES = 5_000;

/** An upload that was cut off is thrown away after this. */
const LEFT_MS = 86_400_000;

/** Where the words that the phone read in a file stand, beside its pieces. */
const WORDS = -1;
const LONGEST_WORDS = 1_000_000;

/** How much of a file an AI reads at once, in bytes, and the largest picture that fits into an answer. */
const READ_AT_ONCE = 40_000;
const LARGEST_SEEN = 3_000_000;
const SEEN = ["image/jpeg", "image/png", "image/gif", "image/webp"];
const IN_WORDS = /^text\/|^application\/(?:json|xml|x-yaml|yaml|csv|x-ndjson)$|\+(?:json|xml)$/;
const WORDS_ENDING = /\.(?:txt|md|markdown|csv|tsv|json|jsonl|log|xml|html?|ya?ml|ini|srt|vtt|toml|sql|py|js|ts|kt|java|c|cpp|h|css|sh|r|tex|bib|ics|vcf)$/i;

const piecesOf = (size) => Math.max(1, Math.ceil(size / PIECE));
const isText = (value, most) => typeof value === "string" && value.length > 0 && value.length <= most;
const hex = (bytes) => Buffer.from(bytes).toString("hex");
const NONE = "There is no such file.";

export class Files {
  constructor(shared, vault) {
    this.shared = shared;
    this.vault = vault;
  }

  /** All that are whole, the newest first, and how much room there is. */
  async list() {
    const rows = await this.shared.read("SELECT id, at, size, box, EXISTS (SELECT 1 FROM pieces WHERE pieces.id = files.id AND number = ?) AS words FROM files WHERE done = 1 ORDER BY at DESC, id", WORDS);
    const files = rows.map(({ id, at, size, box, words }) => ({ id, ...this.opened(id, box), size, added: at, words: words === 1 }));
    return { files, used: files.reduce((sum, file) => sum + file.size, 0), room: ROOM, largest: LARGEST_FILE };
  }

  opened(id, box) {
    return this.vault.open(`file ${id}`, box);
  }

  async called(id) {
    const [row] = isText(id, 64) ? await this.shared.read("SELECT id, at, size, box FROM files WHERE id = ? AND done = 1", id) : [];
    return row && { id, ...this.opened(id, row.box), size: row.size, added: row.at };
  }

  /**
   * Begins a file. The reply says what it is called here and how long each piece must be.
   *
   * @param from Where the owner put it here, such as "phone".
   */
  async begin({ name, type, size }, from) {
    if (!isText(name, 200) || !name.trim() || /[\x00-\x1f]/.test(name)) throw new Refused("A file needs a name of up to 200 letters.");
    if (!Number.isSafeInteger(size) || size < 1) throw new Refused("That file is empty.");
    if (size > LARGEST_FILE) throw new Refused(`That file is too large. The most is ${LARGEST_FILE / 1e6} MB.`);
    const kind = isText(type, 120) && /^[\w.+-]+\/[\w.+-]+$/.test(type) ? type.toLowerCase() : "application/octet-stream";
    const id = crypto.randomUUID();
    await this.shared.whole(async (sql) => {
      const now = Date.now();
      await sql("DELETE FROM files WHERE done = 0 AND at < ?", now - LEFT_MS);
      await sql("DELETE FROM pieces WHERE id NOT IN (SELECT id FROM files)");
      const [{ many, used }] = await sql("SELECT count(*) AS many, coalesce(sum(size), 0) AS used FROM files");
      if (many >= MOST_FILES || used + size > ROOM) throw new Refused("There isn’t enough room left for that file. Delete some first.");
      await sql("INSERT INTO files(id, done, at, size, box) VALUES(?, 0, ?, ?, unhex(?))", id, now, size, hex(this.vault.close(`file ${id}`, { name: name.trim(), type: kind, from })));
    });
    return { id, piece: PIECE };
  }

  /** Takes one piece, counted from 0. The same one may come again, after an answer that was lost. */
  async put({ id, number, data }) {
    const [file] = isText(id, 64) ? await this.shared.read("SELECT size FROM files WHERE id = ? AND done = 0", id) : [];
    if (!file) throw new Refused(NONE);
    const bytes = typeof data === "string" && /^[A-Za-z0-9+/]*={0,2}$/.test(data) ? Buffer.from(data, "base64") : null;
    if (!Number.isInteger(number) || number < 0 || number >= piecesOf(file.size) || bytes?.length !== Math.min(PIECE, file.size - number * PIECE)) throw new Refused("That isn’t a piece of the file.");
    await this.keep(id, number, bytes);
    return {};
  }

  keep(id, number, bytes) {
    // The file may have been deleted meanwhile, and then its pieces must not stay behind.
    return this.shared.read("INSERT OR REPLACE INTO pieces SELECT ?, ?, unhex(?) WHERE EXISTS (SELECT 1 FROM files WHERE id = ? AND done = 0)", id, number, hex(this.vault.closeBytes(`piece ${id} ${number}`, bytes)), id);
  }

  /**
   * Says that every piece was sent. Only now can the file be seen.
   *
   * @param words What the phone read in a file that isn't text, such as a PDF.
   */
  async finish({ id, words }) {
    const [file] = isText(id, 64) ? await this.shared.read("SELECT size, done FROM files WHERE id = ?", id) : [];
    if (!file) throw new Refused(NONE);
    // The answer to the first time may have been lost.
    if (file.done) return {};
    if (isText(words, LONGEST_WORDS)) await this.keep(id, WORDS, Buffer.from(words));
    const [done] = await this.shared.read("UPDATE files SET done = 1, at = ? WHERE id = ? AND (SELECT count(*) FROM pieces WHERE id = files.id AND number >= 0) = ? RETURNING id", Date.now(), id, piecesOf(file.size));
    if (!done) throw new Refused("Some of the file is missing. Send it again.");
    return {};
  }

  async get({ id, number }) {
    const bytes = isText(id, 64) && Number.isInteger(number) && number >= 0 ? await this.piece(id, number) : null;
    if (!bytes) throw new Refused(NONE);
    return { data: bytes.toString("base64") };
  }

  async piece(id, number) {
    const [row] = await this.shared.read("SELECT box FROM pieces WHERE id = ? AND number = ? AND EXISTS (SELECT 1 FROM files WHERE id = ? AND done = 1)", id, number, id);
    return row ? this.vault.openBytes(`piece ${id} ${number}`, row.box) : null;
  }

  /** Deletes a file for good, or an upload that the owner stopped. */
  async drop({ id }) {
    if (!isText(id, 64)) throw new Refused(NONE);
    await this.shared.whole(async (sql) => {
      await sql("DELETE FROM pieces WHERE id = ?", id);
      await sql("DELETE FROM files WHERE id = ?", id);
    });
    return {};
  }

  /** What the owner's own devices may do, each with its name. */
  async does(sent, from) {
    const [name, ...others] = Object.keys(sent ?? {});
    const given = sent?.[name];
    if (others.length || typeof given !== "object" || given === null || !["list", "begin", "put", "finish", "get", "drop"].includes(name)) throw new Refused("That can’t be done with files.");
    return name === "begin" ? this.begin(given, from) : this[name](given);
  }

  // ---- For other AIs, which only read ----

  /**
   * What an AI can read of a file, a stretch at a time.
   *
   * @param from Where to go on, in bytes.
   * @returns `{ file }` with either `text` and `goesOnAt`, or `picture`, or neither when it can't be read here. Null when there is no such file.
   */
  async read(id, from) {
    const file = await this.called(id);
    if (!file) return null;
    const words = await this.piece(id, WORDS);
    if (words) return { file, ...stretch(words.subarray(from, from + READ_AT_ONCE + 4), from, words.length) };
    if (SEEN.includes(file.type) && file.size <= LARGEST_SEEN) return { file, picture: await this.bytes(file, 0, file.size) };
    if (!IN_WORDS.test(file.type) && !WORDS_ENDING.test(file.name)) return { file };
    const bytes = await this.bytes(file, from, Math.min(file.size, from + READ_AT_ONCE + 4));
    // Whatever its name says, this isn't text.
    return bytes.includes(0) ? { file } : { file, ...stretch(bytes, from, file.size) };
  }

  async bytes(file, from, to) {
    const all = [];
    for (let number = Math.floor(from / PIECE); number * PIECE < to; number++) {
      const start = number * PIECE;
      all.push((await this.piece(file.id, number)).subarray(Math.max(0, from - start), to - start));
    }
    return Buffer.concat(all);
  }
}

/** The text in these bytes, which begin at [from] of [size], without half a letter at either end. */
function stretch(bytes, from, size) {
  const inLetter = (at) => at < bytes.length && (bytes[at] & 0xc0) === 0x80;
  let start = 0;
  while (from > 0 && start < 3 && inLetter(start)) start++;
  let end = Math.min(bytes.length, READ_AT_ONCE);
  for (let back = 0; back < 3 && end > start && inLetter(end); back++) end--;
  return { text: bytes.toString("utf8", start, end).replace(/^\ufeff/, ""), goesOnAt: from + end < size ? from + end : undefined };
}
