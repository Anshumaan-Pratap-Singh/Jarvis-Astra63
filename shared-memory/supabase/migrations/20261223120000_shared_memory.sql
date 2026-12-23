-- Its own schema, which Supabase's public web interface does not serve. Only the function "memory" gets in, as the database's owner.
create schema jarvis;
revoke all on schema jarvis from public;

-- "Café" and "cafe" are one word. Only accents go, because Hindi writes its vowels as marks too.
create function jarvis.plain(text) returns text language sql immutable strict parallel safe set search_path = ''
  return regexp_replace(normalize($1, nfd), '[\u0300-\u036f]', '', 'g');

-- "source" is null for what the phone sent, and otherwise the AI that added it.
create table jarvis.items (
  id text primary key,
  kind text not null check (kind in ('fact', 'note')),
  text text not null,
  source text,
  created bigint not null,
  updated bigint not null,
  words tsvector generated always as (to_tsvector('pg_catalog.english', jarvis.plain(text))) stored
);
create index items_words on jarvis.items using gin (words);
create index items_updated on jarvis.items (updated desc);

create table jarvis.links (first text not null, second text not null, primary key (first, second), check (first < second));
create index links_second on jarvis.links (second);

-- SHA-256 of each key, never a key. The one whose name is null belongs to the phone.
create table jarvis.keys (hash text primary key check (hash ~ '^[0-9a-f]{64}$'), name text, may_add boolean not null default false, used bigint);
create unique index keys_phone on jarvis.keys ((name is null)) where name is null;

-- No policies, so if the schema were ever served by mistake, it would still show nothing.
alter table jarvis.items enable row level security;
alter table jarvis.links enable row level security;
alter table jarvis.keys enable row level security;
