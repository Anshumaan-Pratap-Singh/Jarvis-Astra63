import { createHash, randomBytes, timingSafeEqual } from "node:crypto";
import { invitation, isPass, isSecret, newSecret, passFor, stepOf } from "./codes.js";
import { Memories } from "./memory.js";
import { Refused } from "./refused.js";
import { closedWith, keyOfPage, lockOf, openedWith, Vault } from "./vault.js";

/*
 * Who gets in. The owner needs two things: a key, which stands behind the # in their link, and a code from their authenticator
 * app. The first key is made when the page is first opened, by whoever knows the SETUP_CODE that the owner gave Vercel.
 *
 * An AI (a "guest") needs a token that the owner's page made for it. Every token has the key to the memories behind a lock
 * that only this token opens, so none can be made without the owner.
 */

/** How long the page stays open without asking the server anything, how many wrong codes are taken, and how long the door is shut then. */
const SIGNED_IN_MS = 30 * 60_000;
const WRONG_CODES = 5;
const SHUT_MS = 15 * 60_000;
const LONGEST_SHUT_MS = 86_400_000;

/** So long can a new browser fetch what was passed to it. */
const HANDED_MS = 5 * 60_000;

const SHORTEST_SETUP_CODE = 8;
const MOST_GUESTS = 30;
const SEEN_MS = 60_000;

/** What an AI that signs in gets: a code for a moment, then a token for an hour, and one with which it gets the next two. */
const GRANT_MS = 5 * 60_000;
const ACCESS_MS = 3_600_000;
const REFRESH_MS = 90 * 86_400_000;
/** An answer may get lost, so a used refresh token still works for a moment. */
const AGAIN_MS = 60_000;

export const newKey = () => randomBytes(32).toString("base64url");
/** Keys are 32 random bytes, so their plain hash can't be guessed back. */
export const hashOf = (key) => createHash("sha256").update(key).digest("hex");
const hex = (bytes) => Buffer.from(bytes).toString("hex");
const same = (one, other) => timingSafeEqual(Buffer.from(hashOf(one)), Buffer.from(hashOf(other)));

const secretIn = (key, box) => openedWith(keyOfPage(key), "codes", box).toString();
const signedIn = (secret, missed, now = Date.now()) => ({ state: "in", pass: passFor(secret, now + SIGNED_IN_MS), missed });

export class Entry {
  /** @param setupCode What the owner typed into Vercel. Without it nobody can begin. */
  constructor(store, setupCode) {
    this.store = store;
    this.setupCode = (setupCode ?? "").trim();
  }

  // ---- The owner ----

  /** How things stand for whoever has [key], or for somebody without one. `memories` is only there for the owner, signed in. */
  async owner(key, pass) {
    const [owner] = await this.store.read("SELECT * FROM owner");
    // Until a code stands before the page there is nothing behind it, so whoever knows the setup code may begin again.
    if (!owner || (!owner.codes && owner.hash !== hashOf(key ?? ""))) return { state: this.setupCode.length >= SHORTEST_SETUP_CODE ? "setup" : "unready" };
    if (!key || owner.hash !== hashOf(key)) return { state: "gone" };
    if (!owner.codes) return { state: "new" };
    const secret = secretIn(key, owner.codes);
    if (!isPass(secret, pass, SIGNED_IN_MS, owner.since)) return { state: "code", ...(owner.shut > Date.now() && { shut: owner.shut }) };
    return { state: "in", pass: passFor(secret, Date.now() + SIGNED_IN_MS), memories: new Memories(this.store, Vault.ofGuest(key, owner.vault)) };
  }

  /** Gives the brain to whoever knows the setup code, as long as it belongs to nobody. */
  async begin(key, code) {
    return this.guarded("setup", async (sql) => {
      const [owner] = await sql("SELECT codes FROM owner");
      if (owner?.codes) return { state: "gone" };
      if (this.setupCode.length < SHORTEST_SETUP_CODE) return { state: "unready" };
      if (!same(String(code ?? "").trim(), this.setupCode)) return null;
      await sql("INSERT OR REPLACE INTO owner(one, hash, vault) VALUES(1, ?, unhex(?))", hashOf(key), hex(Vault.fresh().behind(lockOf(key))));
      return { state: "new" };
    });
  }

  /** What the authenticator app needs. Nothing of it is kept until [protect]. */
  invitation = () => invitation(newSecret());

  /** Puts a code before the page, once the owner has shown that their app gives the right one. */
  async protect(key, secret, code) {
    const step = isSecret(secret) ? stepOf(secret, code, 0) : null;
    if (step === null) return { state: "new", wrong: true };
    const [done] = await this.store.read("UPDATE owner SET codes = unhex(?), step = ? WHERE hash = ? AND codes IS NULL RETURNING one", hex(closedWith(keyOfPage(key), "codes", Buffer.from(secret))), step, hashOf(key));
    return done ? signedIn(secret, 0) : { state: "gone" };
  }

