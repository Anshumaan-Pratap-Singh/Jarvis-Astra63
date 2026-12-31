# Jarvis tracker

What is done and what is left. Updated on 31 December 2026.

A box is ticked only when it works on the owner's phone, or when a phone isn't needed to prove it. "Built" means that the tests pass but nobody has seen it work on the phone yet. Measurements and test evidence are in [PLANS.md](PLANS.md).

## At a glance

| Part | State |
| --- | --- |
| Chat, models, voices, timers, memory, offline Wikipedia | Working, sent up to 0.4.5 |
| Graphs and pictures | Working. Zoom, asymptotes and more ready-made pictures are left |
| Speed on the owner's phone | Fourth result on 27 December 2026 (preview 40): 59 or 60 pictures a second at home, while he hears and in all pages, but the ball at 53 while he loads and speaks and 55 while he thinks. Preview 41 draws the ball ahead for that. Waiting for the fifth result |
| New look: Neurons | In the app since preview 36, waiting for the owner's phone |
| 0.4.6 features | Built, waiting for the owner's phone. Zoom by voice and asymptotes are left |
| Jarvis on a PC, and the phone thinking with it | Built, waiting for the owner's PC and phone |

## Saraswati, and real shapes

- [ ] A flat map of the memories with rings around the one that is tapped, on the website (server 5.4) and in the app (preview 53). Tried with made-up memories in a browser, at the size of a computer and of a phone. Not yet seen on a phone
- [ ] Preview 45 on the phone: ball 33 at home, 43 to 49 in a request, all on the processor. Preview 47 gives it back to the chip; the phone has to confirm it
- [ ] Any file can be uploaded to the memory server after a yes, from the app, the share menu and the brain page (server 3.9, preview 49). Core, app and server tests pass. Not yet tried on a phone
- [ ] Backups are .zip files, can be shared, and any older or repacked one can be restored (preview 47). Core and app tests pass. Not yet tried on a phone
- [ ] The app is called Saraswati, without "Test" (preview 46)
- [ ] No images or videos are made for now, the app says so, and the settings can delete the files for it (preview 45). Core and app tests pass. Not yet seen on a phone
- [ ] The new name in every text, in what is said and in the call (preview 43). Core and app tests pass. Not yet seen on a phone
- [ ] A listener for "Hey Saraswati" (preview 43). With made-up voices that it never heard: 85 in 100 calls in English, 94 in Hindi, 67 when very fast, 85 and 92 with noise 10 dB below. Two mistakes in 4.3 hours of talk and reading. Not yet tried on a phone
- [ ] 1,469 things from real models, each looked at by eye, with their makers named under Licences, and anything else read up before it is drawn (preview 43, and from 44 on another colour goes to a flower's petals and not to its stem). Core tests open every one. Not yet seen on a phone

## Surviving a new installation

- [ ] Memories, notes and the key to the server come back by themselves from the owner's Google backup, and a new key never deletes the server's copy (server 3.8, live since 27 December 2026, and preview 42). Core, app and server tests pass, with the phone's real code against the real server. On an emulator the notes came back after deleting and installing, and nothing was backed up without encryption ([run 52114013502](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/52114013502)). Not yet tried on a phone

## The brain in other AIs

- [ ] The brain map without a blur of light, with its neurons spread out (server 5.2, live since 29 December 2026, and preview 52). Checked with 9 to 1,000 made-up memories in a browser. Not yet seen on the phone or in Safari
- [ ] The website holds the main copy of the memories, and the phone and the PC follow it (server 5.0, live since 29 December 2026, and preview 51). It moves by itself, only when both have exactly the same. Core and server tests pass, with the phone's real code against the real server and the move cut off at each step. Not yet tried on a phone
- [ ] One interactive page with the brain map, layers, tasks, calendar, charts and search, the same in every AI (memory server 3.4, 26 December 2026). Tested with made-up memories in the reference host for MCP Apps and, with a link, in a browser the size of a phone. Not yet seen inside Claude or ChatGPT
- [ ] Sketches, pictures and PDF pages in other AIs (server 3.5, preview 35). Core and server tests pass. On the emulator the preview passed writing and drawing in the notes ([run 51991358805](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51991358805)) and the screens, and it passed on the ARM machine ([run 51994066606](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51994066606)). Sending pictures from a real phone, and the page inside the real Claude or ChatGPT, haven't been seen yet

- [ ] The page at an address that lasts, `/brain`, behind a link and a 6-digit code from an authenticator app, and kept up to date (server 3.6). Server tests pass, and in a browser with made-up memories setting it up, signing in, wrong codes, signing out, cancelling the key and changes that arrive while it is open all worked. Used by the owner on 26 December 2026

- [ ] The page as nerve cells, the look that the owner chose, with the key out of the address and a button that copies the link (server 3.7). Server tests pass. In a browser with made-up memories every view, signing in and out, tapping a cell, a chat's frame, a screen 360 dots wide, 0 to 1,000 memories and a browser without 3D worked. With the same software drawing it shows about four times as many frames as the preview that lagged on the owner's phone. Not yet seen on a real phone

## Jarvis on a PC

Built on 23 December 2026. How it is made is in [docs/DESKTOP_PLAN.md](docs/DESKTOP_PLAN.md).

- [ ] The window with the three characters, the chat, pictures, models, memories and the phone's place. Seen on Linux
- [ ] Language models on the PC. LFM3 1.7B answered on a computer's processor. No graphics card has been tried
- [ ] Gemma 4 12B and 26B, on the PC only, as the owner asked on 23 December 2026 (version 0.5.1). 12B also said what is in a picture. Both answered a question on a computer's processor. With 16 GB of memory, 4 cores and an empty cache, 12B took 4.9 s to the first word and wrote about 4 pieces of words a second. 26B doesn't fit in that much memory, so its speed there says nothing. Neither has been tried on a graphics card
- [ ] Each model on the PC can be set to the graphics card, the processor or automatic. Automatic keeps 26B on the processor
- [ ] The phone uses the PC's model first and its own otherwise. Tested between two devices in one process, without iroh's servers, and never between a real phone and a real PC
- [ ] Version 0.5.2 keeps its libraries in its own folder instead of unpacking them into the temporary one, after two virus scanners guessed that 0.5.1 was harmful (23 December 2026). Microsoft Defender found nothing in 0.5.2. What the two say of it is for the owner to see
- [ ] Version 0.5.2 also keeps models, chats and memories outside the folder of the app. Until then installing a new version deleted them. It says so when it can't open, and opening it twice shows the window
- [ ] Gemma 4 12B wrote filler words of its vocabulary on the owner's graphics card with 8 GB (23 December 2026), and why isn't known. From 0.5.3 a model on a PC's graphics card is asked something easy first, and every reply is watched. If it's nonsense, the model goes on on the processor, and Automatic remembers it for that version. Tried with a made-up fault only
- [ ] Bonsai 2 9B on the PC, on trial in 0.5.4 (the owner said yes on 23 December 2026). Only a graphics card can run it, so it couldn't be tried here. Its small sister with the same design, Qwen3.5 0.8B, answered and described a picture on a processor
- [ ] Each PC version is published as a release with the installer itself, not a zip (asked for on 23 December 2026)
- [ ] The phone and the PC share one memory (version 0.5.5, and the phone app from preview 21). Built: both against the real server, with changes made apart, broken connections and lost databases, and the finished PC app with a real connection on Linux. Not tried on the owner's phone and PC
- [ ] Speaking and listening on the PC, in 0.5.6 (asked for on 24 December 2026). On a Linux computer with made-up sound devices the whole app heard a question, answered it and said the answer aloud. Not tried with a real loudspeaker, microphone or human voice on a PC
- [ ] Names without a stutter on the PC, in 0.5.7 (asked for on 24 December 2026). 0.5.6 had the phone's fault: of 15 sentences with names, "Dharma" lost its start in all three voices and one name was swallowed. With the phone's fix, Brahma's name came out whole in all nine of its sentences and nothing was swallowed. The recogniser still writes "Harma" for Dharma, and no person has listened to it on a PC
- [ ] The faster voices, learned names, "Undo that" and the owner's own sounds for words on the PC, in 0.5.12 (24 December 2026). On a Linux computer the copy made 7.4 seconds of speech in a second, and the download 3.1. On an imitation of a processor with AVX only, the copy also works and took half as long. The finished app answered a sum, a spoken question and "No, I said Euston", took back a memory, and spoke for 18 seconds without a gap. Not timed on a real old processor, so Jarvis tries both there and keeps the faster one
- [ ] Debates aloud on the PC, in 0.5.13 (24 December 2026). In 0.5.12 a debate could only be read: the part before the first speaker has no words, and the voice gave up there. On a Linux computer Plato and Brahma argued aloud for the 60 seconds that were recorded, one after the other. Not heard on a real PC
- [ ] Processors from before about 2013. On the owner's PC 0.5.1 ended at once, at an instruction for multiplying and adding in one step that his processor doesn't have. 0.5.2 has a second way of drawing for those. An imitation of such a processor ended at the same place before. With the finished 0.5.2 for Windows it opens the window, and LFM3 answers. Its speed on a real one isn't known
- [ ] Photos and the text of files go along with a question
- [ ] Installer for Windows
- [ ] Listening and speaking on the PC
- [ ] Wikipedia and web search on the PC
- [ ] Mac

## Neurons, the look since preview 36

- [x] Balls of dots instead of the eye, the stone head and the face, with movements for all they do, and "dance", "jump" and "spin"
- [x] The nerve web behind every screen, the menu as seven cells, a cell for each place, the full-screen alarm and the icon
- [x] What the three say about their looks is true for balls of dots
- [ ] One Jarvis instead of the three, a ball of only dots, who answers only to "Hey Jarvis" (built, preview 41)
- [ ] The voice is chosen by itself: Iris, Plato, Brahma or System (built, preview 41)
- [ ] "A lotus flower" and other things named with their kind become the ready-made shape (built, preview 41)
- [ ] The owner may choose another name than Jarvis
- [ ] The owner's verdict, and how many pictures a second his phone draws
- [ ] Remove the code for the old figures from `cpp/shaders.h` and `cpp/face.cpp`

## The look before: Iris, Plato and Brahma

The owner chose three characters to replace the Thread look. He can switch between them.

**The prototype**

- [x] Iris: an eye of thousands of amber fibres round a glass lens
- [x] Plato: 49,000 dots on his ancient portrait, with a jaw, lips, brows and eyelids that move
- [x] Brahma: a realistic bearded face in dots, with a gold crown and a sun halo. Head only, without a body, arms or lotus. He had four heads until the owner asked for one, with as many dots as Plato (23 December 2026)
- [x] Brahma's face, brows, moustache, beard, forehead marks and crown fitted to the owner's picture
- [x] Resting, listening, thinking, searching and speaking for all three, and chanting for Brahma
- [x] Brahma recites the opening of the Rigveda to himself while he thinks
- [x] Plato and Brahma mouth each word: EE stretches the lips, OO rounds them, M, B and P close them, F and V tuck the lower lip, and the tongue lifts for L
- [x] Teeth made one by one, with rounded edges

**In the app**

- [ ] The three characters in place of the Thread look, on the main screen (built)
- [ ] A switch between them that the app remembers (built)
- [ ] They listen, think, search and speak when Jarvis does (built)
- [ ] Their mouths follow the words that Jarvis is really saying (built: the app listens to the voice itself, 60 ms from the true place on average)
- [ ] An expression only when the words give a reason for one (built)
- [ ] Each one calls itself by its own name (built)
- [ ] The character comes apart into dots that become the 3D picture, and back (built)
- [ ] No Credits button. Plato's scan needs one line in the licences list, because its licence (CC BY 4.0) asks for it
- [ ] Colours of the settings, chats and pictures follow the chosen character (built)
- [ ] Smooth on the owner's phone, and still when nothing happens. The owner wants the lag gone, not reduced
  - Preview 2 was "way laggier", even idle, and crashed (owner's phone, 23 December 2026). Its limiter timed the graphics chip and slowed the character to 2 to 5 frames a second whenever the chip took over 4 ms to answer. The new memory reader also went through the whole old chat with the model.
  - Preview 3 keeps 60 frames a second, or 30 while the model thinks, and gives a slow phone fewer dots instead (tried in a browser that imitates a 120 Hz phone). On the owner's phone it was "still INCREDIBLY LAGGY", and the characters disappeared after a while
  - Preview 4 has no web page any more. The app draws the characters itself, on a thread and a layer of their own. On the owner's phone it was "still a little laggy but it's definitely better". The lag came "usually when thinking" and "when rendering a shape like 3d"
  - Preview 5 draws the characters on the processor, in C++, so that the graphics chip is the model's alone (the owner: "keep them separated fully"). On a computer, three threads take 4 to 8 ms for speaking characters, and up to 13 ms for a still Iris right after she starts. No phone has measured it. The speed report in settings now has a line about it. Requests were also read, and pictures made, on the thread that moves the screen, and both have left it
  - On the owner's phone preview 5 runs, but "Brahma is laggier than before". Preview 6 takes away the invisible solid head and the sun disc behind him, and his picture takes 3 ms instead of 7 to 8 on a computer (Plato 4 to 5)
  - On the owner's phone preview 6 left most of Brahma's dots out, and the voices "keep pausing". The voice, the drawing and the model wanted the same processor. In preview 7 the voice goes first, drawing happens 30 times a second while a character thinks or speaks, and Plato and Brahma always keep all their dots
  - On the owner's phone preview 7 was "relatively laggy still", "the speech is still pausing", and "when I opened the app, Plato's dots reduced in number". The dots were all there, but a busy phone got a picture of half the sharpness, and it never came back. In preview 8 the sharpness never changes, the voice has fast cores of its own, the drawing and the hearing use the others, and only the pace of the drawing gives way, for a moment
  - On the owner's phone preview 8 was "still low fps on characters". A speed report from that hour, which didn't name its build, says why: 20.8 ms for each picture (76 ms at most) of 813 by 1808 points on the processor, so about 24 pictures a second. No pauses were reported in the speech, which was made at 1.0 times the speed of speech in 5 steps. In preview 9 the graphics chip draws the characters whenever the language model isn't using it, at 60 pictures a second, and the processor only does while the model works, so the two stay apart. When the chip turns out to be slow, the processor takes over again (built, not run on any phone. On a computer both pictures look the same)
  - With preview 12 the owner found Brahma, and probably Plato, "very laggy", and Iris too, "especially when thinking or even just initializing", which is when the processor draws. In preview 13 the drawing on the processor is written anew. The picture is drawn in bands that stay in the memory next to a processor core, the light on Brahma's dots is worked out for a quarter of them at a time, each part of a face only moves the dots that it reaches, and Iris's front fibres are drawn first, so that the hidden ones cost little. On one thread of a computer Brahma and Plato now take about 4 ms instead of 10 to 12, and Iris about 9.5 ms instead of 17 to 26. No dots or fibres were left out, and the pictures match those of the graphics chip as closely as before. The chip's shaders are read on a thread of their own, so he doesn't stand still while the app opens or the character changes. A new setting lets the graphics chip draw while the model works, so that the owner can compare the two (built, not run on any phone)
  - Brahma's moustache was one stiff piece, so it came away from his lips when he spoke, and the inside of his mouth had a shape of its own. In preview 13 each hair moves with the skin under it, and the opening has the shape of his lips (built, checked in pictures of eight mouth shapes)
- [ ] The voice never pauses in the middle of a sentence (built). On the owner's phone preview 7 still paused. Each piece of speech came with 1 to 1.35 seconds of silence around it, which the app counted as speech, so it thought that the voice kept up when it didn't. In preview 8 that silence is cut, a rest at a comma is at most 240 ms, and a reply begins once the next sentence will be ready in time
- [ ] English words only ever in an English accent, and a word from another language only in its own (built). The owner: "anytime it speaks any sort of English, it should go back to the English accent only". The voice pulled the English words of a sentence towards Hindi when it had a Hindi word in it. Now it says the whole sentence in English, says each regional word on its own in its own language, and puts it in its place. The owner heard five sentences made this way: "Much better". On preview 8 they asked for it to be "less abrupt more seamless", so in preview 9 a regional word follows the pitch, the pace and the loudness of the sentence around it, and runs into the words next to it instead of dying away. Speech recognisers still understood the words and the English around them
- [ ] The accent stays the same through a reply (built). Every piece of speech started from new random noise, so the accent changed from piece to piece. Now it is always the same noise. Words about maths, such as "y and y", were also read as Spanish
- [ ] The characters stay on the screen (built). On the owner's phone preview 4 kept them, and Brahma only went away while a picture was showing, which is meant to happen. In preview 3 Android had probably ended the web page when memory ran short, and it was only started again three times
- [ ] Each one has a voice that fits, also without the voice download (built). Without the download all three used the same British man up to preview 3
- [ ] Plato and Brahma never say that they are Iris (built). The model read Iris's replies from earlier in the chat and went on as Iris
- [ ] Voice 1 for Plato and voice 1 for Brahma, as the owner chose from samples (built). In preview 5 they "don't match" the samples: the app spoke 15% faster, and went over to the phone's own voice after a slow moment. Preview 6 keeps the speed of the samples, and pauses instead of changing the voice
- [ ] About 130 names and foreign words said the way they are at home, Brahma first (built). Preview 5 still said Brahma wrong on the owner's phone, probably with the phone's own voice. In preview 7 Shiva and Brahma were still wrong, and all four ways to say Brahma that the owner heard at 05:08 too, because the English voice read them. In preview 8 each name is read in its own language, and Shiv and Shiva are two names. A Hindi speech recogniser wrote down the Indian names right in all three voices, which is computer evidence and not a person's ear
- [ ] Brahma is made only of dots, eyes and mouth included, with nothing solid under them. Preview 5 still showed a model under big dots. Preview 6 has no solid part and smaller dots, about the size of Plato's. While he thinks, his halo opens into a turning lotus (built, the owner saw pictures of both)
- [ ] Brahma has as much detail as Plato (built, looked at on a computer). The owner on preview 8: "Brahma still has way less detail than Plato". Both had 48,857 dots, but 44,281 of Plato's face the front and only 29,744 of Brahma's did, 6,509 of them on his face. Now he has 81,621 smaller ones, 63,886 of them to the front, taken from the 155,915 of the first prototype. Those that nobody can ever see are gone, his beard has locks with shadows between them, and the lines of his face are deeper. Drawing him takes about as long as Plato
- [ ] The characters blink, wink, smile, look sad, nod, shake their head and look around when asked (built, looked at for all three)
- [ ] The models know what they look like, and that they can move their face and turn into things (built, not tried with a model). "Turn into a dragon", "reassemble your dots into a rose" and "make yourself a cube" now make a solid picture, and "turn back" ends it. Thirteen more groups of expressions, such as disgusted, shy, suspicious and evil
- [ ] Words appear as he says them, like subtitles (built)
- [ ] The owner can talk over a character, or tap him, to interrupt (built). Only a real phone can show how much of his own voice the microphone still hears
- [ ] No crash when a character starts to speak. Android refused a text pattern in preview 2 that Java accepts. CI found it after the app was sent, so from now on the pattern check runs before a build goes out (built)

## 0.4.6: agreed, not finished

**Asked for on 23 December 2026, for preview 6**

- [ ] Hear, understand and speak Hindi and 13 other languages (built, never tried on a phone or with a person's voice). An optional download of 682 MB, NVIDIA's Nemotron 3.5 ASR Streaming 0.6B, hears them. On computer-made speech it got whole sentences nearly right, and missed single short Hindi words such as "रुको"
- [ ] Downloads go on with the app closed, and after Android or the connection ends them (built, never tried on a phone)
- [ ] Say a word the way the owner does (built, first in preview 8). "You're saying Brahma wrong" makes Jarvis say it in up to four ways, and the owner picks one by ear. "Say Priya like pree-yuh" and "it's pronounced ..." teach it directly. Choosing by the sound of the owner's own voice was tried on computer-made voices and was right only 57 of 96 times among four ways, too little to change a name by itself

- [ ] Questions about the calendar, such as "what's on tomorrow?", "when's my dentist appointment?", "am I free at 3?" and "and on Friday?" (built, in preview 10, about 100 questions tested on a computer). The answers come from the phone's own calendar and never from the model. Jarvis asks for the permission the first time, and has none to change anything
- [ ] Questions about emails, such as "any new emails?", "did Sam reply?", "read the second one" and "summarise my unread emails" (built, in preview 10; the understanding and the reading are tested on a computer against made-up replies, and the sign-in has never met Google). The owner signs in under Settings, Email, after telling Google about the app once with its "Personal mode" page. The permission is `gmail.readonly`, so Google itself refuses to send, change or delete, and there is no code for it either. Questions about emails and the calendar are left out of the topics that Jarvis learns about online
- [ ] The page always comes back for a new answer (built, tested on a computer)

**Graphs and pictures**

- [ ] 11 fractals and 24 well-known solid shapes worked out from their formulas, never by the model (built, every one looked at)
- [ ] A ball or block that the model calls a cone, cylinder, cube, pyramid or torus is drawn as that (built)
- [ ] Solid pictures turn without holding up the screen (built)
- [ ] Pinch to zoom a graph, and "zoom in", "zoom out" and "larger scale" by voice
- [ ] Exact asymptotes, dashed, whenever there are any, and "it has no asymptotes" when there are none
- [ ] Ignore stray words after a formula
- [ ] A picture with every weather forecast
- [ ] About 200 more ready-made pictures, many for Probability 1, Analysis 1 and Sets and Numbers (started, unfinished)

**Everything else**

- [ ] Learning by itself at night from Wikipedia, its sister sites, MedlinePlus and GOV.UK, with a switch, a size limit and a page to see and delete what it learned (built; on 23 December 2026 the same code found and read pages on the real Wikipedia, MedlinePlus and GOV.UK from a computer. Not run on a phone yet)
- [ ] Exact sums and unit conversion (built)
- [ ] Faster opening: assistant gesture, widget, quick tile and shortcuts (built)
- [ ] Backup and restore of chats, memories and notes (built)
- [ ] Photos and files in a chat: PDF, text and Markdown (built)
- [ ] Linked notes, in the style of a Zettelkasten. A note is saved only when the owner says "note this", and links itself since the owner asked for that on 23 December 2026 (before, it needed a yes). The owner chose the picture on 23 December 2026: one ball of a constant size for each memory or note, lines only between linked ones, and no base model, so a few make a web and hundreds make a brain (built, waiting for the next test build)
- [ ] Iris, Plato and Brahma answer from the notes too, and follow the links between notes and memories (built, tested without a real model, waiting for the next test build)
- [ ] Other AIs can use the memory, which the owner chose on 23 December 2026 and wants on Vercel with a Turso database (the server, the phone's side and the switch in settings are built and tested with made-up memories. It is in preview 14, and the owner has a server of their own running)
- [ ] Second brain fixes and requests, chosen by the owner on 26 December 2026 (built, the memory's tests pass on a computer against the real server; in preview 29, and not tried on a phone). The new server went live on 26 December 2026, before the app
  - Other AIs can ask to have a memory forgotten or corrected. The owner says yes or no in the settings, under "Other AIs"
  - A topic stays when one of its memories is forgotten or changed. Its summary goes at once and is written again later
  - Other AIs can search by topic and by when something was saved, and see whether the memory works
  - Passwords and keys are refused by the same rules on the server and on the phone
  - Preview 29 passed on ARM and in the emulator's "screens" part ([run 51876484923](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51876484923)). First sound on ARM: 3.4 to 3.6 s when sent at once, 0.02 to 0.17 s otherwise
- [ ] 19 features from Obsidian's plugins, picked by the owner on 26 December 2026 (built, not tried on a phone)
  - Categories, topics and subtopics, sorted by Jarvis and by hand, and a question before saving what disagrees with another note
  - Tasks with reminders and repeats, a board, a calendar, list tools, project pages and birthdays
  - Rundowns of any range of dates, tables asked for in plain words, and numbers with charts
  - Tidy notes from long talk, words in pictures, splitting notes, and templates that ask for blanks
  - Passages marked in PDFs, and sketches inside notes
  - With the real LFM3 1.7B on a computer ([run 51902981369](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51902981369), set `sort`): 25 of 30 notes came into the right category and 10 of 14 into the right topic, 9 of 10 contradictions were seen and none was made up in 10, and two made-up rambles kept 7 of 7 things each. The questions were chosen with these notes in view, so they aren't unseen
  - On an emulator the new `emulator-notes.sh` passed ([run 51916378013](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51916378013)): numbers and a chart, a task and a table of tasks, a rundown, the calendar, a sketch in a note, the words of a tilted receipt, and passages marked in a PDF with text and in a scanned one. It found that every letter read from a picture came out as the one before it, and the app's tests found that a PDF closed right after opening. Both are mended
  - With the finished build, questions ([run 51920147789](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51920147789)) and images and films by the real models ([run 51920145942](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51920145942)) passed on the emulator. With the build before it films of drawings and characters passed, and the ARM machine with its debate ([run 51912832940](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51912832940)). There the debate on the slow emulator ran out of time once, while it waited for Brahma's first word
  - Not tried anywhere: talking at length into a real microphone, and a reminder of a task that rings
  - Left: categories, sketches and PDF files on the PC
- [ ] A memory that is no longer limited, asked for by the owner on 23 December 2026 and to be released all together (built, waiting for the owner's phone)
  - Search by meaning, with the optional EmbeddingGemma 2 download. An exam in other words than the memories, written before it was scored, went from 7.7% to 59% found, with 40% needless. The limits were then set with that exam in view, so it is no longer unseen. Speed on the phone isn't known
  - Search by meaning on the server for other AIs, and topics that they can read whole: 79.5% of the same exam, up from 2.6%
  - Tried with the real LFM3 1.7B on a computer (`measure`, sets `sort` and `unknown`): 9 of 10 right links made and 9 of 10 wrong ones refused, three topics named and summed up correctly. It mentioned every unrelated memory it was given, so each one that shares no word with the question is now judged first. On pairs it had not been tuned on that keeps 10 of 12 that help and leaves out 9 of 12 that don't
  - Facts reach the model in the owner's own words. "You owe Sam money", said by the owner, had made it answer "I owe Sam money"
  - Asked about the owner with nothing found, it made answers up, such as a bill of £120. Now it says that it doesn't know yet, in 10 of 10 such questions
  - Notes link and group themselves while charging or in a quiet moment. A link can be undone and isn't made again
  - A wide question reads up to 40 memories, in parts if needed
  - Long notes, tags, PDFs and pictures. The files stay on the phone
  - The online memory follows within seconds while Jarvis is open, and about every 15 minutes when it is closed. The phone's code was tried against the new server and the one from before. Xiaomi may stop the work in the background
- [ ] The second memory upgrade, asked for by the owner on 23 December 2026 after he compared it with Obsidian, for the preview after 15 (built, tested on a computer). He wants no import from Obsidian and no widgets
  - A snapshot every month, kept for a year, with "Bring back" in the settings and "Earlier versions" at a note. Backups hold PDFs and pictures now
  - Headings, bold, lists, checklists to tick, tables, quotes, six templates and his own
  - The online memory is locked in the database. Another AI needs its own key to open it. **The new server must go live before the new app is sent.** An AI that already had a key gets in after it has tried once and Jarvis was opened once
  - Search for other AIs: 87% of 60 unseen, hard questions have the answer among the first eight, up from about 72%
  - Search on the phone: 70% of the same questions, with 20% needless, where words alone find 1.7%. Worked out from the scores of the two real models on a computer, not measured on a phone
- [ ] The second brain optimised "exhaustively and fully", asked for by the owner on 24 December 2026, for PC 0.5.9 to 0.5.11 and preview 23 (built, tested on a computer with 5,000 made-up notes and memories, not timed on a phone)
  - Opening Memories: 11 s before, 1.2 s in PC 0.5.9, 0.02 to 0.05 s from 0.5.11 on
  - The first question to the notes: 1.8 s before, 0.05 s now, and mostly some milliseconds, because the words are read in the background
  - Look back: 1.6 s before, 0.04 s now, or 0.1 s before the background work is done. Syncing reads everything only after a change
  - A search by another AI, on the server: 0.3 s before without the meaning model, 0.02 s now, and about 0.04 s with it. Live since 24 December 2026, 04:20
  - Judging which memories help: 6 s for three before, 3 s now, with LFM3 1.7B on a computer
  - Search forgives one or two wrong letters
  - Search by meaning with the real model: 14 of 20 unseen questions found their note, 5 before, with nothing needless for 20 questions about the world. The same questions to the memories: 14 of 20, 2 before (from PC 0.5.10 on)
- [ ] Personal things are remembered from ordinary chat, without "remember that". The owner reported that nothing was being saved (built, much better in preview 12). The four real models were asked, on a computer, what they would remember from made-up messages. LFM3 1.7B, which the owner uses, kept 22 of 30 things before the change, mostly because it answered one of the prompt's own examples or a question at the end of the message. After it, LFM3 kept 50 of 50 and left out 22 of 23 messages that don't matter. In messages that the prompt wasn't tuned to, it kept 16 of 17 and left out 4 of 7, and after one more small change 17 of 17 and 6 of 7. Gemma 4 E2B does as well, and Qwen3 1.7B keeps a little too much. Run the workflow with "remember" after every change to the question in `Personal.kt`

**Asked for on 26 December 2026**

- [ ] Three things from Obsidian that the owner chose on 26 December 2026 (built, core tested on a computer, not yet on a phone)
  - Links inside notes: `[[` offers names, a link opens its note or begins it, a new name goes into the links, and a note shows where it is mentioned without a link
  - "Save as Markdown files": every note, memory and topic as a file of its own in one ZIP, with links, dates and tags
  - Web pages as notes: share a page to "Save to Jarvis", or paste its address into a new note
- [ ] Stronger links and groups, asked for on 26 December 2026 (built, not yet on a phone). In a simulation with 84 made-up notes, wrong links and mixed groups became fewer. In the exam of 20 pairs with the real LFM3 1.7B on a computer, the second look changed nothing: 9 of 10 links found and 9 of 10 false ones refused, with and without it. The wrong one joined an exam and the bins because both are on 4 June. The first night after the update goes over all notes once more

**Asked for on 23 December 2026, for preview 14**

Everything here is built and tested on a computer. The owner ran preview 14 at 15:01 and reported four faults, which are under preview 15. Nothing was said yet about how smooth it is.

- [ ] New looks on request, "to whatever I request. No limits": colours, patterns, clothes, hats, glasses, sizes and backgrounds for all three, drawn by the processor and by the graphics chip, with the face still working. On preview 13 Plato said that his dots were purple and they weren't. Now the app makes the change, and says so when it can't
- [ ] The app takes on the colour of the background that the owner asks for, and its words stay readable on it
- [ ] Plato's and Brahma's own dots form about 150 things in 3D, and turn back into the face
- [ ] The whole app refined: type, spacing, motion, settings with a page for each part, plots and 3D pictures. The characters stay as they are
- [ ] A choice of processor, graphics chip or automatic for the characters, and of processor or graphics chip for the language model. "Find the fastest setup" tries them on the phone and keeps the best
- [ ] A slider for how much detail the faces have
- [ ] Natural teeth for Plato and Brahma
- [ ] Technical words said right, such as "stochastic", whose "ch" was read as in "church"
- [ ] A picture that a character promises is really drawn. On preview 13 a promised Mandelbrot set never came
- [ ] Orders to a character and its own words are no longer saved as things about the owner. Three such memories were found on preview 13

**Asked for on 23 December 2026, for preview 15**

The owner ran preview 15 at 18:35 and sent a photo of one fault, which is under preview 16. Nothing was said yet about how smooth it is.

- [ ] "A complete overhaul of UI": every screen drawn anew in the look that the owner chose, Wind, with the menu that they chose, Glass. See [DECISIONS.md](docs/DECISIONS.md)
- [ ] The characters are in the middle and nothing crosses them. A finger no longer turns a head, but the eyes still follow it
- [ ] Evenly spaced dots with small gaps on Plato (42,277, before 48,857) and Brahma (67,401, before 81,621). The owner had seen "so many gaps between the dots", and chose the second of three densities
- [ ] Brahma without wrinkles
- [ ] Memories as a brain and a web in 3D, in the colours of whoever is on the screen, together with the whole memory upgrade: search by meaning, topics, and files
- [ ] Gestures are counted. On preview 14 "blink 10 times" did nothing
- [ ] A character gives its own name. On preview 14 it sometimes gave the owner's, and kept introducing itself. With LFM3 1.7B on a computer it now says who it is unasked in 0 of 8 replies, gives another name in 0 of 14, and takes a fact about the owner for its own in 1 of 14
- [ ] Dressing up as a well-known person, with hair, beard, hat and clothes. On preview 14 "change into face of abe linc" did nothing but was said to be done. A real face from a scan of a statue is planned for preview 16, Lincoln first

**For preview 16, from the owner's photo of preview 15**

Everything here is built and tested on a computer. Nobody has run preview 16 on a phone yet.

- [ ] Only what the owner asks for changes. "Go clean shaven", heard as "though clean shaven", went to the language model, which made Brahma black, see-through and white behind, and left the beard on. Now such requests are understood without it, and of what a model writes only the parts that the owner spoke of are taken on. Costumes no longer bring a background with them
- [ ] Brahma can be clean shaven and bald, with his own skin where the beard and the crown were
- [ ] A see-through character stays visible before something light
- [ ] 13 real faces from scans of statues, for all three characters, which speak, blink and smile: Lincoln, Washington, Franklin, Einstein, Darwin, Leonardo, Shakespeare, Mozart, Beethoven, Napoleon, Socrates, Marcus Aurelius and Augustus. "In natural colours" gives them the colours of life
- [ ] The second memory upgrade: monthly snapshots, notes with headings, tables, checklists and templates, an encrypted online memory and better search

**For preview 17** (sent to the owner at 19:55 on 23 December 2026, on GitHub since 20:22)

Everything here is built and tested on a computer. Nobody has run it on a phone yet.

- [ ] "Hey Plato", "Hey Iris", "Hey Brahma" and "Hey Jarvis", from any app, with the answer aloud. The one who is called comes on. Off until the owner switches it on in Settings, "Being called"
- [ ] It only listens while the screen is on or the phone charges, or always, as the owner chooses
- [ ] The owner's own way of saying a name can be taught by saying it once to three times
- [ ] A locked phone keeps memories, notes, calendar, emails and reminders to itself
- [ ] The settings show how long the microphone was open and how long the processor worked for it. The battery page of Android is the real measure
- [ ] The phone thinks with the owner's PC while it is there (see "Jarvis on a PC")

How often a call was heard, with made-up voices, ten of them at two speeds, at the setting "Normally" (a computer, not the phone):

| Call | Quiet room | Other people talking, 10 dB quieter |
| --- | --- | --- |
| Hey Plato | 20 of 20 | 18 of 20 |
| Hey Iris | 20 of 20 | 15 of 20 |
| Hey Jarvis | 20 of 20 | 18 of 20 |
| Hey Brahma, as in English | 20 of 20 | 14 of 20 |
| Hey Brahma, "Brumha" | 15 of 20 | 7 of 20 |
| हे ब्रह्मा, by a Hindi voice | 2 of 20 | 1 of 20 |

In five hours of other people reading aloud nothing was taken for a call, at any of the three settings. After three examples from the same voice the Hindi "Brahma" was heard 38 times out of 50 instead of 9, so teaching is worth it. It worked 1.7 seconds of one core of a server for each minute of speech.

**In preview 18**, sent on 23 December 2026 at 21:00 UTC

Answering questions and drawing pictures passed on an emulator before it was sent, and the debate afterwards, with all three on one screen. Nobody has run it on a phone yet.

- [ ] Plato and Brahma argue and Iris sums up, only when the owner asks for it: "Let Plato and Brahma argue about tea or coffee", "Debate whether free will exists". Whoever is named first begins, and the third one sums up
- [ ] All three on one screen. The one who speaks is larger, the background takes his colours, and the others listen and look at him. Drawing the three takes about as long as drawing one of them, on a computer
- [ ] Each of them speaks with his own voice. Without the voice the whole debate stands there to be read
- [ ] Afterwards the chat remembers who won and why, so that the owner can ask on

Read on a computer with the real models, two to four debates each: Gemma 4 E2B argues best. LFM3 1.7B keeps to its side but likes the same words. Qwen3 1.7B copied the other one's whole speech, so sentences that were already said are left out now, and whoever only copies is asked again without having read the other.

**In preview 19**, sent on 23 December 2026 at 22:30 UTC

On the emulator the real model was downloaded in 7 minutes, made a lighthouse in a storm in 90 seconds, changed it to night, put it into the photos and stopped when asked. Nobody has run it on a phone yet. It isn't among the releases on GitHub: a release is refused when `.github/workflows` has changed on the branch since its commit, so nothing there may be pushed until a preview is published.

- [ ] Images made on the phone, by all three characters: "Make me an image of a lighthouse in a storm". A download of 1.25 GB, in Settings under "Making images"
- [ ] "Make it night", "with a red hat" and "another one" for the image on the screen, and "make an image of that" for what was just said
- [ ] "Save" puts it into the phone's photos, "Share" hands it to another app, two fingers come closer
- [ ] How long an image takes. The speed report in Settings says it: "The last image took …". On a computer with four cores it is 5 to 10 seconds
- [ ] "Earlier" in the menu leads to what was said before. Since the new look it only went to the chat, which the emulator found

The descriptions that the language models write for changes were read for 17 changes each. Gemma 4 E2B got all of them right. LFM3 1.7B forgets now and then to leave something out, which the app now does itself.

**In preview 20: films made on the phone**, sent on 23 December 2026 at 23:45 UTC

On a computer a film of 27 seconds with a story took 2 minutes 20. On the emulator the real models made a lighthouse, animated it in 6 and a half minutes, and it was played. A film with a story passed there afterwards: written, told, saved and played. Nobody has run it on a phone yet.

- [ ] "Make me a video of a lighthouse in a storm": 12 seconds, seen by a camera that moves through the place, with moving clouds, water, fire, rain or snow, and its sounds
- [ ] "Make a film about a lonely robot": the language model writes a story, and the character on the screen tells it, with subtitles and music
- [ ] "Animate it" for the image on the screen. "Make it night", "longer", "20 seconds" and "another one" for the film on the screen
- [ ] It plays where the picture is. "Save" puts it among the phone's films, "Share" hands it to another app
- [ ] How long a film takes. The speed report says it: "The last film took …"

**In preview 21**, sent on 24 December 2026 at 00:52 UTC

On the emulator questions, pictures, downloads, the loudspeaker and the voices passed, and so did a film that went on while another app was open: the notification said how far it was and then that it was ready. It took 7 minutes there. Nobody has run it on a phone yet.

- [ ] A film or an image goes on while the owner uses another app or the screen is off. A notification says how far it is and can stop it, and another one says when it is ready. So does any other answer that takes long
- [ ] The names of the characters can be read by a screen reader again. Letters that were still invisible had kept them from it
- [ ] One memory for the phone and the PC, with Jarvis for PC 0.5.5 (see "Jarvis on a PC")
- [ ] "Look back", from 25 second brains of other people, asked for by the owner on 24 December 2026 (built for phone and PC, tested on a computer, waiting for the owner's phone and PC): old notes that return on their day, two notes to connect, open questions, decisions a month later, notes that may disagree, memories that may have changed, people and months, and all of it by asking. The PC can also search, write and change notes. Lists show how old each thing is, and a search puts the very words first. A new collection has little to look back on, so most of it fills up with time

**In preview 22**, sent on 24 December 2026

On a computer all 39 example pictures were filmed and looked at, and the three characters with a made-up voice. The file itself can only be written on a phone or the emulator.

- [ ] "Make a video of the graph", "film it" for the drawing on the screen, and "make a video explaining how a pump works": it draws itself, he tells what it shows, and then it turns, moves or is read out
- [ ] "Make a video of Plato saying good night", "make a video of Brahma talking about the rain", "say that in a video" and "make a video of the debate": the characters themselves, with their own voices, mouths and subtitles
- [ ] Neither needs the download for images
- [ ] No stutter over a name, and Brahma's name right every time. The owner, about the example film: "Do you see how Brahma stuttered? Ensure that none of the models ever stutter again. And pronounce their names correctly. Because sometimes it is a hit and miss when Brahma pronounces his name." The stutter in that film came from the tool that made it, not from the app. The app had a fault of its own: 53 of 186 names were put into the sentence at a wrong place. With the new ear for it, a large speech recogniser hears "brumhaa" in every test sentence, in all three voices, and 146 names and foreign words were checked and corrected (docs/DECISIONS.md)

**In preview 23**, asked for by the owner and sent on 24 December 2026

The owner set the finish line at 04:42: "I would say satisfactory level for wrong words is 0.3 out of 100. And in terms of time taken, 0.05 seconds at most." The numbers below come from a computer, with recordings of other people. None comes from the owner's phone or voice.

- [ ] Fewer wrong words, with two optional downloads: a second model that checks what was heard, and a filter that lets only the owner's voice through. Wrong words in 100 with both, and before: near 0.7 (0.6), in noise 1.5 (1.3), at arm's length 1.1 (2.6), across a room 4.3 (4.9), next to somebody else who talks 5.8 (32.5). **The goal of 0.3 isn't reached anywhere**
- [ ] No lost words. "Sometimes it doesn't A, pick up words". Quiet speech is made louder before anything decides whether somebody speaks, a short word is heard a second time, 0.7 instead of 0.4 seconds from before the first sound are kept, and the microphone stays open while Jarvis thinks
- [ ] Being called. "And B, initiate when I say something like Hey Brahma", "Same with Hey Plato and Hey Iris". A judge made for this app hears 89 of 100 calls in quiet (69 before), 82 next to other voices (62) and 67 next to loud ones (44), and answered 4 times in 5.3 hours of talk in which nobody called. While Jarvis is open, "Hey Brahma" counts 9 times in 10 however the recogniser writes it, and before about 4 times
- [ ] Less waiting. Jarvis begins to think while the owner pauses, and a turn ends after 0.3 s for a whole question and 0.5 s otherwise (0.5 and 0.7 before). With Gemma 4 E2B on a computer's processor the first word came 0.9 s after the turn instead of 1.8, and the first sentence 1.8 instead of 2.8. **The goal of 0.05 s isn't reached.** The speed report in the settings now shows how long the owner really waited
- [ ] Models open sooner after the first time, and keep what they have read
- [ ] "Look back" and the quick second brain (see above)
- On an emulator, 24 December 2026, with the code of preview 23. Passed: asking questions and drawing pictures, a killed download, the loudspeaker, switching voices, pictures and their changes, films of a graph and of Plato, and the typed conversation with two real models. Failed: the spoken question, because the emulator's microphone stops after half an hour in which nothing listens. Being called and the debate failed after it, because the conversation was left open. A film of Brahma got no voice, because the emulator was too slow for the downloaded one. The phones' version died at its start, inside the emulator's translator for ARM code, and has done so in every run since. On a real ARM processor (GitHub's, with Android 14 in a container) previews 23 and 24 started and ran, so the fault is the translator's. That machine now tests the phones' own version in each run. The tests now start the microphone again and close the conversation first

**In preview 24**, sent on 24 December 2026

- [ ] Figures, units, signs, money, times, dates and years said as people say them. "Same with pronunciation of words. Make it absolutely seamless." In 110 sentences the three voices got about half right before, and 94 to 99 in 100 after. "5 km" was "five timer", and "x ≥ 2" was "x two". 72 whole answers were made again and heard by a recogniser: no stutter, and nothing garbled
- [ ] Names from the owner's memories and notes written the way the owner writes them. 131 of 200 sentences with a name came out right in tests with synthetic voices, and 72 without it. No other sentence changed

**In preview 25**, sent on 24 December 2026

- [ ] "I asked Jarvis to do 5 plus 4 and then it said it in a completely different language." Found and repeated on a computer: Qwen3 1.7B says "plus" twice, and Jarvis took the sentence for French. It stays English now, and so do all 85,307 pieces of English that were tried
- [ ] The characters' voices need less than half the time, with the same sound. On an ARM server, 1.5 s of speech took 0.31 s instead of 0.81. The phone is not measured yet. It shortens the wait for the first words and leaves more room before a pause
- [ ] The voices come back by themselves when the phone was too busy for them once. Before, it used its own voice until Jarvis was closed
- [ ] "No, I said Euston": Jarvis answers the right question, and hears the word right from then on
- [ ] "Undo that" for alarms, timers, reminders, volume, mute, torch, memories and notes
- [ ] 50 more words and abbreviations said right, such as cuisine, Sioux, Gloucester, PhD and HIV. Plato said the 16,000 most common English words on a computer, and about 670 may be wrong. The rest of them are being gone through
- [ ] A film keeps the character's own voice when the phone is too busy for it in a chat. A film of Brahma stayed without a voice twice on the emulator
- [ ] No black stage: when the graphics chip draws nothing, the processor goes on. The character was missing in one of about ten starts on the emulator, and the cause isn't proven

- On an emulator and on GitHub's ARM machine, with the phones' own version, 24 December 2026: asking questions and drawing pictures passed on both, and starting, the model picker and the voices on the ARM machine. Its first sound came 1.6, 5.3 and 6.4 s after three typed questions, with the voices at 3.6 times the speed of speech and no pause

**In preview 26**, sent on 24 December 2026

- [ ] The first sound comes sooner and an answer has fewer pauses, because each piece of speech is as long as there is time for. In a simulation of 14 answers: 1.51 s instead of 2.36 on average, and 0.01 s of silence in an answer instead of 0.13. The phone is not measured yet
- [ ] The language model has the graphics chip to itself while it works, the processor needs 34 to 41% less work to draw a character, and memories are judged with less work before an answer. Measured on a computer only. The speed report says what the drawing costs on the phone
- [ ] The answer to a typed question is begun when typing stops, 0.25 s after the end of a sentence and 0.9 s after any other letter, and thrown away when typing goes on
- [ ] 29 more words and names said right, such as Leicester, Zurich, Ottawa, karate, suite and indictment

- On an emulator and on GitHub's ARM machine, with the phones' own version, 24 December 2026: asking questions and drawing pictures passed on both, and starting, the model picker and the voices on the ARM machine. There the first sound came 0.07, 0.00 and 0.03 s after "Send" (1.6, 5.3 and 6.4 s with preview 25), because the script leaves the question standing for a few seconds and the answer was begun by then. The wait without such a pause wasn't measured. The voice made 10.9 seconds of speech in a second (3.6 before), the model wrote 12.3 pieces a second (7.3), without a pause. One run each

**In preview 27**, sent on 24 December 2026

- [ ] After a spoken question Jarvis says a word at once, such as "Let's see", and the answer follows when it is ready. A switch in the settings turns it off. The wait for the answer is still measured by itself
- [ ] "Do 5 plus 4" is worked out exactly, without the language model, and so are sums asked in many other ways, with money, tips, shares and splitting a bill, and "times that by 2" after a sum. 75 of 78 ways of asking, 33 before
- [ ] Questions about dates and clocks are answered at once, without the language model: "How many days until Easter?", "What day is the 14th of February?", "What time is it in Tokyo?", "What time will it be in 45 minutes?". "Say that again" repeats the last answer
- [ ] The characters are heard in a debate. It was only written before, because the voice took the empty part before the first turn for a fault
- [ ] A film tries the characters' own voices again after any failure, not only when they were too slow, and before the phone's own voice
- [ ] The last two or three words of a sentence are said by themselves half as often, 12 instead of 22 in 100 answers in a simulation
- [ ] "Rest for 30s" is thirty seconds, and "the 30s" are still the thirties
- [ ] 20 more words said right, such as naive, facade, courier, camouflage and repertoire
- [ ] Powers are read: 2¹⁰ is "two to the power of ten". The sign was skipped before

- On GitHub's ARM machine, with the phones' own version, 24 December 2026: starting, the model picker, the voices, and asking questions passed, with "Do 5 plus 4" and "What time is it in Tokyo?" among them
- On the ARM machine a typed question that is sent at once, so that nothing could be begun before, had its first sound after 2.50, 2.17 and 2.56 s. With a few seconds between typing and sending it was 0.07, 0.01 and 0.03 s
- The emulator is too slow for the characters' voices (0.54 to 0.57 times the speed of speech), so the word at once and the sound of a debate can't be tested there. The debate is tested on the ARM machine from now on, and the word at once only on the phone

**In preview 28**, sent on 24 December 2026

- [ ] Famous names that were heard nearly right are written right, such as Walter Ulbricht and Amartya Sen: 330 of 400 in spoken questions instead of 262. Measured with synthetic voices on a computer
- [ ] The answer to a typed question is begun when the finger touches "Send", and 0.6 s after typing stops instead of 0.9 s (not with LFM3)
- [ ] The speed report says where each part of the wait goes, also for typed questions
- [ ] Sums and dates are understood the way the microphone writes them: 292 of 300 spoken ones answered rightly on a computer
- [ ] In films the characters speak in whole sentences again, not in pieces of a few words. A reply that is being spoken no longer waits until all the words of a film are made
- [ ] 100 more words said right, such as USA, HTTP, UFO, Europe, Barbados, Cairo, Kosovo, uranium, Cambridge, headaches, pint and tomato, so 199 in all
- [ ] A film that takes the place of another has a view of its own, and too little memory for a film is said instead of ending the app

- On the ARM machine, 24 December 2026: asking questions and a debate passed. Questions sent at once had their first sound after 2.27, 2.46 and 2.83 s, and with a few seconds before "Send" after 0.06, 0.01 and 0.01 s. Of one wait of 2.82 s, 1.27 s went until the first words were known, 0.74 s until there were enough of them and 0.82 s to say them
- On the emulator, asking questions passed. The app ended once while it made the film of a graph, with preview 27, and no cause was printed. Six films in two later tests came out without a fault
- Preview 28 itself passed asking questions and a debate on the ARM machine, and asking questions on the emulator. Questions sent at once had their first sound after 1.98, 3.40 and 3.04 s, and with a few seconds before "Send" after 0.05 and 0.03 s. The owner's goals of 0.3 wrong words in 100 and 0.05 s of waiting aren't reached everywhere: docs/DECISIONS.md has 0.7 near the phone to 5.8 with somebody else talking, and a question sent at once waits 2.0 to 3.4 s on the ARM machine. What helps next is the speed report of the owner's phone
- On the emulator, preview 28 made its three test films, drew and changed pictures, answered to its name from another app, and let two characters argue with 43 spoken pieces. Typed conversations with LFM3 and Qwen3 passed too
- One step failed there: the question that the test speaks, "Name the capital of Italy", was heard as "Name carpet along". It has failed in every kept run since 23 December. The same robot voice without the emulator's gaps is understood on a computer, so the test is at fault as far as can be told, but no spoken question has been answered on the emulator with this version. The short opening word wasn't tested either, because the emulator is too slow

**In preview 29**, built on 26 December 2026 at the owner's request

- [ ] Requests from other AIs to forget or correct, topics that stay, and keys that are refused (see "Second brain fixes and requests" above)

- [ ] 15 more words said right, such as Prague, Reuters, tomb, glacier, whilst, lieu, route and iTunes, so 214 in all. The list of about 800 words that may be wrong has been gone through once

**In preview 34**, asked for on 26 December 2026

- [ ] Every person has a place of their own in People, by their full name, and the owner has one too. With two of the same first name Jarvis asks. The language model judges who is a person that the owner knows, and with the real LFM3 1.7B it got 16 of 16 made-up cases right ([run 51989225644](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51989225644)). The same run put 30 of 30 notes in the right category and 10 of 14 in the right topic, and was right about 59 of 64 places

**In preview 33**, after the owner's screenshots of 17:54 on 26 December 2026

- [ ] "Find the unsorted ones and sort them" and "sort them using our sorting mechanisms such as put it into the category" start the real sort. In preview 32 the language model answered both with made-up categories
- [ ] A made-up sort without the word "notes" in it is corrected as well

**In preview 32**, asked for on 26 December 2026

- [x] Categories, with the topics in them, are on the memory server as well. The owner's phone sent its own at 17:58, and another AI has sorted two notes there. Any AI that the owner lets in can see them, search inside one, and sort notes or change categories when the owner asks. Tested between the app's own code and the real server on a computer
- [ ] "Finish the sort" goes on with it, "is it done?" says how far it is, and it goes on after an interruption or after Jarvis was closed. In preview 31 the owner's "Finish the sort" got a made-up list as an answer
- [ ] Jarvis can't claim that he sorted notes when he didn't
- [x] Bold words in a reply are bold, without the asterisks. Seen on the owner's phone

**In preview 31**, asked for on 26 December 2026

- [ ] Greetings such as "Hi Brahma" are never kept as a note after "What should I note?", and "note this" no longer takes one. What is said about Jarvis himself is not remembered by itself. When a model claims to have noted something, Jarvis says that nothing was saved. Tested with rules only, without a phone
- [ ] "Sort my notes" sorts everything at once and says when it is done. Until now a request like that went to the language model, which said that it couldn't. Tested with a pretend model, without a phone
- [ ] A category "Places": country, then city, then a note for each place that the owner visited, wants to visit or has an opinion on. Jarvis asks when he isn't sure where a place is
- [ ] A category "Education" for university work: module, then topic, then notes. Projects are for things outside university
- [ ] A note that could go in several modules or categories waits, and Jarvis asks which one the owner wants: once in the chat, where "both", "neither" or a name is enough, and under Categories
- [ ] Other AIs can change or delete memories when the owner asks them to. Five or more deletions by one of them within a day wait for the owner's yes on the phone. In the chat, five or more deletions also need a yes of their own
- [ ] Notes and memories can be changed in the chat, as in "in my note about the party, change Friday to Monday"
- [ ] Large writing in pictures and scanned pages no longer has letters twice or gaps between its words. The finder gives large writing word by word, and the ends of neighbouring words were in both boxes, as in "The ferry  y leaves". The emulator found it ([run 51954556563](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51954556563)). With the real models on a computer, 54 differently marked boxes on that page all gave its first line right, and before only 10 did

**In preview 30**, built on 26 December 2026 at the owner's request

- [ ] The 19 features from Obsidian's plugins (see "19 features from Obsidian's plugins" above)
- [ ] Links inside notes, web pages as notes, and everything as Markdown files

## Sent, waiting for the owner's verdict

**0.4.5**

- [ ] No stray second curve on top of a graph when the words above it are long

**0.4.4**

- [x] No more crash on questions
- [ ] Try the microphone again without sound effects when it hears only silence

**0.4.3**

- [x] Graphs of arcsine and arcsinh are drawn exactly (seen on the phone in 0.4.4)
- [ ] One short line with a picture, and an explanation only when asked
- [ ] "Drew" and "drawer" count as "draw"
- [ ] No empty promises: if a model says that it is drawing something, the app draws it. For timers, alarms, reminders and searches, the app asks "Shall I…?", and yes does it
- [ ] "That is not the graph of…", "I'm waiting" and "I can't see it" draw it again
- [ ] Sharper hearing: an optional 663 MB download that hears each sentence a second time
- [ ] Maths words put right, such as Cauchy, Poisson, Bayes and Riemann

**0.4.2**

- [ ] Five voices to switch between: **Jarvis**, the phone's own voice, and **Arthur, Clara, Iris and Theo**, one 145 MB download. No pauses?
- [ ] Free weather from Open-Meteo
- [ ] Backup free searches when Tavily reaches its limit: Firecrawl, then live Wikipedia. All of them answered from GitHub, but no search has been seen to work inside the app

**0.4.1**

- [ ] Is the lag gone, now that it is a fast build?
- [ ] A random histogram looks right
- [ ] "Yes, go ahead" draws the picture that Jarvis offered
- [x] Bold text looks right on HyperOS
- [ ] Speed report in Settings: a screenshot after a few replies

## Questions for the owner

- [ ] Is the lag gone?
- [ ] Do Arthur, Clara, Iris or Theo pause?
- [ ] A screenshot of the speed report in Settings
- [ ] Was Bluetooth connected when Jarvis couldn't hear?
- [ ] Should Jarvis suggest notes from chats, or save only what he is told to?

## After that

- [ ] Better pictures from the models. On 56 unseen requests, the best model (Gemma 4 E4B) showed what was asked for in 30, and the others in 10 to 20
- [ ] Tune anything that the speed report shows on the phone
- [ ] Merge into `main` once the builds pass
- [ ] Better memory search: 83% of unseen questions found the right memory by keyword, and the target is 90%. The optional model that should help has not been scored
- [ ] Accessibility review
- [ ] Bring PLANS.md, AGENTS.md and SPEC.md up to date with the redesign, pictures and search

## Checks that only the phone can give

- [x] Installs and runs without crashing (0.4.0)
- [x] Hears a spoken question
- [x] Speech without pauses, with the phone's own voice
- [x] Draws x³ − 3x and a pendulum
- [ ] Is recognition better with sharper hearing? (0.4.3)
- [ ] **Stop** silences speech at once
- [ ] A timer rings with the phone locked, and an alarm survives a restart
- [ ] Remembers a fact after closing the app, and forgets it when asked
- [ ] Offline Wikipedia answers a question in aeroplane mode
- [ ] Fifteen minutes of real conversation without heat or slowing

## Done

- [x] Four models that can be switched during a chat: Gemma 4 E2B, Gemma 4 E4B, Qwen3 1.7B and LFM3 1.7B
- [x] Speed tests of all four on the owner's phone
- [x] Listening, speaking, timers, alarms, reminders, memory and offline Wikipedia: all built
- [x] Speech that starts while the reply is still being written
- [x] The Thread design
- [x] Interactive pictures: graphs, diagrams and simulations
- [x] Longer answers, of about five to eight sentences
- [x] The crash after speaking, fixed in 0.4.0
- [x] The crash on every question, fixed in 0.4.4
- [x] Three designs shown and tried before the owner chose the three characters

## Known problems

| Problem | State |
| --- | --- |
| The app is laggy | 0.4.1 is a fast build. Waiting for the owner's verdict |
| The downloaded British voice paused | Four lighter voices replaced it in 0.4.2 |
| Jarvis mishears, and once said that it couldn't hear anything | Sharper hearing in 0.4.3. A Bluetooth microphone may be part of it |
| Models say that they have done things they can't do | The app puts it right in 0.4.3 |
| Web search says that it has reached its limit | Backup searches in 0.4.2 |
| Pictures without a formula, numbers or a ready-made version are often wrong | Waiting for the larger library |
| A voice and a character are both called Iris | One of them needs another name |
| The emulator can't test a spoken question | Its microphone gives no sound, so only the phone can show it |

## Test runs

| Run | What | Result |
| --- | --- | --- |
| [51103227470](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51103227470) | Before 0.4.0 | Opened, spoke, chatted, switched models, rang a timer and stopped. Then failed because of a mistake in the test itself, now fixed. Clearing the chat and memory were not reached |
| [51106123208](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51106123208) | 0.4.0 | Opened and spoke. The long chat stopped when a reply reached the time limit on the slow emulator. The test now tries again |
| [51116212912](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51116212912) | 0.4.1 | Built, opened and spoke. The long chat reached the time limit on the slow emulator |
| [51118191791](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51118191791) | 0.4.2 | Built, opened, spoke, downloaded the four voices, spoke as Arthur and went back to Jarvis. The long chat stopped at a mistake in the test, since fixed |
| [51126118545](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51126118545) | 0.4.3 | Built, opened, spoke and switched voices. **Crashed on the first question on the owner's phone**, which the emulator had not reached |
| [51131843156](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51131843156) | 0.4.4 | Built, drew three graphs, answered, spoke, switched voices, chatted with two models, rang a timer and stopped. Then a reply reached the time limit on the slow emulator, and the finger test touched beside the graph. Both are faults of the tests, now fixed |
| [51207976510](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51207976510) | 0.4.6 preview 1 | Drew three pictures, then no answer to a question within 7 minutes. No sign of a crash. Drawing the characters without a graphics chip probably left the model too little of the processor |
| [51224319905](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51224319905) | 0.4.6 preview 3 | Built and downloaded a model. Then the emulator was so busy drawing Iris that only "Plot x squared minu" had been typed when the test sent it, so no picture came. No sign of a crash. The test now waits for the words |
| [51247980403](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51247980403) | 0.4.6 preview 7 | Built, and downloaded voices and switched between them. Three steps failed. After a histogram the page stayed on the old picture when a new question was sent, probably because every new word of the reply stopped the page on its way back (changed in preview 8). A download went on after the app was swiped away, but showed nothing for three minutes after its process was killed. The cause isn't known, so the next run writes down what Android was waiting for, and Android is now asked to start again after 10 seconds instead of 30. The pictures step found no model, because the download step had ended early |
| [51257548989](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51257548989) | 0.4.6 preview 8 | Built, opened, downloaded LFM3, drew three graphs, went on downloading with the app closed, and downloaded and switched voices. After the third graph the page stayed at an earlier exchange, so the answer to "What is the capital of France?" was never seen. In a test on a computer the same happens when something interrupts the page on its way, and that is mended in preview 10. The pictures test had no model, because it follows the step that failed |
| [51262232545](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51262232545) | 0.4.6 preview 9 | Not built: the full lint refused the name of a colour format in the new drawing layer. The name stands for Android's own default, so the app that was sent isn't affected. The emulator didn't start |
| [51265016641](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51265016641) | 0.4.6 preview 9, with the calendar | The first run with the graphics chip layer: Iris stands in the right place in full detail, and nothing crashed. Drew three graphs, asked for the calendar permission and said "You have one thing tomorrow: Dentist at 3 pm, at Harley". Then the answer to "What is the capital of France?" was off the screen again, with "Back to now" showing. The cause still isn't known: about 90 simulated conversations on a computer don't do it. Preview 11 brings the page back whatever moved it, and writes down when that happens. A download went on after the app was swiped away, but not within three minutes after its process was killed, although Android called its job ready. Preview 11 sets an alarm for that. The voices worked, and the test then gave up scrolling through Settings too early |
| [51266850780](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51266850780) | 0.4.6 preview 10 | The same as the run before: Iris, three graphs and the calendar passed, then the page was away from the newest answer, and a killed download didn't come back within three minutes. No crash. The first build of this run failed because Maven Central refused it for asking too often |
| [51273466069](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51273466069) | 0.4.6 preview 11, before the last change to memory | Both faults are gone. Something moves the page back about a second after every typed question, and it now returns within a second. A killed download was running again within 8 seconds. Three graphs, the calendar, "What is the capital of France?", downloads and voices passed. Then "Honestly I get really nervous before exams" was answered but not remembered within ten minutes, most likely because the model had 60 seconds to read it and this emulator needs longer. It now has 4 minutes, and a message that is too slow twice no longer keeps later ones from being read. The pictures step had no model, because it follows the step that failed |
| [51281507432](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51281507432) | 0.4.6 preview 11, as sent | Iris, three graphs, the calendar, "What is the capital of France?", the page, a killed download (running again about a minute later) and the voices passed. LFM3 1.7B now had time to read "Honestly I get really nervous before exams" (71 seconds here), but nothing was kept from what it wrote. The steps after that one were not reached: the model picker, the loudspeaker, two real models and pictures |
| [51296140297](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51296140297) | 0.4.6 preview 12, before the last change to memory | Everything passed but one step: questions, graphs, the calendar, a personal thing noticed in ordinary chat, the model picker, a killed download, the loudspeaker, voices, and making and changing pictures with a real model. The conversation with two real models stopped in Settings, because the test still looked for a download of 171 MB, which has grown to 834 MB. The test now takes any size |
| [51311970891](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51311970891) | 0.4.6 preview 13 | Everything passed but the conversation with two real models. Its download of speech recognition was at 21% when the test expected it to be done. The test now waits up to 15 minutes, and knows the new settings |
| [51358538043](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51358538043) | 0.4.6 preview 14, as sent | Built. Graphs, a pendulum by a model, a change to it, bars, and a chat with LFM3 1.7B passed, and nothing crashed. The chat test stopped after Qwen3 1.7B had twice reached the time limit on the slow emulator, so the steps after the change of model were not reached |
| [51407364159](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51407364159) | 0.4.6 preview 15 | Built. Three steps stopped because the script still looked for the old Send button, which is a plain word in the new look. Nothing in the app was found wrong. The script knows the new button now |
| [51416113492](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51416113492) | 0.4.6 preview 16, tests | Stopped by a test that looked for three letters in 2.5 MB of encrypted bytes, where chance puts them about one time in seven. It now looks for a longer name |
| [51416046671](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51416046671) | 0.4.6 preview 16, pull request | Stopped by a test that measured memory only once. It now takes the lowest of five rounds |
| [51416024978](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51416024978) | 0.4.6 preview 16, published | Built, tested, signed and published |
| [51424286494](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51424286494) | 0.4.6 preview 17 | Pictures, downloads, loudspeaker and voices passed. A chat with LFM3 1.7B and Qwen3 1.7B, a timer, a pendulum by a model and a change to it worked. **"Earlier" in the menu led nowhere**, a fault of the app since the new look. Being called wasn't tried: a message lay on top of the button that the test waited for. The bars failed because Android dropped letters that the test typed too fast |
| [51467874484](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51467874484) | 0.4.6 preview 20 | The debate and pictures by a real model passed. A spoken question and a call by name failed, because the emulator's microphone gave no sound at all |
| [51471570126](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51471570126) | 0.4.6 preview 21 | Everything passed: questions, graphs, start, a killed download, the loudspeaker, voices |
| [51471589033](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51471589033) | 0.4.6 preview 21 | Everything passed: an image in 14 seconds, a film of it, and a film with a story while another app was open |
| [51966631796](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51966631796) | 0.4.6 preview 31, last version | Screens, notes, films, images and ARM passed. Talk was still running when this was written. With the real LFM3 1.7B: categories 30 of 30, university or a project 12 of 12, topics 10 of 14, places 59 of 64 with 2 wrong, contradictions 9 of 10. Of 35 notes among five modules it asked about 23, put 11 in the right one and 1 in a wrong one |
| [51963276109](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51963276109) | 0.4.6 preview 31, before its last change to modules | Notes on the emulator and questions on the ARM machine passed. With the real LFM3 1.7B: categories 30 of 30, university or a project 12 of 12, topics 10 of 14, places 59 of 64 with 2 wrong, contradictions 9 of 10 |
| [51956781617](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51956781617) | 0.4.6 preview 31, first version | Screens, films, images and ARM passed. Notes failed, because large scanned writing was read with doubled letters (fixed). Talk failed: a question to Qwen3 1.7B and the debate ran into the time limit on the slow processor, as in every run of this part since 24 December |
