# Saraswati

Saraswati is a private voice assistant for Android. The language model, speech recognition, voice and memory all run on the phone. It answers questions, draws interactive pictures, sets timers, alarms and reminders, remembers what you tell it, and controls the torch, volume and media.

This is a development build for one owner. [PLANS.md](PLANS.md) says exactly what has been tested, and where.

| Speaking | A graph to touch | Settings |
| --- | --- | --- |
| ![Saraswati speaking, with the words it hasn't said yet fainter](docs/images/chat.png) | ![A graph whose dot follows a finger](docs/images/picture.png) | ![Settings for listening and the voice](docs/images/settings.png) |

These are drawn by the app's own code in a test, not photographed on a phone.

## Install

You need an arm64 phone with Android 10 or newer, about 12 GB of memory for the larger models, and Wi-Fi for the first downloads.

1. Open the APK on the phone. Allow installation from the app you opened it with, if Android asks.
2. Open **Models** and download one. Start with Gemma 4 E2B (2.48 GB). Downloads can be paused and resumed, and each file is checked before use.
3. Go to the chat and type a message. The first load of a model can take a few minutes. Later loads are faster.
4. To talk, open **Menu**, then **Settings**, and download speech recognition (171 MB). Back in the chat, tap **Talk** and allow the microphone.
5. In **Settings**, allow notifications so that alarms can ring. On a Xiaomi phone, follow the extra battery and autostart steps too.

The previews, `dev.jarvis.astra63.compare`, are a separate app from the v0.1.1 [diagnostic release](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/releases/tag/v0.1.1). Each keeps its own downloads.

## Use

- **Switch model in the chat.** Tap the model's name at the top. Every model sees the same conversation and the same memories.
- **Ask for a picture:** "plot x cubed minus 3x", "chart Monday 3, Tuesday 5", "show me a pendulum", then "make it faster". Touch it, drag its dot or move its sliders. Say exactly what to draw and it appears at once. Anything looser goes to the model, which is good at charts and diagrams and poor at drawings.
- **Hearing:** speech is recognised on the phone. An optional 663 MB download hears each sentence a second time and makes fewer mistakes.
- **Voice:** Saraswati starts speaking after the first few words. It uses your phone’s own voice, or one of three natural voices that are an optional 145 MB download: Iris, Plato and Brahma. Choose it under **Voice** in the menu.
- **Talk or type.** Saraswati listens only while the chat is on screen. It stops listening while it thinks or speaks, so tap **Stop** to interrupt.
- **Commands** work without waiting for the language model: "set a timer for ten minutes", "remind me to call Mum at six", "what alarms do I have?", "torch on", "volume 40 per cent", "open Spotify".
- **Memory:** "remember that my sister is called Priya", "what do you know about me?", "forget my old address", "don't save this". **Settings** has a screen to search, edit, export and delete memories.
- **Linked notes:** "note this: …" saves a note, and Saraswati offers to link it to related ones. **Memories and notes** shows everything as balls, one for each, with a line between linked ones. A few make a web, and hundreds make a brain. A list beside it can be searched, edited and exported.
- **Links inside notes:** write `[[` and pick a note. Pressing the link opens it. **Save as Markdown files** gives you everything in a ZIP that any app, and Obsidian, can open.
- **Keep a web page:** share it to **Save to Saraswati**, or paste its address into a new note.
- **Shape your notes:** headings, bold, lists, checklists you can tick, tables and quotes, from a bar above the keyboard. Begin with a template (meeting, lecture, book, person, decision, day) or keep a note as a template of your own.
- **Categories and topics:** notes sit in topics, subtopics and categories, such as "People to remember" and "Projects I'm currently pursuing". Saraswati sorts them, you can sort them by hand, and a note can be in two places. What you place stays there. "Sort my notes" sorts everything now, and "how far are you with sorting?" tells you how much is done. Other AIs that you let in see the same categories, and can sort notes into them when you ask.
- **People:** everyone has a place of their own, by their full name. If two share a first name, Saraswati asks whom a note is about.
- **Places and Education:** places that you visited, want to visit or liked are kept by country and city. University work goes into modules and topics, and Saraswati asks you when a note could belong to several. If Saraswati isn't sure where a place is, say so, as in "Dishoom is in London".
- **Change what is kept:** "in my note about the party, change Friday to Monday", "add eggs to my shopping note". Other AIs that you let in can change and delete memories when you ask them to, and five or more deletions always need your yes.
- **Disagreements:** before a note, memory or decision is saved, Saraswati tells you if a note says otherwise. Say "override" to save it anyway.
- **Tasks and dates:** ticks from all notes in one list, on a board and in a calendar, with due dates that ring, repeats, birthdays, and a page for each project. Try "add a task to call the bank tomorrow".
- **Ask your notes:** "make a table of my open tasks", "log my weight as 72 kg", "show me a chart of my weight", "give me a rundown of my week".
- **Long talk, pictures and PDFs:** talk at length and get a tidy note, split a long note, read the words in a picture (an optional 21 MB download), and mark passages in a PDF that become linked notes. A quick sketch can go inside any note.
- **Snapshots:** once a month Saraswati keeps how your memories and notes are, for a year. **Settings, Backup** brings back what is missing, and a note shows its earlier versions.
- **Better memory search** is an optional, experimental 165 MB download that looks for meaning as well as words.
- **Offline Wikipedia** is optional: about 283 MB for introductions, or about 3.2 GB for whole articles.
- **Web search** is free and needs no account, but it is off until you turn it on in **Settings**.

## Privacy

- Chats, memories and speech are processed on the phone. There is no account and no analytics.
- Saraswati connects to the internet only to download files you ask for (from Hugging Face, GitHub and Kiwix), to search the web if you turned that on (with Tavily, Firecrawl, Wikipedia and Open-Meteo), to read your Gmail if you signed in, and to reach your own PC if you connected one. What goes to the PC is encrypted from one end to the other, also when it passes through one of iroh's relays.
- Your calendar and emails can only be read. Android and Google refuse Saraswati anything else. An email goes from Google to the phone, never to another service, and questions about them are left out of what Saraswati learns about online.
- A web search sends only the words of the question, after removing emails, long numbers, postcodes, street addresses and "my …" phrases. It cannot recognise a friend's name, so take care what you ask it to search for.
- Audio is never stored. The microphone closes when you leave the chat, unless you switch on **Being called** in Settings. Then a small model on the phone waits for "Hey Saraswati" and understands nothing else.
- Memories, notes, the newest 20 MB of their files, and the key to your own server are in Android's backup, so that they come back when you install Saraswati again. That goes to your Google account, only if Google's backup is on, and only encrypted with your screen lock. Chats aren't in it.
- Text from Wikipedia and the web can never trigger an action or become a memory.
- Reminders appear in full over the lock screen when they ring.

## Limits

- Small models make mistakes. Check anything that matters.
- A picture shows what you asked for about a quarter of the time with Gemma 4 E2B, and about half with E4B, in a test of 56 unusual requests.
- Memory found the right fact for about 83% of test questions, so Saraswati will sometimes miss something you told it.
- Saraswati cannot make calls, send messages, pay for anything or delete files.
- It cannot set repeating alarms, change an existing alarm, or choose music.
- Speech recognition and commands are for British English. A television in the room will be transcribed.
- Follow-up questions such as "how old is he?" don't search Wikipedia.
- HyperOS can stop alarms after a restart if autostart is off. Saraswati cannot detect that.
- The torch goes off if Android closes Saraswati.

## Measure the models

**Models** has a comparison of every downloaded model and a 15-minute test. **Save benchmark JSON** writes measurements only, without prompts or replies.

## Build

Install JDK 21 and Android SDK Platform 36 with Build Tools 36.0.0.

```sh
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Add `-PsideBySide` to build the app that the previews are made of. The APK is `app/build/outputs/apk/debug/app-debug.apk`.

See [the brief](docs/SPEC.md), [technical decisions](docs/DECISIONS.md), [licences](THIRD_PARTY.md), [delivery status](PLANS.md) and [the desktop plan](docs/DESKTOP_PLAN.md).