  /** Takes a code. Each wrong one is counted before the next is looked at, so guessing many at once doesn't help. */
  async enter(key, code) {
    return this.store.whole(async (sql) => {
      const [owner] = await sql("SELECT codes, wrong, shut, step FROM owner WHERE hash = ? AND codes IS NOT NULL", hashOf(key));
      if (!owner) return { state: "gone" };
      if (owner.shut > Date.now()) return { state: "code", shut: owner.shut };
      const secret = secretIn(key, owner.codes);
      const step = stepOf(secret, code, owner.step);
      if (step !== null) {
        await sql("UPDATE owner SET wrong = 0, shut = 0, step = ?", step);
        return signedIn(secret, owner.wrong);
      }
      const { wrong, shut } = missed(owner.wrong);
      await sql("UPDATE owner SET wrong = ?, shut = ?", wrong, shut);
      return { state: "code", wrong: true, ...(shut && { shut }) };
    });
  }

  /** For what must not be done by somebody who only found the browser open. */
  async confirm(key, code) {
    const answer = await this.enter(key, code);
    if (answer.shut) throw new Refused("Too many wrong codes. Wait a quarter of an hour.");
    if (answer.state !== "in") throw new Refused("That code isn’t right. Each code works once, so wait for the next one.");
  }

  /** Lets an owner who lost their authenticator app set up another one. It takes their link and the setup code. */
  async lostApp(key, code) {
    return this.guarded("setup", async (sql) => {
      const [owner] = await sql("SELECT one FROM owner WHERE hash = ?", hashOf(key));
      if (!owner) return { state: "gone" };
      if (this.setupCode.length < SHORTEST_SETUP_CODE) return { state: "unready" };
      if (!same(String(code ?? "").trim(), this.setupCode)) return null;
      await sql("UPDATE owner SET codes = NULL, wrong = 0, shut = 0, step = 0, since = ?", Date.now());
      return { state: "new" };
    });
  }

  /** Makes the owner's link worth nothing and gives them another one. The code stays the same. Every browser is signed out. */
  async newLink(key, code) {
    await this.confirm(key, code);
    const next = newKey();
    return this.store.whole(async (sql) => {
      const [owner] = await sql("SELECT vault, codes FROM owner WHERE hash = ?", hashOf(key));
      const secret = secretIn(key, owner.codes);
      const now = Date.now();
      await sql("UPDATE owner SET hash = ?, vault = unhex(?), codes = unhex(?), since = ?", hashOf(next), hex(Vault.ofGuest(key, owner.vault).behind(lockOf(next))), hex(closedWith(keyOfPage(next), "codes", Buffer.from(secret))), now);
      return { key: next, ...signedIn(secret, 0, now) };
    });
  }

  /** Keeps what a browser that is signed in passes to a new one, for a few minutes. */
  async hand(to, box) {
    await this.store.whole(async (sql) => {
      await sql("DELETE FROM handed WHERE at < ?", Date.now() - HANDED_MS);
      await sql("INSERT OR REPLACE INTO handed(id, at, box) VALUES(?, ?, ?)", hashOf(to), Date.now(), box);
    });
  }

  /** What was passed to this browser, or undefined. */
  async handed(to) {
    return (await this.store.read("SELECT box FROM handed WHERE id = ? AND at > ?", hashOf(to), Date.now() - HANDED_MS))[0]?.box;
  }

  /** Signs every browser out but this one. */
  async signOutOthers(key) {
    const now = Date.now();
    const [owner] = await this.store.read("UPDATE owner SET since = ? WHERE hash = ? RETURNING codes", now, hashOf(key));
    return signedIn(secretIn(key, owner.codes), 0, now);
  }

  /** Counts wrong tries of something that has no owner yet. [work] returns null when the try was wrong. */
  async guarded(name, work) {
    return this.store.whole(async (sql) => {
      const [tries] = await sql("SELECT wrong, shut FROM tries WHERE name = ?", name);
      if (tries?.shut > Date.now()) return { wrong: true, shut: tries.shut };
      const done = await work(sql);
      if (done) {
        // Only the right code counts as one. Otherwise asking in vain would make room for more guesses.
        if (done.state === "new") await sql("DELETE FROM tries WHERE name = ?", name);
        return done;
      }
      const { wrong, shut } = missed(tries?.wrong ?? 0);
      await sql("INSERT OR REPLACE INTO tries VALUES(?, ?, ?)", name, wrong, shut);
      return { wrong: true, ...(shut && { shut }) };
    });
  }

  // ---- AIs ----

