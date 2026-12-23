# Shared memory

Lets other AIs search what Jarvis remembers and add to it, over the Model Context Protocol. It is one Supabase function with a small Postgres schema, and fits Supabase's free plan. Nothing here is online until the owner says so.

- The phone sends every memory and note to `/memory/owner`, and takes over what others added. Whatever is forgotten on the phone goes from here at the next sync.
- An AI connects to `/memory/mcp` with a key of its own, sent as `Authorization: Bearer …`. It can search, list the newest and, if allowed, add. It can't change or delete anything.
- Only the SHA-256 of a key is ever stored. To let the phone in, put its code into the database once: `insert into jarvis.keys (hash) values ('…')`.
- Memories are stored readably, because they have to be searched. Whoever controls the Supabase project can read them.

To test it with made-up memories, start an empty Postgres 15 or newer. The tests delete its schema `jarvis` first.

```
npm install
TEST_DB_URL=postgres://postgres@127.0.0.1:5432/postgres npm test
```
