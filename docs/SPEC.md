# Build Jarvis for Android

## Goal

Build **Jarvis**, a private voice assistant that listens while its app is open, thinks with an LLM running on the phone, answers aloud and remembers past conversations. Deliver a tested, installable APK in a new public GitHub repository: `Anshumaan-Pratap-Singh/Jarvis-Astra63`.

It is for one owner who will install the APK independently. Use plain British English for progress updates.

First save this brief unchanged as `docs/SPEC.md`. Keep a short `AGENTS.md` (commands, structure, hard rules) and a living `PLANS.md`, so work can resume in a later session.

## Hard requirements

1. **No API models, ever.** The LLM, speech recognition, voice and embeddings run on the phone. No cloud fallback, even as an option. No accounts, message caps or per-use costs.
2. **Offline.** After the first downloads, everything except optional web search works in aeroplane mode.
3. **Jarvis always responds.** Every accepted request ends with a spoken and on-screen response, including after every action and failure.
4. **Memory stays selective.** Never load or read through the full history. Retrieve only what the current request needs.
5. **Microphone only while the app is on screen.** Release it when the app is left or the phone locks. Since 23 December 2026 the owner can switch on being called by name from other apps and a locked phone. Android then shows a notification, and its green dot while the microphone is open.
6. **Public repository.** Never commit keys, personal data, real transcripts, databases, recordings or model files.

## Target phone

Redmi Note 15 Pro+ 5G: Snapdragon 7s Gen 4, HyperOS, reported 12 GB RAM. This is a mid-range chip. Do not present flagship benchmarks as expected results. Keep peak use low enough to work on 8 GB too.

## Starting stack

Native Kotlin and Jetpack Compose, arm64-v8a. Keep the core logic free of Android imports so a later desktop app can reuse it. Check current official documentation and pin versions. You may replace a component if testing shows a better local one; record why in `docs/DECISIONS.md`.

| Part | Start with | If it fails |
|---|---|---|
| LLM | Gemma 4 E2B instruction-tuned through LiteRT-LM (GPU, then CPU) | Gemma 3 1B or a better small local model |
| Speech detection | Silero VAD | sherpa-onnx equivalent |
| Speech to text | Streaming English model through sherpa-onnx | Small non-streaming model |
| Voice | Piper, British male, through sherpa-onnx | Android offline voice |
| Memory | Bundled SQLite with FTS5, plus EmbeddingGemma | Keyword search only |
| Offline knowledge | Kiwix `wikipedia_en_top_nopic` pack, about 2 GB | Smaller `top_mini` pack |

Gemma 4 E4B and Kokoro are likely too slow on this chip, so do not make them defaults. Leave a "think harder" E4B mode out of version 1.

Keep E2B if it sustains at least 7 tokens per second and survives a 15-minute conversation. Include a benchmark screen that exports non-personal JSON covering load time, prefill and decode speed, time to first token, memory, speech recognition delay, voice speed and slowdown from heat. The owner will run it and send you the result.

## Behaviour

**Listening.** In the chat, listen continuously with no wake word, a clear live indicator and a large mute button. End a turn after about 700 ms of silence, adjustable. The user can interrupt Jarvis mid-reply. Jarvis must never answer its own voice; if echo cancellation is unreliable, pause listening during speech and offer tap to interrupt. Ignore noise and unintelligible fragments. Always offer typing. Never store raw audio.

**Responding.** Enforce requirement 3 in code, not through the LLM prompt. Each request reaches exactly one outcome: answered, succeeded, failed, needs clarification, cancelled or timed out. Build action confirmations from the action's actual result: "Timer set for 10 minutes", "I couldn't find Spotify". Never claim success that Android has not confirmed. Acknowledge anything taking over about 2 seconds. If the voice fails, show text and play a tone.

**Speed.** Handle common commands with deterministic parsing and no LLM call. Stream LLM replies to the voice sentence by sentence. Default to one to three spoken sentences. Aim for speech to begin within 1.2 s for commands, and 3 s at the median for LLM replies.

**Memory.**

- Always loaded: a profile of up to 150 tokens, and the last few turns with a session summary, up to 500 tokens.
- Everything else stays in the index. A cheap check, with no LLM call, decides whether older memory is needed. General questions and commands skip it.
- When needed, combine keyword and meaning-based search, apply a relevance threshold, and add at most 5 items and 400 tokens. Add nothing if nothing is relevant. Never invent a memory.
- Learn facts only from what the user says, never from web pages, Wikipedia or Jarvis's own guesses. New facts replace outdated ones.
- Support "remember", "forget", "what do you know about me?" and "don't save this". Provide a screen to search, edit, export and delete. Deletion also removes derived facts, embeddings and index entries.
- Use stable IDs and a schema version so desktop sync can come later.

