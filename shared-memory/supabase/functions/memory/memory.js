const MOST_ITEMS = 5_000;
const MOST_WAITING = 500;
const LONGEST = 2_000;

/** A mistake in what was sent, in words that the sender may see. */
export class Refused extends Error {}

/**
 * The owner's memories and notes, as his phone last sent them, and what other AIs added since.
 *
 * The phone decides what is true. Each sync replaces its whole side, so whatever was forgotten there goes from here too.
 * An addition waits here until the phone has taken it, and AIs can already find it meanwhile.
 */
export class SharedMemory {
  /** @param sql A connection from postgres.js. */
  constructor(sql) {
    this.sql = sql;
  }

  /** Whose key this is: the phone's has no name. Null for a key that nobody has. */
  async whose(hash) {
    const [key] = await this.sql`update jarvis.keys set used = ${Date.now()} where hash = ${hash} returning name, may_add`;
    return key ? { phone: key.name === null, name: key.name, mayAdd: key.may_add } : null;
  }

  // ---- For the phone ----

  async sync({ items, links, keys, taken }) {
    if (items.length > MOST_ITEMS) throw new Refused(`At most ${MOST_ITEMS} memories fit.`);
    const pairs = links.map(([one, other]) => [one, other].sort()).filter(([one, other]) => one !== other);
    await this.sql.begin(async (sql) => {
      // Two syncs at once would undo each other's work.
      await sql`select pg_advisory_xact_lock(6302)`;
      await sql`delete from jarvis.items where source is not null and id = any(${taken})`;
      await sql`delete from jarvis.items where source is null and id <> all(${items.map((item) => item.id)})`;
      await sql`
        insert into jarvis.items (id, kind, text, source, created, updated)
        select id, kind, text, null, created, updated from jsonb_to_recordset(${sql.json(items)}) as sent(id text, kind text, text text, created bigint, updated bigint)
        on conflict (id) do update set kind = excluded.kind, text = excluded.text, source = null, created = excluded.created, updated = excluded.updated
        where (items.kind, items.text, items.created, items.updated, items.source) is distinct from (excluded.kind, excluded.text, excluded.created, excluded.updated, null)`;
      // A link to an addition stays for as long as the addition waits.
      await sql`
        delete from jarvis.links where (first, second) not in (select link->>0, link->>1 from jsonb_array_elements(${sql.json(pairs)}) as link)
          and not exists (select from jarvis.items where source is not null and id in (first, second))`;
      await sql`insert into jarvis.links select link->>0, link->>1 from jsonb_array_elements(${sql.json(pairs)}) as link on conflict do nothing`;
      await sql`delete from jarvis.links where not exists (select from jarvis.items where id = first) or not exists (select from jarvis.items where id = second)`;
      await sql`delete from jarvis.keys where name is not null and hash <> all(${keys.map((key) => key.hash)})`;
      // Never touches the phone's own key.
      await sql`
        insert into jarvis.keys (hash, name, may_add) select hash, name, "mayAdd" from jsonb_to_recordset(${sql.json(keys)}) as sent(hash text, name text, "mayAdd" boolean)
        on conflict (hash) do update set name = excluded.name, may_add = excluded.may_add where keys.name is not null`;
    });
    const added = await this.sql`select id, text, source, created from jarvis.items where source is not null order by created, id limit 100`;
    const others = await this.linkedTo(added.map((item) => item.id));
    return {
      added: added.map((item) => ({ ...item, created: Number(item.created), links: (others.get(item.id) ?? []).map((other) => other.id) })),
      keys: (await this.sql`select hash, used from jarvis.keys where name is not null`).map((key) => ({ hash: key.hash, used: key.used && Number(key.used) })),
    };
  }

  /** Leaves only the phone's key, so that the owner can switch sharing on again. */
  async wipe() {
    await this.sql.begin(async (sql) => {
      await sql`delete from jarvis.links`;
      await sql`delete from jarvis.items`;
      await sql`delete from jarvis.keys where name is not null`;
    });
  }

