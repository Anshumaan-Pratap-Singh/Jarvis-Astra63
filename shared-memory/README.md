# Shared memory

Lets other AIs search what Jarvis remembers and add to it, over the Model Context Protocol. It runs as two functions on Vercel's free plan, with a Turso database from Vercel's marketplace. Nothing here is online until the owner says so.

- The phone sends every memory and note to `/owner`, and takes over what others added. Whatever is forgotten on the phone goes from here at the next sync.
- An AI connects to `/mcp` with a key of its own, sent as `Authorization: Bearer …`. It can search, list the newest and, if allowed, add. It can't change or delete anything.
- Only the SHA-256 of a key is ever stored. The phone's own is the variable `PHONE_CODE`, which Jarvis fills in when it opens Vercel.
- Memories are stored readably, because they have to be searched. Whoever controls the Vercel account can read them.

Vercel sets `TURSO_DATABASE_URL` and `TURSO_AUTH_TOKEN` when the database is added. The tests use made-up memories and a database in a file:

```
npm install
npm test
```
