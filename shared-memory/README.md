# Shared memory

Lets other AIs search what Jarvis remembers and add to it, over the Model Context Protocol. It runs as three functions on Vercel's free plan, with a Turso database from Vercel's marketplace. Nothing here is online until the owner says so.

- The phone sends a fingerprint of every memory and note to `/owner`, then the words of those that are missing, and takes over what others added. Whatever is forgotten on the phone goes from here at the next sync.
- The owner's PC uses `/owner` too, with a key that the phone made for it. It can send what the owner did there and ask for what the phone has, and nothing else. Its changes wait here until the phone has dealt with them, and until then the phone's own list can't undo them.
- An AI connects to `/mcp` with a key of its own, sent as `Authorization: Bearer …`. It can search by words and by meaning, read a memory or a whole topic, list the newest, narrow both down to a topic or to when something was saved or changed, and see whether the memory works. If allowed, it can also add, change what a memory says, and delete. Changes and deletions wait here until the phone does them, because its copy is the real one. Five or more deletions by one AI within a day are only done once the owner has said yes on the phone. The tools tell it to do so only when the owner asks. An app from before 0.4.6, preview 31 asks the owner about each of them.
- The owner's categories are here too, with the topics in them and what is in each (from preview 32 of the app). An AI can list them, read one, and narrow a search down to one. If its key may change things, it can also sort memories into categories, take them out, and make, rename, move or remove categories. That is shown to every AI at once, waits here as an order, and the phone carries it out at its next sync. In doubt the tools tell the AI to ask the owner where something goes. The phone's own sorting never undoes it.
- `show_brain` opens one interactive page, the same in every AI: the app's own brain map in 3D, the layers, the task board, the calendar, charts, pictures and a search. AIs that support [MCP Apps](https://modelcontextprotocol.io/extensions/apps/overview), such as Claude and ChatGPT, show it in the chat. The others get the same in words, and a link to `/see` that opens the page in a browser for an hour. The page is `page/brain.html`, put together by `lib/page.js`. It holds no memories itself. What lies behind a link is stored encrypted, with a key that stands after the `#` in the link, so neither the server nor the database can open it afterwards. Tasks, birthdays and numbers are read from the notes by `lib/seen.js`, with the app's marks. Numbers come from "Tracking" notes and from fields that come back in three or more notes, so a number that is only mentioned in a sentence is missing here.
- Search by meaning uses EmbeddingGemma 2 (text only, 4 bits, 174 MB), inside the function, which stays just under Vercel's 250 MB. `npm install` downloads it and checks its SHA-256. Without it, search goes by words only.
- Pictures, sketches and the first 40 pages of each PDF come here from preview 35 of the app, as JPEGs that are at most 1,568 dots long and hold no place or time. Each is stored encrypted with a key of its own, which is worked out from the key to the memories. `see_picture` shows one to an AI. The files themselves stay on the phone.
- Only the SHA-256 of a key is ever stored. The phone's own is the variable `PHONE_CODE`, which Jarvis fills in when it opens Vercel.
- Everything the owner said is stored encrypted (AES-256-GCM), see `lib/vault.js`. The key to it is worked out from the phone's own key, which comes with each request and is never stored. Each AI's key opens a copy of it that only that key can open. So a copy of the database, or a look into Turso, shows no memory. What can be seen: how many there are, their sizes, the names of the AIs and when each was last here.
- What this doesn't protect from: the server has to open memories for a moment to search them and to answer an AI, so whoever can change its code on Vercel could read them then. An AI that has been given a key reads what it finds, and so does the company behind it.
- An AI whose key is older than this encryption is let in at the phone's first visit after it has tried.

Vercel sets `TURSO_DATABASE_URL` and `TURSO_AUTH_TOKEN` when the database is added. The tests use made-up memories and a database in a file:

```
npm install
npm test
```

`test/serve.js` runs it on this computer for `TwoDevicesTest` in `core/`.