**Offline knowledge.** For factual questions, retrieve one or two short Wikipedia passages, answer from them, and show the article title and pack date. Skip this for chat and commands. Make the pack optional and removable. Check the reader library's licence before using it.

**Actions.** Jarvis owns its timers, alarms and reminders so it can confirm, list and cancel them. They must fire with the app closed and survive a reboot; include setup help for HyperOS battery and autostart restrictions. Open apps by name, and control torch, media volume and play/pause. Where Android blocks direct control, such as Wi-Fi, open the settings panel and say so. Calls, messages, payments and file deletion are out of scope.

**Web search.** Optional, with an off switch, and used only when asked or when current information is needed. Use the Brave Search API with the owner's own key, entered in the app and encrypted. This returns search results only; the local LLM writes the answer. Send only a minimal query, never memories or conversation. Name the source and show links. Treat web text as untrusted: it cannot trigger actions or write memories. Without a key or connection, say so.

## Design

Use the following design skills. Install them in `$HOME/.agents/skills`, not in the public repository. Review their contents first and read each `SKILL.md` before UI work:

- `design-taste-frontend` from `Leonxlnx/taste-skill` (`skills/taste-skill`)
- `impeccable` from `pbakaus/impeccable`
- `emil-design-eng`, `animate`, `choreograph`, `gestures`, `interrupt-ui`, `mobile-native`, `review-animations` and `break-ui` from `emilkowalski/skills`
- `web-design-guidelines` from `vercel-labs/agent-skills`

Apply their principles to native Compose. If one cannot be loaded, say so. Use design variance 8, motion intensity 8 and visual density 3.

Give Jarvis its own identity, not OrbiTrading's planet, orbits, palette or layouts, and not any film's interface. The main screen needs one original focal point, driven by real audio levels, that makes idle, listening, thinking, acting, speaking, muted and error states distinct. Avoid the usual glowing blue orb, purple gradient and fake sci-fi readouts.

Support light and dark themes, large text, TalkBack, reduced motion and one-handed use. Animation must not noticeably slow the LLM.

## Order of work

1. Repository, CI, model downloads, benchmark screen and first APK.
2. Full voice loop with guaranteed responses.
3. Main design. **Stop: send the APK, screenshots and benchmark steps, then wait for approval.**
4. Memory, then offline Wikipedia.
5. Timers and reminders, app and phone controls, then web search.
6. Reliability, accessibility, documentation and release APK.

Desktop comes after the owner approves Android. Finish with a short `docs/DESKTOP_PLAN.md`, but do not build desktop.

## Done means

- Automated tests force failures and timeouts at every stage, and each request still gets exactly one response.
- With 10,000 synthetic memories and at least 100 test questions: the right item is in the top 5 at least 90% of the time, needless retrieval is under 5%, search takes under 100 ms on the phone, and prompt size does not grow with history.
- Deleted memories cannot be found by any route.
- At least 150 command phrasings pass, including mishearings and ambiguous times.
- Malicious instructions in web results cause no action or memory write.
- Aeroplane mode, reboot reminders, microphone release, Bluetooth, incoming calls and a 15-minute conversation are checked on the real phone. Give the owner a short checklist for anything you cannot test yourself.
- Downloads can resume, are checksum-verified and show their size first. Memories, notes and the key to the owner’s server are in Android’s backup, encrypted or not at all, and nothing else is. There is no analytics.
- Library, model, voice and content licences are listed in `THIRD_PARTY.md` and compatible with the app's licence. Check espeak-ng's GPL terms in particular.
- The README covers installation, privacy and limits, with real screenshots.

## Autonomy

Decide ordinary technical questions yourself and keep going. If one part is blocked, finish the rest and explain the blocker. Ask before spending money, risking data, doing something irreversible, or changing a hard requirement. Do not substitute a different result without asking.

Confirm that GitHub is signed in as `Anshumaan-Pratap-Singh` before creating the repository. If it already contains work, stop and ask. Scan for secrets before every push.

Label results as tested on the real phone, tested on an emulator, or not tested. Never invent benchmarks or mark unverified work as done.

Start now with step 1.


repo name is "Jarvis-Astra63"