  /** Whose token this is, or null. */
  async guest(token) {
    const hash = hashOf(token);
    const [row] = await this.store.read("SELECT guests.id, name, may_add, used, vault FROM tokens JOIN guests ON guests.id = tokens.guest WHERE hash = ? AND kind IN ('key', 'access') AND (until IS NULL OR until > ?)", hash, Date.now());
    if (!row) return null;
    if ((row.used ?? 0) < Date.now() - SEEN_MS) await this.store.read("UPDATE guests SET used = ? WHERE id = ?", Date.now(), row.id);
    return { name: row.name, mayAdd: row.may_add === 1, memories: new Memories(this.store, Vault.ofGuest(token, row.vault)) };
  }

  async guests() {
    // A sign-in that was never finished isn't an AI that was let in.
    const rows = await this.store.read("SELECT id, name, may_add, made, used, EXISTS (SELECT 1 FROM tokens WHERE guest = guests.id AND kind = 'key') AS key FROM guests WHERE EXISTS (SELECT 1 FROM tokens WHERE guest = guests.id AND (until IS NULL OR until > ?)) ORDER BY made DESC", Date.now());
    return rows.map((row) => ({ id: row.id, name: row.name, mayAdd: row.may_add === 1, made: row.made, used: row.used, key: row.key === 1 }));
  }

  /** Lets an AI in with a key that the owner gives it. The key is shown once and kept nowhere. */
  async letIn({ name, mayAdd }, memories) {
    return this.store.whole(async (sql) => {
      const guest = await this.newGuest(sql, name, mayAdd);
      return { key: await this.newToken(sql, memories.vault, guest, "key", null) };
    });
  }

  async newGuest(sql, name, mayAdd) {
    await sql("DELETE FROM tokens WHERE until < ?", Date.now());
    await sql("DELETE FROM guests WHERE id NOT IN (SELECT guest FROM tokens)");
    if ((await sql("SELECT count(*) AS n FROM guests"))[0].n >= MOST_GUESTS) throw new Refused("Too many AIs are connected. Disconnect one first.");
    const id = crypto.randomUUID();
    await sql("INSERT INTO guests(id, name, may_add, made) VALUES(?, ?, ?, ?)", id, name, mayAdd ? 1 : 0, Date.now());
    return id;
  }

  async newToken(sql, vault, guest, kind, until, about) {
    const token = newKey();
    await sql("INSERT INTO tokens VALUES(?, ?, ?, ?, unhex(?), ?)", hashOf(token), guest, kind, until, hex(vault.behind(lockOf(token))), about === undefined ? null : JSON.stringify(about));
    return token;
  }

  async change(id, { mayAdd }) {
    await this.store.read("UPDATE guests SET may_add = ? WHERE id = ?", mayAdd ? 1 : 0, id);
  }

  /** From now on its tokens open nothing. */
  async sendAway(id) {
    await this.store.whole(async (sql) => {
      await sql("DELETE FROM tokens WHERE guest = ?", id);
      await sql("DELETE FROM guests WHERE id = ?", id);
    });
  }

  // ---- AIs that sign in by themselves, see oauth.js ----

  /** The code that the AI swaps for its first tokens. @param asked What it asked for, which must be the same then. */
  async grant({ name, mayAdd }, asked, memories) {
    return this.store.whole(async (sql) => this.newToken(sql, memories.vault, await this.newGuest(sql, name, mayAdd), "code", Date.now() + GRANT_MS, asked));
  }

  /** Swaps a code or a refresh token, once. [fits] says whether it belongs to whoever sent it. Null when it is worth nothing. */
  async swap(token, kind, fits) {
    return this.store.whole(async (sql) => {
      const hash = hashOf(token);
      const [row] = await sql("SELECT guest, vault, about FROM tokens WHERE hash = ? AND kind = ? AND until > ?", hash, kind, Date.now());
      if (!row) return null;
      // A code is gone after the first try, whether that was right or not.
      if (kind === "code") await sql("DELETE FROM tokens WHERE hash = ?", hash);
      const about = JSON.parse(row.about);
      if (!fits(about)) return null;
      if (kind === "refresh") await sql("UPDATE tokens SET until = min(until, ?) WHERE hash = ?", Date.now() + AGAIN_MS, hash);
      const vault = Vault.ofGuest(token, row.vault);
      const now = Date.now();
      await sql("DELETE FROM tokens WHERE until < ?", now);
      return {
        access: await this.newToken(sql, vault, row.guest, "access", now + ACCESS_MS), seconds: ACCESS_MS / 1000,
        refresh: await this.newToken(sql, vault, row.guest, "refresh", now + REFRESH_MS, { client: about.client }),
      };
    });
  }

  /** Forgets everybody but the owner. */
  async sendAllAway() {
    await this.store.whole(async (sql) => {
      await sql("DELETE FROM tokens");
      await sql("DELETE FROM guests");
    });
  }
}

/** What one more wrong try leads to. */
function missed(before) {
  const wrong = before + 1;
  return { wrong, shut: wrong % WRONG_CODES ? 0 : Date.now() + Math.min(SHUT_MS * 2 ** Math.min(wrong / WRONG_CODES - 1, 10), LONGEST_SHUT_MS) };
}
