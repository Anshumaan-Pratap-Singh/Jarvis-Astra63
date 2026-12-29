# Own brain

A second brain on a website of its own: memories and linked notes on a 3D map, sorted into categories, with tasks, a calendar, charts and files. Claude and other AIs can use it once its owner lets them in. It needs no app and no other server, and everything is controlled on its page.

It runs on Vercel's free plan, with a Turso database from Vercel's marketplace. Whoever sets it up has a copy of their own, which shares nothing with anybody else's.

## Set it up

1. Make up a setup code of at least 8 characters and write it down.
2. [Open Vercel with everything filled in](https://vercel.com/new/clone?repository-url=https%3A%2F%2Fgithub.com%2FAnshumaan-Pratap-Singh%2FJarvis-Astra63%2Ftree%2Fmain%2Fown-brain&project-name=my-brain&repository-name=my-brain&env=SETUP_CODE&envDescription=Make%20up%20a%20code%20of%20at%20least%208%20characters%20and%20write%20it%20down.%20It%20makes%20the%20brain%20yours.&stores=%5B%7B%22type%22%3A%22integration%22%2C%22integrationSlug%22%3A%22tursocloud%22%2C%22productSlug%22%3A%22database%22%2C%22protocol%22%3A%22storage%22%7D%5D), sign in with GitHub, add the free Turso database, type your setup code at `SETUP_CODE`, and deploy.
3. Open the address that Vercel gives you, followed by `/brain`. Type the setup code, scan the QR code with an authenticator app, type its 6 digits, and save your link.
4. Give your AI the same address, followed by `/mcp`, as a custom connector. It sends you to your page, where you let it in.

Keep the link and the setup code. The link is the key to everything that is stored, so without it nobody can open the brain again. The setup code replaces a lost authenticator app.

## Bring a copy up to date

A copy doesn't update itself. Nothing that is remembered is in it, so it can be replaced at any time.

1. Save a backup under Controls.
2. Download [this repository as a ZIP](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/archive/refs/heads/main.zip) and unpack it.
3. On GitHub, open your copy, press Add file, then Upload files. Drag in everything that is inside the folder `own-brain`, but not the folder itself, and commit directly to the main branch.
4. Vercel deploys it by itself. The link, the setup code, the memories and the AIs that are connected all stay.

## How it works

- `/brain` is the owner's page. It takes a key, which stands behind the `#` in the link, and a 6-digit code (RFC 6238). `lib/entry.js` decides who gets in: the page asks for a code each time that it is opened, and after five minutes out of sight. `lib/control.js` holds everything that only the owner can do.
- A new device shows a QR code, and one that is signed in scans it. The key goes across locked, so the server passes on something that it can't open there (`page/brain-door.js`).
- `/mcp` is for AIs, over the Model Context Protocol. They sign in with OAuth 2.1 (`lib/oauth.js`), or use a key that the owner made. Each may only read, or also change things. The tools are in `lib/mcp.js`.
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