  // ---- For other AIs ----

  async search(query, limit) {
    // Each word by itself, so that nothing in the query is read as search syntax, and any of them is enough.
    const asked = [...new Set(query.toLowerCase().match(/[\p{L}\p{M}\p{N}]+/gu) ?? [])].slice(0, 20);
    return this.shown(await this.sql`
      with asked as (select string_agg(part::text, ' | ')::tsquery as query from (select plainto_tsquery('english', jarvis.plain(word)) as part from unnest(${asked}::text[]) as word) as parts where numnode(part) > 0)
      select items.* from jarvis.items, asked where words @@ query order by ts_rank(words, query, 1) desc, updated desc limit ${limit}`);
  }

  async recent(limit) {
    return this.shown(await this.sql`select * from jarvis.items order by updated desc, id limit ${limit}`);
  }

  async add(text, others, source) {
    if (text.length > LONGEST) throw new Refused(`Keep a memory to one idea, in ${LONGEST} characters or fewer.`);
    if (holdsSecret(text)) throw new Refused("Passwords, PINs and card numbers are never kept here.");
    return this.sql.begin(async (sql) => {
      await sql`select pg_advisory_xact_lock(6302)`;
      const [{ count }] = await sql`select count(*)::int from jarvis.items where source is not null`;
      if (count >= MOST_WAITING) throw new Refused("Too many additions are waiting for the owner's phone. Ask the owner to open Jarvis.");
      const [same] = await sql`select id from jarvis.items where lower(text) = lower(${text}) limit 1`;
      if (same) return { id: same.id, known: true };
      const known = (await sql`select id from jarvis.items where id = any(${others})`).map((item) => item.id);
      const missing = others.find((other) => !known.includes(other));
      if (missing) throw new Refused(`There is no memory with the id ${missing}.`);
      const id = crypto.randomUUID();
      const now = Date.now();
      await sql`insert into jarvis.items (id, kind, text, source, created, updated) values (${id}, 'note', ${text}, ${source}, ${now}, ${now})`;
      for (const other of known) {
        const [first, second] = [id, other].sort();
        await sql`insert into jarvis.links values (${first}, ${second}) on conflict do nothing`;
      }
      return { id, known: false };
    });
  }

  // ---- Reading ----

  /** What each of these is linked to, by id. */
  async linkedTo(ids) {
    const found = new Map(ids.map((id) => [id, []]));
    if (ids.length === 0) return found;
    const rows = await this.sql`
      select near.one, items.id, items.text from (
        select first as one, second as other from jarvis.links where first = any(${ids})
        union all select second, first from jarvis.links where second = any(${ids})
      ) as near join jarvis.items on items.id = near.other order by items.created, items.id`;
    for (const { one, id, text } of rows) found.get(one).push({ id, text });
    return found;
  }

  async shown(items) {
    const others = await this.linkedTo(items.map((item) => item.id));
    return items.map((item) => ({
      id: item.id, kind: item.kind, text: item.text, addedBy: item.source ?? "the owner's phone",
      updated: new Date(Number(item.updated)).toISOString().slice(0, 10), linkedTo: others.get(item.id),
    }));
  }
}

/** The phone checks again with stricter rules before it takes anything over. */
export function holdsSecret(text) {
  if (/\b(?:password|passcode|passphrase|pin(?: (?:code|number))?|cvv|cvc|security code|api key|secret key)\b\s*(?:is|are|=|:)/i.test(text)) return true;
  return (text.match(/\d(?:[ -]?\d){12,18}/g) ?? []).some((number) => {
    const digits = number.replace(/\D/g, "").split("").reverse().map(Number);
    return digits.reduce((sum, digit, at) => sum + (at % 2 ? (digit * 2 > 9 ? digit * 2 - 9 : digit * 2) : digit), 0) % 10 === 0;
  });
}
