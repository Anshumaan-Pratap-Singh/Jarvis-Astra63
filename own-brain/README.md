# Own brain

A second brain on a website of its own: memories and linked notes on a 3D map, sorted into categories, with tasks, a calendar, charts and files. Claude and other AIs can use it once its owner lets them in. It needs no app and no other server, and everything is controlled on its page.

It runs on Vercel's free plan, with a Turso database from Vercel's marketplace. Whoever sets it up has a copy of their own, which shares nothing with anybody else's.

## How it works

- `/brain` is the owner's page. It takes a key, which stands behind the `#` in the link, and a 6-digit code (RFC 6238). `lib/entry.js` decides who gets in: the page asks for a code each time that it is opened, and after five minutes out of sight. `lib/control.js` holds everything that only the owner can do.
- A new device shows a QR code, and one that is signed in scans it. The key goes across locked, so the server passes on something that it can't open there (`page/brain-door.js`).
- `/mcp` is for AIs, over the Model Context Protocol. They sign in with OAuth 2.1 (`lib/oauth.js`), or use a key that the owner made. Each may only read, or also change things. The tools are in `lib/mcp.js`. The bare address and `/brain` answer an AI in the same way, for owners who leave `/mcp` out.
- `search_memory` finds the note that fits best and then follows its links, up to three steps. What is linked directly counts, and what is further away only if it fits the question. It searches everywhere only with `everywhere`, which AIs are told to use only when the owner says so.
- Five or more deletions by AIs within a day wait for the owner's yes. What was changed or deleted can be put back for 30 days.
- Everything the owner said is stored encrypted (AES-256-GCM), see `lib/vault.js`. The database alone shows only ids, sizes, times and the names of the AIs. The server has to open memories for a moment to search them, so whoever can change its code on Vercel could read them then, and an AI that was let in reads what it finds.
- Search by meaning uses EmbeddingGemma 2 (text only, 4 bits, 174 MB) inside the function. `npm install` downloads it and checks its SHA-256. Without it, search goes by words only.
- PDFs and Office files can be stored but not read by an AI. Backups don't have files in them.

## Try it on a computer

```
npm install
npm test
node test/serve.js /tmp/brain.db 4810 "a setup code"
```
