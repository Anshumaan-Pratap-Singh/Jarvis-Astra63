# Shared memory

Lets other AIs search what Jarvis remembers and add to it, over the Model Context Protocol. It runs as two functions on Vercel's free plan, with a Turso database from Vercel's marketplace. Nothing here is online until the owner says so.

- The phone sends a fingerprint of every memory and note to `/owner`, then the words of those that are missing, and takes over what others added. Whatever is forgotten on the phone goes from here at the next sync.
- An AI connects to `/mcp` with a key of its own, sent as `Authorization: Bearer …`. It can search by words and by meaning, read a memory or a whole topic, list the newest and, if allowed, add. The tools tell it to do so only when the owner asks. It can't change or delete anything.
- Search by meaning uses bge-small-en-v1.5, about 34 MB, inside the function. `npm install` downloads it and checks its SHA-256. Without it, search goes by words only.
- PDFs and pictures stay on the phone. Only their text comes here.
- Only the SHA-256 of a key is ever stored. The phone's own is the variable `PHONE_CODE`, which Jarvis fills in when it opens Vercel.
- Memories are stored readably, because they have to be searched. Whoever controls the Vercel account can read them.

Vercel sets `TURSO_DATABASE_URL` and `TURSO_AUTH_TOKEN` when the database is added. The tests use made-up memories and a database in a file:

```
npm install
npm test
```
