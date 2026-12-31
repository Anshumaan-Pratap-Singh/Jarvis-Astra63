# Decisions

## A search follows the links (memory server 5.3)

On 29 December 2026 the owner asked that an AI finds the right note and then follows its links, without being told to, and searches the entire brain only when told to explicitly.

- `search_memory` begins at the one memory that fits best. Everything linked to it directly counts, and what is two or three links away only if it fits the question. The best of these go to the AI, eight in all unless it asks for more. Following every link to its end was left out: in a well-linked brain that reaches nearly everything.
- The server still compares the question with every memory to find where to begin. The AI only sees the result.
- Up to three memories that fit but aren't linked are named, so that a wrong beginning can be put right with `startAt`.
- `everywhere` gives the best matches wherever they are. The tool tells AIs to set it only when the owner says so. The page's search field always does.

## A new device scans its way in (memory server 5.1)

The owner found it hard to get the page's link to another device without emailing it, and on 29 December 2026 said yes to a QR code as in WhatsApp Web. The new device shows it, and a phone that is signed in scans it with its camera.

The key stays, because it unlocks the memories. The new browser makes a pair of keys, and the QR code holds the public one. The phone locks the page's key for it, so the server passes on something that it can't open there. Before that the phone asks, and both show the same four digits. That is for somebody who is sent a stranger's code. The stranger would still need a code from the authenticator app. Nothing is stored for a browser that only asks. What was passed ends after five minutes.

## The main copy is on the website (preview 51, memory server 5.0)

The owner, on 29 December 2026: "The website needs to hold the main copy and then the app connects to it." This replaces "The phone stays the real copy" and "Not on the page" in the section below.

**Moving over.** The memories are already on the server, because every sync has kept its copy equal. So nothing is copied for the move. The app syncs in the old way first, then sends the list of ids and hashes that it has, with links, categories and topics. The server becomes the main copy only if its own list is the same and nothing waits for the phone, all in one transaction. If the answer gets lost, the next sync finds out that it happened. A new server alone changes nothing, and with an old server the app goes on in the old way.

**Following.** `Twin` in `sharing/Twin.kt` is what the PC already did with the phone, now used by both against the server. For each memory a device keeps two hashes, of what it has and of what the server had, and so knows which side changed. If both did, the note stays in both wordings. Categories are merged from what both last agreed on.

**Nothing empties it.** Messages that replace, wipe or start afresh are refused with 410 once the main copy is there. A device that has lost its own record says what it has and gets the rest, and nothing that it lacks counts as deleted. Disconnecting a phone deletes nothing.

**Backups** are made by the server, because it now sees every change: before the first of a day, and before five or more memories go at once. The newest ten stay, and the one from the move. Bringing one back only adds what is missing. The app's own backup and monthly snapshots stay as they are.

**The keys stay.** The key to the encrypted memories is still worked out from the phone's own key, and the page has it inside its own key. So the server can't open anything by itself. "Connect a phone" gives another phone the same key, after a fresh code.

## The owner's controls on the web page (preview 50, memory server 4.0)

The owner, on 29 December 2026: "Can you make it so the master controls go on the website from me as well? Because I don't want to open the app every time." And: "every time I open the website, I want to use the authenticator bit because I don't want anyone else to access it."

**A code each time.** What a code gives lives in the open page only, not in a cookie or the browser's storage. Opening, reloading or another tab asks again, and so do five minutes in the background. The server takes it for half an hour after the last use.

**The phone stays the real copy.** The page's changes to memories wait on the server as the PC's do, and `FromPc` settles both. The page can't work out the app's hashes, so it sends the hash of the words that the owner saw (`was`). Changes to categories are the same orders that AIs leave, from "Your website". That name is reserved, and the owner isn't told what they did themselves.

**Keys of AIs.** A key made or cancelled on the page counts on the server at once. It waits there in `doors` until the phone has taken it into its own list, so that the phone's older list can't undo it. The phone takes these over before anything that such an AI added.

**Older apps** would throw away orders and additions from names that they don't know. So the app says `site` when it syncs, and without that the page refuses whatever would get lost.

**Putting back.** Only what was done on the page or by an AI is kept for 30 days, encrypted. What is forgotten in the app is gone from the server at the next sync, as before. A deleted memory comes back under a new id, because the phone never takes a forgotten one again.

**Not on the page:** deleting everything and restoring a backup. Both belong to the phone, which has the real copy.

## Files that the owner uploads (preview 49, memory server 3.9)

The owner asked on 27 December 2026 for a way to "upload files and then you store the files up there", and a minute later: "Ensure Jarvis doesn't upload a bunch of files in there without asking me."

**Asking.** A file goes up only when the owner has picked it and then said yes to a list of the exact names and sizes. That holds for the Files page in the app, for "Upload to Saraswati" in Android's share menu, which only opens that list, and for the brain page. No sync, background job, language model or AI tool can upload or delete a file. The code for it, `FileShelf.upload`, has one caller.

**Where.** On the memory server only, in its Turso database, encrypted like everything else there. Vercel's own file storage would have been a second service, with its own key and limits. One file can be 100 MB and all together 3 GB, because Turso's free plan ends at 5 GB and the memories need room too.

**In pieces.** Vercel takes at most 4.5 MB in one request, so a file goes in pieces of 1 MiB. Each is locked for its own place in its own file, so none can be swapped. If an upload fails or is stopped, what was sent is deleted, and the server clears anything older than a day that was never finished.

**Who can read them.** The owner, and any AI that has a key, which can list files and read text, a CSV or a picture. For a PDF the phone reads its words during the upload. One uploaded on the web page has none, and the AI is told so.

**What it costs.** Files aren't on the phone, in its backup or in the .zip, so the owner should keep the originals. "Stop sharing" and starting afresh on a server delete them, and both questions in the settings say so.

## The better one keeps the ball (preview 47)

The fifth result from the owner's phone, preview 45, at 8% battery on the charger: the ball at 33 at home and 43 to 49 while he loads, hears, thinks and speaks. Every step was drawn on the processor, at 60% of the points, in 9 to 15 ms. With preview 40 the chip had drawn him at 53 to 59.

- **Why the chip lost him isn't known**, because the test didn't say. Drawing ahead (preview 41) is what changed there. It fills up to 14 pictures at once, so its thread waits for the chip, and that counted as slow drawing. After a touch only two pictures wait, so one is soon late, and four of those took him from the chip for a minute, then four, then sixteen.
- **Neither counts any more.** Only pictures that really come late do, and not under a finger.
- **Drawing ahead goes first.** When the chip is too slow with it, the chip draws each picture when it is due, as in preview 40, before the processor gets him.
- **The processor has to be better.** Until now that was only checked while the language model worked. Now he goes back to the chip after a second and a half if the processor is late as often.
- **The test writes down why** the chip lost him.

## Every backup is a zip (preview 47)

The owner, on 27 December 2026: "share memory file as zip and allow it to restore from zip."

- **Without a password** a backup already was a zip with another ending. Now it is called `saraswati-backup-<day>.zip`.
- **With one,** the locked file lies as `saraswati-backup.jarvis` in a zip. Java can't make zips with a password, and the usual kind is easy to break, so the lock stays our own.
- **Restoring** finds a `.jarvis` or a zip up to two levels down, and a folder around everything, as computers make when they pack something. Files that come before the words wait in the cache until the words are restored.
- **Sharing** puts the zip into the cache, where it is deleted when the settings are opened an hour later or more.

## No images and videos for now (preview 45)

The owner, on 27 December 2026: "remove image and video creating capabilities for now."

- **What goes:** images from the image model, films of images, of drawings and of the ball speaking, and the download in the settings.
- **What stays:** the ball's shapes, drawings, graphs, diagrams, 3D pictures and photos that the owner sends. Images and films in the chat are still shown, saved and shared.
- **It says so.** Without an answer of its own a small language model would claim to have made one. An "animation" is still a drawing that moves.
- **The files on the phone** aren't deleted without the owner. The settings show their size for as long as there are any, and delete them. A download that was under way is given up.
- **"For now":** the code stays. `MAKES_IMAGES` in `Resting.kt` brings everything back, with the emulator's tests of it.

## Images on the PC, built and set aside

On 27 December 2026 the owner asked for the best image model that a PC with an 8 GB graphics card can handle, and later that day: "remove image and video creating capabilities for now." It was never released.

The finished work is in commit a27730d, with its reasons in this file there: FLUX 3 Image Klein through stable-diffusion.cpp, and the phone having its images made on the PC. To bring it back, revert the commit that took it out. It has never run on a graphics card, nor completed its test on Windows.

## Saraswati (preview 43)

The owner, on 27 December 2026: "Rename Jarvis to Saraswati."

- **Everything that is read, heard or said has the new name:** screens, settings, notifications, the widget, the app's own name, new files in the gallery, and the prompt. The app answers to "Hey Saraswati" and no longer to "Hey Jarvis". "Jarvis" in front of a request is still left out of it, because habits last.
- **What only the app sees keeps the old name:** the package and the signing key, on which updates and the Gmail sign-in depend, all stored data, the locked file inside a backup, the link to the PC, the folder on a PC, the memory server and the names of releases on GitHub. Renaming those would lose memories or sign-ins and gain nothing.
- **Saraswati is also a goddess, a river and a first name.** So the name is only taken for a call after a greeting, in front of an order, or behind a comma at the end. "Remind me about Saraswati" and "Who is Saraswati?" stay whole.
- **Without "Test" since preview 46.** The owner, on 27 December 2026: "Also change it from Saraswati test to Saraswati." The package stays `dev.jarvis.astra63.compare`, so it goes over the app on the phone. An app built from main has the same name but another package.
- **The text says neither he nor she** where that was easy to avoid. The comments in the code still say he.

- **Being called:** three small nets judge the sound together and the middle one of their three scores counts, as for the old names. They learned "Hey Saraswati" from made-up voices, English and Hindi, calm and fast. Thresholds 6, 3 and 1 for Strict, Normal and Easy. At 3, unheard made-up voices are caught 85 times in 100 in English, 94 in Hindi and 67 when very fast, with 2 mistakes in 4.3 hours. Fast calls with noise at 5 dB are the weak spot (36).

## Shapes from real models (preview 43)

The owner, on 27 December 2026: "Make sure that every shape that I ask for is properly researched and looked into, and then it's presented to the user."

- **Why:** the language model on the phone guessed shapes it didn't know. A lotus came out as a ball with a box.
- **Where they are from:** Objaverse, only models under CC BY 4.0 or CC0. For each word the models whose name, caption and picture (CLIP) fit best were compared, then every chosen one was looked at by eye. Characters that belong to somebody, brands, nudity and wrong or ugly ones went out. What was decided is in `tools/things/review.py`.
- **How they are kept:** as about 12,000 boxes that the surface goes through, with direction, one of 96 colours and the exact place in the box, about 22 KB each and 32 MB together. The app makes 48,000 dots from that.
- **Four are made by a program**, because nobody can scan them: a black hole, a galaxy, a comet and the solar system. The planets' distances and sizes are not to scale.
- **Hand-made shapes stay** where no good model was found.
- **Everything else** is looked up on Wikipedia first, and the page's description of its look goes to the language model.

## Surviving a new installation

On 27 December 2026 the owner's memories were gone after Jarvis had been deleted and installed again. The server still had them, but it didn't know the new installation's key, and would have deleted everything had it been told the new code. The owner chose their Google account's phone backup as the place for a copy.

- **What is copied:** memories, notes with links, categories and templates, the newest 20 MB of PDFs and pictures, and the phone's key to the server with the list of AIs. It lies in `files/cloud`, the only folder that Android may back up. The key is there in plain text, because one that is locked by the Android Keystore can't be opened after a new installation. Other apps can't read that folder.
- **What isn't:** the chat, which the owner wasn't asked about, models, settings, the monthly snapshots, and the link to the PC, which has to be made anew.
- **Encrypted or not at all:** `disableIfNoEncryptionCapabilities` on Android 12 and newer, and `clientSideEncryption` before. So it needs a screen lock.
- **Coming back:** Android restores the folder before the first start ([Auto Backup](https://developer.android.com/identity/data/autobackup)). A file outside the backup says that this installation has looked at it, so its absence means that the copy came from the backup. An installation that never had anything writes no copy, so it can't replace a good one.
- **The server goes first:** a copy can be days old, and telling the server only what is in it would delete whatever came later. So the phone fetches everything once (`{"back": ""}`), newer wins, and only then syncs as always. While that fails, nothing is sent.
- **Limits:** Android makes the copy about once a day, while the phone rests on Wi-Fi. The settings say when it last did. Whether Xiaomi's system does all this as Google describes hasn't been tried.

## One Jarvis, only dots (preview 41)

The owner, on 27 December 2026: "Remove all of the 3 models, character models, and remove the inner bit of the sphere. It should only be just the dots." "The voices, I should be able to choose from 3. Iris, Plato, and Brahma, as well as system." "The only name it should respond to is Jarvis."

- **One figure.** `Persona` is one object, `Theatre` has one actor and `BallFigure` one temper. The names row, the page of characters and the company of a debate are gone.
- **The solid pass is gone** from the GLSL and from the processor's drawing. It had hidden the roots of the nerves, which then looked like bars inside the ball, so arms and axons fade out at its edge.
- **Voices are only voices** (`ChosenVoice`). Whoever updates keeps what he heard last: the voice of the character on the screen, or the one speaker chosen for all.
- **Being called:** the small model that judges calls has learned four names, and stays as it is. Only its fourth, "Hey Jarvis", counts, and only when it is the likeliest of the four, so "Hey Plato" isn't taken for him.
- **Debates stay**, because the owner asked for them before and they need no figures: one ball, and a voice and a caption for each side. Famous faces and other shapes on request stay too.
- **Things are found by their kind as well.** "A lotus flower" went to the language model, which drew a box, because the ready lotus was only called "lotus" and "water lily". A kind behind a name, such as "flower" or "animal", is now left out, and the last of two or three words can name the nearest thing, which he says.

## Pictures ahead of their time (preview 41)

The fourth result from the owner's phone, preview 40: home and hearing 59, loading 53, thinking 55, speaking 53, everything else 59 or 60. The chip draws him in time, except while the language model has it for a whole step.

- **The chip can't be shared more finely**, so the ball no longer waits for it. `Ahead` draws into buffers of its own and hands each to the screen with the time at which it is to be seen. Up to a few pictures lie ready, and the screen shows them while the chip is taken.
- **Only from Android 13 on**, where a picture can be given its time. Older phones go on as before.
- **Few of them wait under a finger**, so that touching him still feels at once.
- **The mouth looks ahead too**: `Mouth` gives the shape for the moment at which a picture will be seen, not for now.
- **Not measured on a phone yet.** The emulator can only show that it works, not how well.

## The chip keeps the ball while he thinks (preview 40)

The third result from the owner's phone, preview 39 with the drawing on "Automatic": pages, menu, lists and memories at 60, but the ball at 47 while he loads, 20 while he thinks and 40 while he speaks.

- **The processor was the wrong place for him there.** It took 19 ms for each picture with 36% of the points, next to the threads of the language model and with only two fast cores. Fewer points hardly help, because most of the work is the dots.
- **The chip can do it.** The pages were drawn on it at 60 in the same seconds, and one picture of the ball takes it 4 to 6 ms. So "Automatic" now begins on the chip while the language model works as well. `Turns` compares: when 4 of 15 pictures come late he goes to the processor for 4 s, and longer after each try that fails. When the processor is no better he goes back at once and stays for a minute, unless the chip gets clearly worse than that.
- **He slowed himself down again.** From 16 ms on, `Theatre.gap` let the processor rest for as long as it had worked, which made 19 ms into 20 pictures a second. That rest is left only from 33 ms on.
- **What it costs** is not known: with preview 38, where the chip drew him at 30 meanwhile, the model wrote 9 words a second, and 10 with preview 39.
- **"No hearing here"** in that result means that the files for hearing aren't on the phone. The table then had dashes, because the step was over at once. Now it is watched for 2.5 s, and the wait for an answer begins with the thinking.

## Never below 60 (preview 39)

The second result from the owner's phone, with preview 38: the ball at 60 at home and the pages at 60, but the ball at an even 30 everywhere else, with 5 to 8 ms for each picture. The owner: "make the drawing more optimized so that the ball stays at 60 frames per second no matter what. Same with the rest of the app, even if he's thinking or doing whatever."

- **Nothing asks for 30 any more.** `Sparing`, which tried out whether moving half as often made the model write faster, is gone, and so are the calm pace, the rest after a few quiet minutes, and holding still over the web of memories. That gives up some speed of thinking on a shared chip, and some battery.
- **Fewer points instead of fewer pictures.** On the processor `Work` lowers the points of the layer in four steps, down to 60% each way, and the screen stretches them. No dot goes missing. While the voice shares the cores, it is 72% at most.
- **The processor takes over from a chip on which he is late** (`Turns`), four late pictures of fifteen, for a quarter of an hour of thinking if the language model is on it. That goes before the owner's choice of "always the graphics chip", which the setting says. A chip that is only software keeps to 30, or an emulator gets nowhere.
- **10.4 s from question to answer**, of which 8.7 s passed between the words that he had understood and his first sound. The cause isn't known. That the first sentence is held back until the second one is ready was a guess, and it was wrong: with a voice as fast as the one on that phone, simulated answers were held back for less than 0.1 s. The test now measures each step.
- **The speed test explains itself.** Each late picture is put down to what held it up: his own drawing, other threads (how late his thread got its turn), the screen, or the part of a page's way that took longest. A moving line on the test's plate gives every step a page to measure. The chip's load is read where the phone allows it, and otherwise worked out from his pictures, the page and the time the model worked. The chip time of a page contains waiting, so that number is rather too high.
- **"Each animation should be distinct."** All were put side by side. Searching looked like resting for half of the time, and chanting always did, so the first leafs through the ball from pole to pole, and the second is a lotus.

## What the first speed test showed (preview 38)

The owner's phone is a Redmi Note 13 Pro+ 5G: MediaTek MT6886 with a Mali-G610, 1220 by 2712 points, at 60 pictures a second while it was tested. Results of preview 37, sent on 27 December 2026: the ball at 52 a second at home, 30 while he spoke and in the menu, with 5 to 9 ms of the graphics chip for each picture; pages at 43 to 48, with 15 to 20 ms.

- **The ball slowed itself down.** On this chip the drawing thread waits for the screen inside the drawing calls, so 5 ms of work looked like more than 13, which is where `Work` goes down to 30. On the chip only pictures that come late count now. A chip that is only software, as on an emulator, keeps the old rule, because there drawing takes the processor from the language model.
- **30 while the language model has the same chip**, because every picture makes it wait.
- **Pages:** fading the top and the bottom of a list put all of it on a layer as large as the screen. Now only the two strips are. Two more such layers are gone: under a page that opens, and behind its title. All screens were compared before and after.
- **A gap in which nothing had to move isn't a delay.** The first test counted the pauses between two pushes of the list.
- **The speed test goes through a whole request**, because the owner asked for "a test for Jarvis actually doing its thing for all stages". `WholeRequest` lets go of the language model, the voice and the ears, and loads them one after the other, which in daily use overlap. The question is spoken by his own voice and given to the ears at the pace of a microphone. The answer goes to the voice while it is being written. He has only a short instruction before the question, so a real one, with memories to read, can take longer.
- **Loading has a movement of its own** (`load` in `ball.glsl` and `cpp/shaders.h`), because until then it looked like thinking. What is solid under the dots stays, or the cut ends of the nerves would show.

## Lighter nerves and a speed test (preview 37)

The owner asked on 27 December 2026 for the app to be as fast as it can be on their Xiaomi, and for a test whose result they can send as one screenshot.

**The nerves were 190,000 of 236,000 dots.** Each arm had the same rows of dots however thin it was. Now the rows across an arm and the steps along it follow how thick it is on the screen, so about 60,000 are left on the main screen. The rows at the outline stay twice as close, because that is where gaps would show. On a computer, one thread, 822 by 1830 points: 15 to 21 ms a picture before, 9 to 10 after. Steps wider than a quarter of an arm's thickness made its outline wavy.

**The room was painted twice.** Android painted the background of the page under the layer of the character with every update, although nobody can see it there. It leaves that out now as soon as something is drawn on the layer, and paints it again when the layer goes away.

**The menu and the pages ran at 30 pictures a second**, from the time when the character stood aside there. The nerves are now what moves in them, so they run at 60. A 3D picture or the web of memories still has the chip to itself.

**The speed test goes through the real app**, with real touches on the settings, because a scene made for a test would only measure itself. The language model works during "Thinking", in a conversation beside the chat. The microphone is off meanwhile. The chip's load comes from the phone where apps may read it (`gpu_busy_percentage`), and otherwise from the time of the app's own pictures, which leaves out the language model, so then nothing is said while it thinks. The result also says whether the app is a developer build, because Android runs those many times slower: the first file of preview 36 that the owner got was one by mistake.

## Neurons (after preview 35)

The owner asked for full redesigns on 26 December 2026, for the characters to become "just a ball of dots that can transform into anything I ask" with movements for everything they do, and then chose this one of six designs.

- **One tissue.** Whoever is there is the largest nerve cell. The seven places of the app are cells too, each with a colour of its own (`Nerves.TONES`, in the order of `Living`), tied to the ball by sheathed nerves. At home they are small and far away. In the menu they stand beside their names. A place shows its own cell and the ball at the top. The voice runs along all nerves.
- **A ball** has 20,000 dots on a sphere (`BallFigure.kt`, `ball.glsl`). It waves when it rests, shows what it hears in rings, falls apart into turning slabs while it thinks, has a band of light run over it while it searches, and beats with its own words. Gestures move all of it: a nod is a nod of the ball, a wink a quick lean, "dance", "jump" and "spin" are new. Iris, Plato and Brahma keep their names and voices and differ in colour, pace and waves (`Temper`).
- **What it can't do it says.** A ball has no hair, beard or lips. Asked for those, it says so. It can take on colours, wear things, and become a famous head, a picture or a solid thing as before. When a costume names colours for skin and hair, the ball fades from one to the other.
- **Everything is dots that touch**, so the nerves need no shader of a new kind, on the processor or the graphics chip. All of it takes 4 to 5 ms a picture at 822 by 1830 points on four threads of the build computer. It hasn't been measured on the owner's phone.
- **What is left over.** The stone head of Plato, Brahma's face, Iris's eye and the streaming lines are gone, with their files. Their code for the processor in `cpp/shaders.h` and `cpp/face.cpp` isn't used any more and can go too.
- **Fonts**: Bricolage Grotesque for names and what is said, Hanken Grotesk for the rest, as on the brain page of the server.
- **To look at every screen** as it is on a phone, build `cpp/face.cpp` as a library for the computer (the command is in `desktop/build.gradle.kts`) and run the tests in `look/` with `JARVIS_FACE` set to its path. The pictures are in `app/build/screens`.

## One page that every AI shows (memory server 3.4)

The owner asked for this on 26 December 2026: "I want the visuals to also be available via other LLMs", "I want it to all be the same. And I want it to be interactive."

- **The server sends the page, and no AI draws its own.** MCP Apps is the standard for this. Claude's help says that it shows such pages on the web, computers and phones. ChatGPT shows them on the web, and users report that its phone app is unreliable (both read on 26 December 2026). `three.min.js`, `memory-kit.js`, `memory-mind.js`, which turns the web into a brain, and `neuron.js`, which draws the cells, are the same files as in the app, and a test compares them. It was made to be light: threads are flat ribbons shaded as if they were round, and the picture gets coarser by itself where a phone is slow.
- **An AI that can't show pages gives the owner a link.** Since server 4.1 it leads to the owner's own page, which asks for a code. Before that it opened a copy for an hour without one, and the owner wants nobody else to get in.
- **The page only shows.** It changes nothing, because ticking off a task that repeats is worked out on the phone.
- **What it shows doesn't go through the AI's reading** where the AI app follows the standard. Tapping a memory tells the AI its name, so that "this one" means something.
- **Pictures, sketches and PDF pages** (server 3.5, preview 35) are drawn on the phone as JPEGs, because every AI can look at those, while few can open a PDF. So the server needs nothing to read files with. The PC still gets only the words.

## The same neurons in the app (preview 48)

The owner said on 27 December 2026: "The memory UI, like in the web, it's neurons. On the app, it's just balls." So the app dropped its own `memory-stage.js` and draws with the page's `neuron.js`.

- **What the app sets itself:** `window.STEADY` keeps the map at 60 pictures a second for as long as it moves, where the page goes down to 30 when nobody touches it. A slow phone gets fewer pixels sooner. The ground comes from the room.
- **Colours are categories**, no longer the kind of memory. `TONES` in `MemoryStage.kt` and in `brain.js` must stay the same. The kinds can still be shown alone, by their names.
- **Nothing is made up.** The page had filled a brain with small dots for memories to come. The owner said (27 December 2026): "do not create fake notes to mimic a brain, it should naturally go into a brain." So each cell is a memory, each line a link, and `memory-mind.js` moves the cells onto a brain as their number goes from 60 to 160 (from 24 to 120 until 29 December 2026).
- **No lump of light.** The owner said (29 December 2026): "Look at this huge glow and how swarmed they are." 71 memories, nearly all in one category, had become one bright mass. The light around cells now lies behind them and is never added up. A cell with many links is pulled less by each, and a web spreads out flat, in the shape of the window. So never go back to adding the lights up, and try changes with one category that holds nearly everything.
- **What it costs** on the build computer: 0.6 ms of script a picture with 40 or 300 memories (0.2 to 0.3 before), and once about a quarter of a second when the map opens. On the owner's phone (27 December 2026) the owner found the map smooth. With it open, the page ran at 60 pictures a second and the ball above it at 56, 43 at the lowest.

## A flat map with rings (server 5.4, preview 53)

The owner asked on 31 December 2026: "add a 2d view like obsidian", together with a film of another notes app in which a click on a note arranges the whole map around it.

- **Beside the brain, not instead of it.** 3D and 2D are two buttons on the map, and the page remembers the choice. `flat.js` is the same file on the website and in the app. It is loaded before `neuron.js`, which stops drawing while the flat map is in front.
- **Rings are links.** The first ring holds what is linked to the memory in the middle, the second what is linked to that. What isn't connected at all lies faintly on the outermost one, so nothing disappears. Each lies behind the one it hangs on, and a full ring gets up to four lines.
- **The first tap arranges, and a tap on the middle one opens it.** While one is open to read, a tap on another opens that one.
- **"Reset view"** (the owner's wish, 31 December 2026) brings the map back to how it opens: no rings, all of it in sight, and pulled dots in their places.
- **It costs nothing at rest.** Pictures are only drawn while something moves. Every dot is on a spring, so a tap in the middle of a move sends it elsewhere from where it is.
- **Without WebGL** the flat map is what shows, in place of the plain list.

## Categories on the memory server (after preview 31)

The owner asked for this on 26 December 2026: "I want it to exist on the brain, on the second brain. So any AI can access, or any LLM can access the categories."

- **The phone's copy stays the real one**, as with memories. It sends all categories, encrypted, whenever they differ from what the server has. An app that doesn't send them yet is left as it is.
- **What an AI changes is an order.** The server shows the result at once, to every AI, and keeps the order until the phone says that it has dealt with it. So neither copy undoes the other. The phone counts what an AI sorted as placed by the owner, because the owner asked for it, and its own sorting leaves that alone.
- **Moving a note doesn't take it out of People or Places**, because a note can be in two places and who or where it is about hasn't changed.
- **No new permission.** A key that may only read sees categories and changes none. Removing a category never deletes a note.
- **The PC app doesn't show categories yet.**

**Every person has a place of their own.** The owner asked for "subcategories with people's names. Full names." Whoever the owner calls a relative or friend is certain. The language model judges every other name, because capitals mark firms and films too. A first name is used until the whole one is known. When two people share a first name only the owner can tell, so Jarvis asks.

**Sorting goes on by itself.** On the owner's phone "Finish the sort" went to the language model, which made up a list and claimed that it was sorted. So the wish to sort is now kept in the database until it is done, one slow answer no longer ends it, "finish the sort" and "is it done?" are commands, and a reply that claims a sort is corrected.

## Places, Education, and AIs that may change memories (after preview 30)

**Places** has a country, a city and then a note for each place, as the owner asked on 26 December 2026. Only places that matter go in: where they have been, want to go, or have an opinion on. The note for a place is the one kind that Jarvis writes himself. It holds nothing but the name and where that is, it is linked to every note that names it, and it goes with the last of those. One that the owner deletes is not made again.

**Which country a city is in comes from a list, not from the model.** GeoNames' cities with more than 15,000 people lie in the app, 564 kB unpacked. A small model makes up what it doesn't know, so when a note doesn't say where a place is, the model is asked in two ways, and the answer counts only when both are the same real city. Otherwise the place waits and Jarvis asks "Which city is Dishoom in?".

**Education and Projects are kept apart by asking about university first.** An essay takes several steps too, so asking about projects first put coursework there. The name of a topic must have a word from the note, so that the model can't make one up.

**Asking what it was like somewhere works better than asking whether the place matters.** LFM3 1.7B turned away half of the right places when asked the second. Only for whole cities and countries does it have to say yes to both. On 64 notes, 59 came out as wanted, against 12 of the first 22 before. Two put a place in the wrong spot, and the others were left out or left open. 20 of the 64 were written after the questions were chosen, and 18 of those were right.

**When a note could go in several places, the owner decides**, as they asked. The model never says that it is unsure, but then it takes whichever name comes first. So it is asked once in each order of the modules, and two answers mean a question for the owner. The same goes for "Economics" when there are Microeconomics and Macroeconomics, and for a university note that names no module, such as "The lecture moved to room 3". Asking it to list every module that fits was no use: it listed nearly all of them for any note. Each note is asked about once in the chat, and it waits under Categories after that.

**Other AIs may now change and delete**, which reverses the decision below, because the owner wants an AI to do exactly what they ask. The phone's copy stays the real one: the server only passes a change on, with a hash of the words that the AI saw, and the phone turns it down when they have changed since. Five or more deletions by one AI within a day wait for the owner's yes. The phone counts them, not the server, and it counts over a day, so that asking for them one by one is no way around it. Jarvis says afterwards how much an AI changed.

## Obsidian's best plugins, made part of Jarvis (after preview 29)

The owner picked 19 features on 26 December 2026. They are built into Jarvis. Running Obsidian's own plugins would need its whole program around them.

**Everything is words in a note.** A task is a line with a tick box, a number is a line in a note called "Tracking: weight", a sketch is a link to a small file, and a live table is a fenced block. So search, links, backups and the Markdown export work with them without rules of their own.

**The owner's hand wins.** Jarvis never moves what the owner placed. A note that fits nowhere waits under "Not sorted", because a wrong place is harder to notice than none.

**Disagreements are asked about before saving**, for notes, memories and decisions, and "override" skips the question. With the real LFM3 1.7B on a computer it saw 9 of 10 contradictions and let 10 of 10 harmless notes through.

**Dates, tables, charts and rundowns are worked out by code.** The model only writes where words are needed.

**A long ramble keeps its words, not its sound**, as the owner chose.

**Words in pictures** are read by PP-OCRv5, an optional download of 21 MB, so that it works with every language model. Version 4 didn't know the pound sign. Marks in a PDF are kept as places on the page, beside the file, which stays as it was.

**Refused by the owner:** spaced repetition, periodic notes, the whole of Templater, and At People. **Only on the phone for now:** categories, sketches and PDF files don't go to the PC.

## Other AIs ask, and only the owner decides (after preview 28, replaced)

An AI with a key could add, but a wrong memory could only be put right in Jarvis. It can now ask to forget or correct one. The request waits on the server, encrypted, and the phone shows it with the words as they are and as they would be. Nothing happens before the owner has said yes, because an AI may have picked the wrong memory, or may have been told to ask by something it read. A request carries a hash of the words the AI saw. If they have changed since, it is turned down, so the owner never agrees to something else than was meant.

A topic used to go as soon as one of its memories was forgotten, and came back only when the phone next sorted while charging. It now stays with what is left, as long as that is three or more. The summary still goes at once, because it was written from what was forgotten, and so does a name with a word that none of the rest has.

The server's rules for passwords were weaker than the phone's, so other AIs could read for a while what the phone then turned down. `shared-memory/lib/secrets.js` and `Privacy.kt` now have the same rules and must be changed together.

## Learning by itself

The owner asked on 23 December 2026 for Jarvis to learn from trusted sites without being asked, and to keep what it learns on the phone. The model itself is not trained. Jarvis saves pages, searches them when a question fits, and shows the site, the date and the link.

**Sites.** Only ones that offer their pages to programs under a licence that allows copies: Wikipedia, Wikibooks, Wikiversity and Wikivoyage (CC BY-SA 4.0), MedlinePlus health topics (public domain) and GOV.UK (Open Government Licence v3.0). It never follows links to other sites. The side sources answer any search with something, so their pages are kept only when the title is about the topic.

**Topics.** The subjects of the owner's factual questions come first, cut down by the same rules as a web search. Personal questions, commands and memories never become topics. After that it reads the neighbours of the pages it has, one step further each time, and then a list of general subjects. Forgetting a memory also drops the topics that repeat it.

**When.** Off until the owner switches it on. Then between 22:00 and 07:00, while charging and on a connection that isn't metered, one request a second at most. Android gives each run about ten minutes, so a night is worth hundreds to a few thousand pages. All of Wikipedia comes much faster as the offline pack. A site that says to wait is left alone for as long as it asks.

**What the sites learn.** The topics that Jarvis looks up, and the phone's internet address. Not the chat, the memories or the owner's name.

**Storage.** One SQLite file with full-text search, outside the backup, 5 GB unless the owner chooses another limit. When it is full, pages about new questions replace the ones furthest from the owner's topics. Pages are read again after 30 days. A page that the owner deletes stays away.

## Thinking comes first (v0.4.6, after preview 25)

The owner said on 24 December 2026 that thinking takes "very long", and that the model and the drawing suffer from sharing the graphics chip.

**What was wrong.** With "Automatic" they never shared it: while the model works, the processor draws. But "Find the fastest setup" multiplied the square of how smooth the character is by the root of how fast the model writes. So a perfectly smooth character won even when the model wrote at half its speed, and the search then chose the chip for both. Whether that happened on the owner's phone isn't known. Now the ways that answer about as quickly as the quickest one are compared, with the wait for the first word included, and the smoothest of those wins. A setting that gives the chip to both is put back to "Automatic" once, and the chat says so. Whoever chooses it again keeps it.

**What the processor's drawing costs.** One picture of a character takes 9 to 15 ms of one core of a server, so 60 a second keep most of one core busy, and more on a phone. That takes memory speed and power from the graphics chip, and nobody has measured how much on a phone. So `Sparing` finds out there: the first eight long answers with each model alternate between 60 and 30 pictures a second, and 30 stay only if the model writes at least 8% faster with them. Nothing changes while he doesn't think, and nothing is taken away from how he looks. (Taken out again in preview 39, see "Never below 60".)

**Judging memories** may take 2.5 s instead of 5 before the answer begins. The nearest ones come first, and what isn't judged in time is left out, as before.

**The speed report** now says how much the model had to read before its first word, and how long looking things up and judging them took.

### The lines of air were asked for in every strip

The processor draws a picture in 58 strips of 32 rows. For every strip it went through all 12,288 pieces of the lines of air again, 700,000 checks a picture, although a line touches only a few strips. Each piece's rows are now worked out once. On a computer, one thread, 822 by 1830 points, thinking: Iris 11.95 to 7.92 ms a picture, Plato 8.87 to 5.21, Brahma 10.39 to 6.42. In 45 pictures compared, at most 2 of 1.5 million points differed, by 1 of 255. Not measured on a phone. That is work the language model gets back when the processor draws; when the graphics chip draws it changes nothing.

### Judging memories took most of the wait

Timed step by step with Gemma 4 E2B on four cores of a computer, with three memories found that share no word with the question: 1.5 of the 2.0 s before the first word went to asking the model whether each of them helps. The answer itself began 0.5 s after that. Questions that bring no memories don't have that wait.

- **The model writes one piece for "Yes" or "No", not two.** The same 36 verdicts with E2B, LFM3 and Qwen3.
- **The examples for judging are read once.** They were used up by each question and read again after the reply, 1.4 s of work that could hold up the next question. Now each question works in a copy, with models whose copies are independent (not LFM3).

| Gemma 4 E2B, average of four questions | First word | First sentence |
|---|---|---|
| Nothing begun early | 1.95 s, now 1.70 | 2.93 s, now 2.61 |
| Begun in a pause of 0.7 s | 1.24 s, now 0.91 | 2.16 s, now 1.77 |

Not measured on a phone. Tried and dropped, on 12 memories that help and 24 that don't: a shorter question (7 kept instead of 10, and no quicker), naming the question only once (6), and all memories in one list (a third quicker, but it missed "Shellfish makes me ill" for a prawn curry). A Qwen3 file of half the size (`dynamic_wi4b32_afp32`) wrote as fast as the present one on a computer and began later.

**On an ARM server** (Android emulator, LFM3 on the processor) a picture then took 4.8 ms instead of 6.7, and the model wrote 8.6 pieces a second instead of 7.3. One run each.

**Typed questions are begun early too**, as spoken ones were already: 0.25 s after the end of a sentence, or 0.9 s after the last letter. Typing on throws it away. That costs some battery for answers that nobody asks for, and saves up to the whole wait before the first word.

From preview 28 on it is 0.6 s after what may be all of the question, and at once when the finger touches "Send". LFM3 keeps the 0.9 s, and isn't asked after words like "What is the", because it has to read the whole conversation again after an answer that was thrown away. With 0.6 s for every model the emulator, which reads slowly, was still reading after two minutes.

**Tried and dropped for Iris.** Of her 27,000 pieces of fibres tried in a picture, 12,000 are hidden ones that are tried again to see whether they show now. Trying them half as often saves a tenth of the drawing, but twice as many points are wrong (2,200 instead of 1,050 of 1.5 million).

## Famous names (v0.4.6, preview 28)

A recogniser writes a name that it doesn't know by its sound: "Walter Ulbrich", "Karl Barx", "Amartiasen". The question then goes to the wrong article, or to nobody.

- **A list of names comes with the app:** the titles of the 34,991 articles that Wikipedia calls vital, 200 kB in the APK. `FamousNames` compares how they sound with what was heard, and writes the name when it is close enough and no other name is nearly as close.
- **Only names of several words are written,** because one word fits some name far too easily. A single word may become such a name when it has nine letters or more.
- **The owner comes first.** Names from the memories and notes are put right before, and this leaves them alone. So does it when the surname is already right and the first name isn't close: Chidi Smith isn't Zadie Smith. The list says nothing about the owner, so it also works while the phone is locked.
- **Only the careful words are treated,** those that stay. A sentence takes 2 to 6 ms on a computer, which is too much for each change of the quick ones. Reading the list takes half a second, aside, when the microphone first opens.
- **Measured** with 400 questions about famous people and places in three synthetic voices, heard by Parakeet Unified: 262 names were written down right before, and 330 with the list. The rules were made on half of the questions, and the other half did no worse. None became the name of somebody else.
- **What it breaks:** 8 of 7,900 written questions with right names got a wrong one, such as Richard Price for Richard Briers. Of 4,200 sentences with the names of ordinary people, none changed. In 1,811 recordings of real people reading aloud, two changed, both rightly. A first version made "South Park" of "Southwark", so a single word now has to be closer than several. Of 108 requests with places, singers, companies and films of today, none changed.
- Real recordings with accents had 106 wrong names in 4,891 words. Only 37 of these are in the list, and few of them are close enough to be found. So this helps with questions about the world, and hardly with accents.

**Tried and dropped for the same preview.** Telling the language model that a word may be misheard: it didn't answer more questions rightly. Beginning the first sound before the first piece of a sentence is complete: 0.29 s sooner in a simulation, but with more breaks inside phrases, and with only 0.06 s left once those were avoided. Hearing each sentence at three speeds and voting on the words: 3.9 instead of 4.5 wrong words in 100 with an Indian accent, for three times the work before each answer.

## Sums need no model, however they are asked (v0.4.6, preview 27)

Jarvis has worked out sums exactly and at once since 0.4.6, but only when they were asked in a few ways. The owner said "do 5 plus 4", and that went to the language model, which is slow and wrote "plus" twice. Of 78 ways to ask for a sum or a conversion that people use aloud, 33 were understood before and 75 are now (`SaidSums`). New are orders ("take 5 from 9", "multiply 6 by 7", "double 48"), questions with their verb at the end ("what does 5 plus 4 equal"), money and other things that are counted ("20% off £45.50", "3 pounds 50 times 4"), shares, averages, tips and splitting a bill, and going on with the last result ("times that by 2").

- Pounds and dollars, or minutes and hours, in one sum still go to the model. So does everything that isn't a sum from its first word to its last, such as "add 5 to my list".
- "Half 7" stays a time.
- The voice makes the answer while the owner pauses, as it does for the model's answers. It also does that for "what's your name".

## Dates and clocks need no model either (v0.4.6, preview 27)

"How many days until Christmas?" went to the language model, which can't count days and isn't sure what day it is. `DatesAsked` answers these from the phone's calendar: how long until or since a day or a time, which day a date is, when Easter and other well-known days are, what time it will be in 45 minutes, how many days a month has, and what time it is in more than 600 places. The phone's own list of time zones has more than 400 of them, with their summer times, and `Places` adds countries and other large cities. A country with several clocks gets two of them. For "next Friday" it gives both days, because people mean different ones. It leaves out days that depend on the moon or that differ between countries, such as Eid or a national day.

"Say that again" repeats the last answer. The language model wrote a new one before.

## A word at once (v0.4.6, preview 27)

The owner wants to wait 0.05 s at most. The answer can't be there so soon on a phone: the model has to read and write first, and then the voice has to speak. So Jarvis says a word or two while he thinks, as people do. **That is not the answer, and it never counts as one.** The speed report gives the wait for the answer as before, and the word before it as a number of its own.

- **Only after a spoken question or request**, and only with the characters' own voices, which have the sound ready. The phone's own voice would have to make it first.
- **It suits any answer.** "Let's see." for a question, "Right," for something to do, "I see." for something that the owner tells, never the same twice in a row. Greetings, thanks, "who are you", anything short, other languages and anything sad get none.
- **Nothing is said first when the answer is about to begin**, because its first words were made while the owner paused, or are being made. The word would only hold it up.
- **The words were checked by a recogniser of sounds.** 20 were made in all three voices. "Hm", "Mm" and "Sure" came out as something else, so they are left out.
- **The owner may still go on.** The microphone stays open until the answer begins, so it can hear the word itself. What sounds like it and begins while it plays is not taken for the owner, and is cut from the front of what they say.
- It can be switched off under "While I think" in the settings.

**A debate was silent.** Before the first of them has his turn, the narrator gets a part without any words. It took that for a fault, so the whole debate was only written. A part that nobody wrote anything for is no fault now.

## Words the voices get wrong (v0.4.6, preview 25)

`Terms` spells a word the way the voices need it, so "stochastic" gets its k. For preview 25, Plato said the 16,000 most common English words on a computer, and a recogniser of sounds compared each one with a dictionary. About 670 were too far off and may be wrong. The recogniser makes mistakes too, so the list says where to look, and no more.

- **A spelling only goes in when it was better in all three voices**, in three sentences each. 50 of the first 68 words and abbreviations passed, such as "cuisine", "Sioux", "Gloucester" and "HIV". "Curriculum", "finale" and others that no new spelling helped in every voice stay as they are. For preview 26 29 more passed out of the next 60.
- **Names that are said in two ways are left alone**, such as "Jaime". So are words that a voice says as the British do, even when the dictionary, which is American, disagrees.
- **An abbreviation that is a word too counts only in capitals.** "He led with a red LED" needs both. So an entry in capitals in `Terms` is looked up as it is written, before the lowercase one.

## English is never taken for another language (v0.4.6, preview 25)

The owner asked for "5 plus 4" and heard "a completely different language", though the answer was written in English. On a computer Qwen3 1.7B writes "5 plus 4 is 9 because 5 plus 4 equals 9", and the voice read it in French: `languageOf` counts short words that are common in one language. "Plus" was among the French ones, and there were two of them against a single "is". "Per" and "come" did the same for Italian: "At 100 pounds per day per person".

Now those lists hold no word that is common in English too, one word twice counts as one sign, and more English words count for English. In 85,307 pieces of English, most of them from school sums, 6 were taken for another language before and none is now. Hindi is still found in 98 of 100 sentences. Single sentences in Italian, Portuguese, Dutch and Turkish are only recognised in 6 to 17 of 100 cases, about as before, so a short answer in one of those can still be read as English.

## Figures and signs in words (v0.4.6, preview 24)

The owner wants to hear words "absolutely seamless" (24 December 2026). In 72 whole answers by the three characters nothing stuttered, but "6°C" and "67 W" came out garbled.

**Why.** The downloaded voices guess how figures, units and signs are read, and leave out what they don't know. In 110 sentences "5 km" became "five timer", "£3m" thirty pounds, "9:05" nine five, "-5" five, "30 ± 2" thirty-two and "x ≥ 2" x two. A recogniser heard about half of them right.

**What is done.** `figuresRead` writes them out the way people in Britain say them, before a voice gets them: units with "a sixty watt bulb" and "sixty watts of heat" told apart, money, times, dates, years, ranges and scores, fractions, sums, kings and wars, versions, telephone numbers and a few short forms. Where the voices still read a letter wrong, such as y as "ee", the letter is spelled as it sounds. The same sentences then came out right in 96, 94 and 99 of 100 cases for Iris, Plato and Brahma. The rules were written with these sentences in view. Of 64 others, nearly all were right too. All of this is what a recogniser heard on a computer, not a person. The words on the screen and the lips follow the written word that each part belongs to. The phone's own voice reads figures well, so it gets them as they are.

## Names in the middle of a sentence (v0.4.6, preview 22)

The owner heard Brahma stutter over his own name, and otherwise get it right only now and then.

**Why it happened.** A sentence is made in English, and each name in it on its own, in its own language. Then the name takes the place of what the English voice made of it. That place was found by the same rough method that moves the lips, which listens to three bands of sound. On 36 sentences in three voices it was wrong for 53 of 186 names, by up to a third of a second. A piece of the English word was left standing next to the real one, "brumhaa-ma", or the word after the name lost its beginning.

**How the place is found now.** A small network hears which of 22 sounds the voice is at, a hundred times a second, from 20 bands and what comes just before and after (`core/speaking/Ear.kt`). It has 6,176 numbers of one byte each and is part of the code, so there is nothing to download. It was trained on a computer with 638 sentences in the five downloaded voices, made up for this and spoken by them. A much larger recogniser (wav2vec2 with espeak's sounds, Apache-2.0), which isn't in the app, had said which sound is where. No recording of a person was used. The table of names now also says how an English voice reads those that it doesn't read as their letters suggest, such as "neetchy" for Nietzsche, because it has to be known what to look for. An A in a name may be any of three sounds, because each voice picks its own. A cut goes to the quietest place within 30 ms.

**How well it works.** Judged by the large recogniser on the same 186 names, 16 are still said to be off. In all but a few of them it is the judge that runs two vowels into one: in the finished sentences it hears the name once, and whole. All 146 names and foreign words that Jarvis knows were then checked in all three voices, in new sentences. Ten had left something behind, and were corrected. The recogniser is no human ear, so the owner's verdict counts.

**Other causes of a stutter.** The end of a word made on its own dies away, and too much of it was cut off, so that Dharma could lose its last A. A click before the first word kept up to 0.3 seconds of silence there. And a name that is said for the first time takes a moment longer to make, so "Brahma" is made as soon as the voice is ready.

## Films of drawings and of the characters (v0.4.6, preview 22)

"On the phone, animated" also meant films of moving 3D scenes and diagrams, and of Iris, Plato and Brahma themselves. Both need no images and so no download, and both are 1080 by 1080 points, because lines and letters show it when a film isn't sharp.

**Which kind it is.** "Make a video of the graph" and "film it" take the drawing on the screen. What has to be right is drawn even when nothing is on the screen yet: graphs, charts, diagrams, shapes, orbits, and whatever a film should explain. An image model only knows what such things look like. Everything else stays a film of images. "Make a video of Plato saying …" and "say that in a video" show the character. Of the owner's own words he says exactly those. For "talking about …" the language model writes what he says, about as much as fits into the time asked for. After a debate, "make a video of the debate" has each of them say his part again.

**A drawing** first draws itself, as on the screen but slower. Meanwhile the character on the screen says what it shows, if there is something to say, with the words below. Then a 3D picture goes once round, sliders go to both of their ends and back, a graph or chart is followed by a finger that reads out its values, and a fractal is dived into, at a place that was picked for each kind because there is something to see there all the way down. What moves by itself shrinks until all of it can be seen. A list or table that is too long keeps the size of its letters, and the film goes along it (`core/films/Drawn.kt`, `app/films/DrawnFootage.kt`).

**A character** is drawn for the film by the same code as on the screen (`app/films/Portraits.kt`), with the look that the owner gave him, and before his own background. The processor does it, on a stage of its own, so he goes on moving on the screen. The voice is made before the first frame. So the mouth has all the sounds at hand, as it has on the screen, and the film knows how long it is. When several speak, the film cuts from one to the next. There is no music under it. Each of them speaks with his own voice, also when somebody else is on the screen, so the voice can now make sound for a second character without changing the one that is speaking (`OwnTalker.beside`). When the downloaded voices aren't there, the phone's own voice does it. Without that one there is no film, and he says so.

**Nobody hears a film while it is made**, so its words are said in whole sentences. From preview 26 to 27 they were cut into pieces of a few words, because a film was taken for a listener whose sound had just run out. Between two sentences the voice can go on with a reply. Before, a drawing's words were made in one go, and a reply that was being spoken had to wait for all of them.

## Films made on the phone (v0.4.6, preview 20)

The owner asked on 23 December 2026 for "video generation" by all three characters. A model that makes lifelike video needs far more memory and time than a phone has, so they chose between a service on the internet and films that the phone makes itself, and took "On the phone, animated". Nothing leaves the phone.

**How a film is made.** Each place in it is one image from SD-Turbo. Depth Anything V2 Small, which comes with the same download, says how near everything in it is, and so a camera can move through it: near things pass faster than far ones, and what is near covers what is behind it. A film of 12 seconds is two such places, and one with a story has two to six.

**What moves by itself.** Four more images follow the first. They start from what it was after half of its steps, with its noise a little further along: moved to the right where the sky is, and turned round where water or fire is. So clouds drift, waves roll and flames flicker while everything else stays as it was. Only the sky has no nearness at all, and that is how it is found, because a distant wood is nearly as far. Close to the ground it stands still, which keeps distant hills and the tops of towers in their places. What stands in front of the sky is left out of what moves on: in the first example a second lighthouse grew beside the real one. Rain, snow, leaves, embers, bubbles and lightning are drawn between the near and the far things. People and animals don't walk or move their mouths.

**The story.** "A film about" or "a story" makes the language model write it, one sentence to tell and one description to paint for each place. All places are painted in the way that the first one was. A film "of" something has no story. If the model writes something else, the film goes without one.

**Sound.** The character on the screen tells the story in his own voice, with the words below the picture. Rain, thunder, wind, waves, a river, fire, birds, crickets, streets and the sea from below are worked out in code (`core/films/Sound.kt`), and so is the music that a story has. So there is nothing to download and nobody else owns any of it.

**The file.** The phone's own encoder writes an MP4 of 720 by 720 points with 30 frames a second. It is kept with the chat and deleted with it. "Save to photos" puts a copy among the phone's films, and its name says that it is an AI film. While a film runs, the microphone is closed, because what is told in it isn't meant for Jarvis.

**Time.** On a computer with four cores a place takes about 25 to 40 seconds, and a film of 27 seconds with a story took 2 minutes 39. The time on the owner's phone isn't known yet, so nobody is promised one. The speed report says how long the last film took.

**While the owner is elsewhere.** Android stops an app a few seconds after it has left the screen, and a film takes minutes. So when the owner leaves in the middle of something, `AwayService` holds on to Jarvis with a notification until it is done or the owner is back. It starts only then, because nobody needs a notification about what is on the screen, and because Android allows it at that moment. Android gives an app six hours of it in a day.

**What it won't make.** The same as for images: nothing indecent, and nobody whom it can only guess at, such as the owner. The words that the language model writes are checked too. The owner's own photos can't be animated.

## Images made on the phone (v0.4.6, preview 19)

The owner asked on 23 December 2026 for "image creation" by all three characters, and agreed to a download of over a gigabyte for it.

**The model.** SD-Turbo by Stability AI, in 8 bits and cut into parts for LiteRT by frankdu, pinned to one revision, 1.22 GB. It was made to need few steps: one step already gives an image, and four look much better, so there are four. Its files were cut up so that only one of them has to be in memory at a time. Larger models are better at hands and at writing, and would need several times the memory and time.

**The last part.** What turns the model's own small image into one that people can see took 10.6 of 14 seconds and 1.7 GB of memory on a computer. TAESD by Ollin Boer Bohan does the same in 0.4 seconds, and the images look almost the same. It only exists as a file of numbers, so the app brings the LiteRT file without them (15 KB) and `Developer` puts them in. `/mnt/project-files/tools/images/` has the scripts that made that file.

**Speed.** On a computer with four cores a step took 2.7 seconds, of which 1.9 went into arranging the model's numbers for the processor, again for each part. LiteRT can keep the arranged numbers in files, and then a step takes 1.2 seconds and at most 520 MB of memory. They take 0.9 GB in the app's cache, where Android may delete them. The time on the owner's phone isn't known yet. It works on the processor, because the graphics chip already has the language model and the character, and its threads give way to the voice and the character.

**What counts as asking.** `core/images/AskingImage.kt` decides by the words alone. "An image of", "a photo of", "a painting of", "a wallpaper" and the like make an image. "Make a picture of" makes one when the download is there, unless it has to be exact, such as a graph. "Draw" still draws with lines. While an image is on the screen, "make it night", "with a red hat" or "a dog instead" change it, and "another one" makes one that is different.

**Changes.** The same seed with a slightly different description gives a similar image, so a change keeps the seed. The language model writes the new description. Whatever a description names is painted, also after "without", so such words are taken out again.

**What it doesn't do.** Indecent images are refused by their words, before and after the language model. It never starts from a photo, so nobody's photo can be changed with it, and it says that it doesn't know what the owner looks like. A copy that is saved or shared says inside that it is an AI image.

**Where they are kept.** In the app's private storage, as long as the chat that shows them. They aren't part of the backup file yet.

## A debate between the three (v0.4.6, preview 18)

The owner asked on 23 December 2026 for Plato and Brahma to argue and Iris to sum up: "Only if I specifically request it though, and put them all on one screen when I ask."

**When.** `core/chat/Debate.kt` looks for an order to debate or to argue, without the language model. A question about debates, a debate that the owner has tomorrow, or "argue with me" starts nothing. Without a topic Jarvis asks for one, and takes the next thing that is said for it.

**How.** Five turns: each argues twice, then the third sums up and says who convinced it. Every turn is a request of its own to the same model, with that character's nature and side, and with what the other has just said. One long text by the model for all of them came out as one voice. Small models lose their side quickly, so each turn ends with a question that can only be answered from that side, and the second round gives each of them something else to think of. Sentences that somebody has already said are left out, and so are sentences in which a character speaks of itself as of somebody else.

**On the stage.** `Theatre` can hold several characters. Those who argue stand side by side, and the one who listens steps back a little. Iris watches from above and comes down to the middle at the end. They share out the dots of one character, so that it takes about as long to draw all three as one. The lines of the wind part for all of them together.

**On the screen.** While a voice reads it, only the words of whoever speaks are there, in his colours. All of it stays in the chat afterwards. The model later sees only the end of it, because the whole would push out the rest of the chat.

## Wind and Glass (v0.4.6, preview 15, replaced by Neurons)

The owner asked on 23 December 2026 for "a complete overhaul of UI", with nothing of the old one as a reference. From several live looks they chose **Wind**, and from three menus **Glass**.

**What they ruled out.** Plain and minimal ("Make it 20 times more detailed"). Carved gold and other historical ornament ("far too much ... modern, dynamic, sleek, but also maximalist"). Many small marks ("it isn't sleek"). Anything that crosses or crowds the character ("I want the center to be the character model"). A head that a finger can turn. Gaps between the dots, and also a face so full of them that it is solid: the dots are evenly spaced with a small gap.

**Wind.** Fine shining lines stream from side to side and part round the character, as water does round a stone, and round the drop to talk. They come nearer when he listens, run faster while he thinks and swell with his voice. They are drawn with the character, by the graphics chip (`figures/air.glsl`) or by the processor (`stream` in `cpp/face.cpp`), so both have to be changed together.

A graphics chip can draw nothing at all and not say so. On the emulator the stage once stayed black that way, or for another reason that wasn't found. So the second picture that the chip draws, each time it takes over, is looked at before anybody sees it. When three rows of it have a single colour, the processor goes on drawing, and the chip is tried again a minute later, then after four.

**Glass.** Everything that can be pressed is a drop or a sheet of glass, and nothing else is. What is chosen is a drop in the main colour, and only what is on right now glows in the hot one. What a character says never lies on glass. `look/Glass.kt` works out the light once for each palette, and after that a piece of glass is only a picture that is drawn.

**Six colours for each character** (`look/Palette.kt`): ink, main, second, hot, ground and deep. A background that the owner asks for gives a new palette, on which words stay readable. The typeface is Mona Sans in five weights.

**The menu** shows a small living picture for each place: a web of memories, a knot, voices, a clock, dots, a ball of points and rings. Settings are beads on a string, each with a sentence in the character's words.

## Faces of real people (v0.4.6, preview 16)

The owner asked for the face of Abraham Lincoln and got only his clothes. On preview 15 a language model then changed colours and the background that nobody had spoken of.

**Whose faces.** People of history of whom somebody scanned a statue and shares it under CC0 or CC BY 4.0. People who live now, and those without such a scan, stay costumes: hair, clothes and build on the character's own face.

**How they are made.** The scan is turned to the front and scaled until its eyes and mouth stand where Plato's do. 42,277 evenly spaced dots are laid on it, as many as Plato has, with how much light reaches each. Then `plato-stone` moves it like Plato, with three numbers for how far apart the eyes are, how wide the mouth is and how it curves (`look/figure/Faces.kt`). Each dot also knows whether it is skin, hair, beard, eyebrow or lip.

**Stone first.** A face looks as it was carved. The colours of life come when the owner asks for them, because nobody knows them exactly.

**Only what was asked for.** Everything that a language model writes about a look is compared with the request, and what the request doesn't speak of is dropped (`speaksOf` in `core/looks/Asked.kt`). Costumes never change what is behind the character.

## The Thread design (v0.4.0, replaced)

The owner chose direction B, Thread, from three on 22 December 2026: one unbroken line on a single field of colour, with large Figtree type and no cards. The line shows what Jarvis is doing. It hangs slack when idle, waves with the real microphone level, loops while thinking, closes into a circle when something is done, swells with the real voice level, breaks on an error and lies thin when muted. `look/LineMotion.kt` holds every shape as plain arithmetic. The line is drawn without recomposing the screen, at about 30 frames a second while the model writes, because the model shares the graphics chip.

## Pictures (v0.4.0)

**The model writes short lines of a small picture language, not code.** `core/visual` reads them one at a time, so each part appears as soon as its line is finished, and a line that makes no sense is skipped. The app draws the result natively. Nothing that a model writes is run. A picture has at most 200 lines and 500 repeats.

**What can be read exactly never reaches a model.** Formulas, numbers that the owner gives, and simple changes such as "make it blue" are drawn at once and are always right.

**The models are the weak part.** On 56 requests that they had not seen, run with the app's prompts on a CI processor, these showed what was asked for. One person's judgement, one run each.

| Model | First prompt | Second prompt |
| --- | ---: | ---: |
| Gemma 4 E2B | 16 | 14 |
| Qwen3 1.7B | 17 | 20 |
| LFM3 1.7B | 8 | 10 |
| Gemma 4 E4B | 30 | not finished |

The second column is flattered, because three of those requests are now answered without a model. Charts, timelines and steps go best. Free drawing, movement and facts go wrong most.

## Speaking while the reply is written (v0.4.0)

On 22 December 2026 the owner reported that the voice was slow, choppy and silent until the whole reply was on screen. Most replies are one sentence, and the first version waited for whole sentences.

**`Narrator` starts after the first few words.** While they play, more text arrives, so later pieces are whole sentences. It cuts a piece short only when the sound is about to run out. It removes the silence that an engine adds around each piece and plays everything through one `AudioTrack`, so the pieces join. Android's speech engine reports when each word starts, so the screen follows the voice. If a model writes more slowly than speech, as on the emulator, the phrases stay short.

**Each piece is as long as there is time for** (`Pacing`, `PieceCutter.best`), from preview 26 on. Before, the second piece was always a whole sentence, so a slow voice held the first words back for seconds, and a long sentence later on could leave a pause. Now `Pacing` measures how long the voice needs for so many letters. The next piece is the whole sentence if that is ready before the sound runs out, and otherwise the longest part that is, up to a comma if it can be, then before a word such as "and" or "because". The first piece has at most about 60 letters, and waits up to 0.9 s for a comma rather than stopping before a joining word, and 1.3 s rather than stopping between any two words. In a simulation of 14 answers, with voices from 2 to 6 times as fast as speech and models that write 7 to 35 pieces of words a second, the first sound came after 1.51 s on average instead of 2.36, and the silence in an answer went from 0.13 s to 0.01, the longest from 2.9 s to 0.6. The price is that 6 in 10 answers have one break inside a phrase, where it was 3 in 10. In 28 answers cut that way, spoken by Iris and Plato, a recogniser heard 871 of 872 words right. From preview 27 on it also avoids a break shortly before the end of what is written so far, because the sentence may end there: "... while the rest" and then only "is written." In the same simulation 12 instead of 22 in 100 answers had such a piece, and nothing came later.

**Four optional voices: Supertonic 3 through sherpa-onnx 2.0.4** (145 MB, OpenRAIL-M). The owner picked them by ear from six samples and wanted something natural and soothing, not necessarily British. They replace Kokoro-82M, a British voice on the graphics chip, which paused on his phone because the language model and the screen use the same chip. On two cores of a Neoverse N2 server, Supertonic needed 0.39 s of work for each second of speech with 8 steps and 0.26 s with 5, and Kokoro 0.93 s. It runs on three processor threads. The app times it when it starts and uses 5 steps if 8 leave little to spare. If it still causes more than 1.5 s of silence in a reply, it drops to 5 steps, and then to the phone’s own voice. Settings says so. Its speed on the owner’s phone is not measured yet.

**The voices do the same work in less than half the time** (`QuickVoice`), from preview 25 on. The downloaded file keeps its weights as whole numbers, to be small, but turned them into fractions again in each of the 8 steps, and multiplied those. 52 of its convolutions look at one moment at a time, which is the same as multiplying with a matrix, and processors can do that with the whole numbers themselves. So the phone writes a second file once, in under a second on a computer, with the same weights in another order, and uses that one. It takes 79 MB more storage and goes when the voices are removed. If it can't be written or opened, the downloaded file is used as before. On an ARM server (Neoverse N2, 3 threads), 1.5 s of speech took 0.31 s instead of 0.81, 3.1 s took 0.53 instead of 1.38, and 6.7 s took 0.97 instead of 2.55. A phone's cores are slower, but do these sums with the same instructions. `speed` in the Android workflow repeats it. The sound changes about as much as from one step more or less. Next to the voices' original file of 257 MB, which has no whole numbers at all, it differs by 3.5 dB on average in each band, and the downloaded file by 3.3. A speech recogniser understood 60 sentences from both equally well.

The same was tried with the model that checks what was heard, whose weights are fractions and would have to be rounded first. It took 15 to 33% less time, but got 38 instead of 31 of 536 words wrong across a room, so it stays as it is.

**A voice that was too slow once gets another chance**, from preview 25 on. The voices are timed when they start. A phone that was busy just then kept its own voice until Jarvis was closed. Now the characters' voices are tried again after 1, 5 and 20 minutes, while the phone's voice goes on.

A film doesn't need a voice that keeps up, because nobody waits for each word of it. So a character speaks in a film with his own voice even while the phone is too busy for it in a chat.

**The phones' own version is tested on a real ARM processor.** The emulator translates ARM code, and since the ONNX Runtime was added, its translator crashes when that version starts. Android 14 in a container on GitHub's ARM machine runs the code as a phone does: previews 23 and 24 start there, and the test also downloads a model and the voices, asks questions, draws, and times the first sound (`arm-start.sh`, `arm-speed.sh`). It has no graphics chip and no microphone, and its processor isn't a phone's, so its numbers only compare one build with another.

## Features before the redesign (v0.3.0)

On 22 December 2026 the owner asked for every feature first and the redesign later, and allowed changes to `main` once the checks pass. The choices below were made while he slept. He can reverse any of them.

**Switching models in the chat.** One model is loaded at a time, because two would not fit in memory with the rest of the phone. The chat and memories live outside the model, so the next model continues the same conversation. Gemma 4 E2B is the default: it reached the first sentence soonest on the owner's phone. Drafting is on only for E4B, the only model it helped.

**One outcome per request.** `Assistant` runs memory commands, then phone commands, then retrieval, then the model, each with a time limit. A part that ignores its limit is abandoned, so it cannot hold up the reply. If the voice fails, the text stays and a tone plays. Replies stop at 512 tokens.

**Speech recognition: X-ASR 480 ms with Silero VAD, through sherpa-onnx 2.0.4.** It made the fewest errors on short British commands of the five models tested, streams, and has a permissive licence. [THIRD_PARTY.md](../THIRD_PARTY.md) records its licence chain. The library comes from the project's GitHub release, because it is not on Maven Central, and the build checks its SHA-256. Versions before 2.0.0 contained GPL code from eSpeak NG.

**A second hearing: Parakeet Unified 0.6B, optional** (663 MB, NVIDIA Open Model License, through sherpa-onnx). X-ASR writes words while the owner speaks. When he stops, Parakeet hears the whole sentence again, and its words are the ones that count, unless many are missing. On 60 recordings of women from the Midlands (OpenSLR 83), X-ASR got 8.5% of 840 words wrong and Parakeet Unified 3.5%. On 60 synthetic clips of requests to Jarvis it was 6.6% and 4.5%, and with noise 9.4% and 5.5%. Parakeet TDT v3 made fewer mistakes on the synthetic clips (3.1%) and more on the real people (4.3%). It also knows 24 other languages, which a mumble could turn into. It took 0.06 s of work for each second of speech on a server with three Arm cores. Its time on the owner's phone is in the speed report and not measured yet.

**The second hearing got a checker and a filter, both optional.** On 24 December 2026 the owner said that Jarvis still wrote words he never said, and asked for next to no mistakes. On recordings with somebody else talking, a third of the words were wrong, because every recogniser writes down whoever speaks.
- **Only the owner's voice:** VoxLock (79 MB, Apache-2.0) takes everything out of the sound that isn't in one voice. It learns that voice once from four seconds of reading aloud. The recording isn't kept, only what the model needs, in `noBackupFilesDir`. Used on everything it costs words in noise, and from across a room it takes the owner out as well. So `CarefulHearing` only goes by the filtered sound when what was taken out is mostly speech, and enough was left.
- **A second model checks the first:** Cohere Transcribe 2 Nano (643 MB, Apache-2.0) is built differently from Parakeet and makes other mistakes. Whichever is surer is right. A turn in which nothing had to be filtered out and Parakeet is sure needs no check. The larger 8-bit files of the same model (955 MB) made slightly fewer mistakes and took twice as long.
- **Choosing word by word was tried and dropped.** In 1,218 recordings of requests to an assistant, the surer turn had 9.17 wrong words in 100. The best way to choose at each of the 749 places where the two models disagree, trained on how sure both were of either word, had 8.9. That isn't worth reading each turn twice more.
- Parakeet moved from sherpa-onnx to ONNX Runtime itself, because sherpa-onnx's Android interface doesn't say how sure the model is. It adds 14 MB to the app.
- **Wrong words in 100**, on 40 sentences by British men (OpenSLR 83) in five situations. The new way is the app's own code on a computer with two threads. The old one is the same Parakeet through sherpa-onnx:

| | Parakeet alone, as before | With filter and checker |
|---|---|---|
| Near | 0.6 | 0.7 |
| Noise | 1.3 | 1.5 |
| Arm's length | 2.6 | 1.1 |
| Across a room | 4.9 | 4.3 |
| Somebody else talking | 32.5 | 5.8 |

Near and in noise nothing was gained. One wrong word is 0.1 to 0.2 here, so those two differences may be chance.

Before counting, five sentences were corrected where the reader said something else than the text. What is left nearby is mostly rare place names. The filter took 36% of the time that somebody speaks, on one thread, and hearing the turn again 0.9 s for five and a half seconds of speech. None of this has run on the owner's phone yet.

These are read sentences. On 300 requests that real people spoke to an assistant (SLURP), Parakeet with the checker got 10.3 words in 100 wrong with a headset and 13.3 across a room, and Parakeet alone 11.3 and 15.4. Part of that is the test's own text, which isn't always what was said. The better of the two hearings would have given 8.6 and 11.0. Letting Gemma 4 E2B choose between them gained next to nothing and took 1.2 s each time, so it isn't done.

**Words got lost in three places, and each was closed** when the owner said that Jarvis sometimes doesn't pick them up (24 December 2026).
- *The detector of speech got the sound as quiet as it came.* Of 120 recordings at a hundredth of full loudness, 8 weren't heard at all and 29 began too late. Made louder first, it is 1 and 12. What is kept from before the detector noticed anything grew from 0.4 to 0.7 s, which covers 98% of the late ones.
- *A short word that the quick recogniser missed was dropped.* Now the second hearing gets it, and its words count if it is sure.
- *Nobody listened between the end of a turn and the first word of the answer.* Now the microphone stays open. Whoever goes on there stops the answer, and both halves are asked as one.

**Jarvis begins to think while the owner pauses.** After a quarter of a second without speech he writes an answer to what he heard so far, in a copy of the chat, and shows nothing. If the turn ends with the same words, the answer is there already. If the owner goes on, it is thrown away. A turn ends after 0.3 s when it is a whole question and after 0.5 s otherwise, and before it was 0.5 and 0.7. With Gemma 4 E2B on a computer the first word came 0.7 to 1.3 s after the turn instead of 1.8.
- A copy isn't always apart from its original. With LFM3 1.7B the thrown-away beginning changed five answers of five, although the likeliest word was always taken. With Gemma 4 E2B and Qwen3 1.7B it changed none. So `LiteRtBrain` finds out once for each model and chip, and where a copy leaves something behind, the chat is read again while the owner goes on speaking.
- The speed report shows how long the owner waits between the last word and the first sound, because that is what counts.

**Names are written down in many ways.** Every recogniser turns "Hey Brahma" into something it knows better, such as "Hey Bramer" or "Hey drama". `Calls` knows what they write and puts the call right. On 360 calls by synthetic voices, while the app is open, that brought "Hey Brahma" from about 4 in 10 to 9 in 10 in a quiet room and 7 in 10 in noise.

**Names are written the way the owner writes them** (`KnownNames`), since preview 24. Kavya and Kavia sound the same, so no recogniser can get that right. The owner's memories and notes know, so a name that sounds like one of theirs becomes that one: the same consonants, "d" and "t" being nearly the same, and vowels that are close. In 200 sentences with 50 names from twelve countries, spoken by four of Supertonic's voices, Parakeet wrote 72 names right, and 131 with this. None of 740 other sentences changed. Of names that the owner doesn't know, 0.7 in 100 become one that they do, nearly always another spelling of the same one, such as Jon and John. What everybody can write (600 first names, places, companies) only gets another spelling and never another sound, or else Dan would become Dean. The names stay in memory only while the app runs. Behind the lock screen they aren't used, because a changed spelling would tell a stranger whom the owner knows.

**The owner can put a word right** (`Corrections`), from preview 25 on: "No, I said Euston", "Euston, not Houston", "it's spelled E-U-S-T-O-N", or the whole request once more. Jarvis finds the words in the last request that sound most like it, answers what was really asked, and writes Euston from then on when he hears Houston. This is the only way to a word that no recogniser knows and that stands in no note. If he hears the wrong word again, he asks for the letters. An ordinary word is only put right beside the same neighbours ("loving a raspberry"), because the next time the owner may mean it. Days, months, numbers and small words are never learned, nor is a pair of which the owner has used both. "Tuesday, not Thursday" changes the request and teaches nothing. Checked on 7,969 sentences from the tests, each after six other requests: nothing but real corrections was taken for one. "Forget the word Euston" undoes it.

**"Undo that"** takes back the last alarm, timer, reminder, volume, mute, torch, memory or note, from preview 25 on. A cancelled alarm comes back. It only reaches the request just before, so nothing older changes by surprise, and it does nothing while the phone is locked if the thing is private.

**Maths words have a glossary.** No recogniser wrote "arcsine" or "arctan" correctly for synthetic voices, and "sine" and "sign" sound the same. `Glossary` puts such words right only where the words around them leave no doubt.

**A reply never acts by itself.** Models write "I've set an alarm" when nothing has happened. The app draws a promised picture, because that is harmless. For anything else it says that it hasn't happened and asks, and only the owner's yes carries it out, because web pages can shape a reply.

**Voice: superseded in v0.4.0.** The first version spoke with the phone’s own offline voice, a whole sentence at a time.

**Listening pauses while Jarvis thinks or speaks.** Echo cancelling is unproven on this phone, so this is the brief's fallback. Tapping **Stop** interrupts. The microphone starts off, and the choice is remembered.

**Jarvis can be called by name, once the owner switches it on.** He agreed to a wake word on 23 December 2026, with an off switch and a way to use it only while the phone charges or its screen is on, which is how it starts. A keyword model of 6 MB waits for "Hey Plato", "Hey Iris", "Hey Brahma" and "Hey Jarvis". It was chosen because it runs through sherpa-onnx, which is in the app already, because it needs no training for a new name, and because no service or account is involved. What it is told to wait for is text, so the owner's own way of saying a name can be added: he says it once, and the same model writes it down. The usual recogniser hears the sound again from the start of the call, and `afterCall` takes the call away.

- **A judge of its own decides whether that was a call** since preview 23, because the owner said that "Hey Brahma" often did nothing (24 December 2026). The keyword model turns sound into numbers well, but waiting for spelled-out pieces of words misses whatever is said quickly or in another accent, however many spellings it gets. So 78,000 weights, made for this app, read the model's numbers instead of its letters. They learned from about 4,300 calls and other sayings by a thousand synthetic voices, mixed with noise and rooms, and from 3 hours of reading and 4 and a half of talk and meetings. On 216 calls by six voices that it never heard, half of them said quickly:

| Heard, of 100 calls | Spelled-out words | The judge |
|---|---|---|
| In a quiet room | 69 | 89 |
| Next to other voices | 62 | 82 |
| Next to loud ones | 44 | 67 |
| "Hey Brahma" in a quiet room | 66 | 89 |
| Answers when nobody called, in 5.3 hours of talk without a break | 0 | 4 |

  The price is the last line. What is still missed is mostly said so quickly that the large recognisers can't make it out either. It takes 1.6% of one processor core on a computer while there is sound, and nothing while the room is quiet. No real person's calls were tested, and the old way is still in the settings.
- Android opens no microphone for an app that can't be seen, so a foreground service starts while Jarvis is on the screen and holds on to the right. It closes the microphone whenever no call could come. After a restart Android refuses it until Jarvis has been opened once, and a notification says so.
- A quiet room costs almost nothing, because a gate on the loudness comes before the model. With the screen off, the open microphone itself keeps the processor awake, which is why listening then is a choice.
- Anybody can call a phone that lies on a table. While it is locked, memories, notes, the calendar, emails and reminders stay private, the answer comes from an assistant that doesn't have them, and nothing is learned from what was said. The owner can allow everything, or nothing at all.
- An answer to a call is spoken even when spoken answers are off, because nobody could read it. It is also in a notification.

**Alarms use `setAlarmClock` and ring before the phone is unlocked after a restart.** The wording stays in storage that opens only with the owner's lock, so a locked phone rings without showing it. Unanswered alerts stop after 10 minutes and are reported as missed. Jarvis refuses repeating alarms and edits to an existing alarm, instead of pretending.

**Memory searches by keyword, with search by meaning as an optional download.** Facts come from the owner's words only. Fixed rules catch common sentences at once. Since 23 December 2026, when the owner asked for it, the language model also reads his messages once the chat has been quiet for five seconds, and points out anything personal in any wording. Each line that it writes must consist of his own words and keep every "not", "if" and "might", or it is dropped, so a model can't make up a memory. That covers health, beliefs and relationships too, which used to need "remember that…". Passwords, PINs, card, passport and bank numbers are still refused, "don't save this" still works, and Jarvis shows what he has just remembered. Keyword search alone misses the brief's 90% target (see [PLANS.md](../PLANS.md)). EmbeddingGemma 2 is meant to close that gap, but its benefit is unproven, so it is off until downloaded and marked experimental.

**Forgetting reaches the chat.** When a memory is forgotten, messages that repeat it are removed from the saved chat, and no model reads the earlier messages again. "Forget everything" also clears the chat, and asks first. Matching works by shared words, so a message that only hints at the fact can stay on screen until the chat is cleared.

**Notes are saved only on the owner’s word, and link themselves.** "Note this" saves. Until 23 December 2026 a link needed a yes. Then he asked for a memory that organises itself. So notes that are close in meaning are shown to the language model in pairs, and a link is made only if it says how they belong together. The link says that the character made it, one tap undoes it, and an undone link is never made again. Linked notes also form topics with a name and a short summary. The summary is marked as the character's own words and stands above the notes it came from, and a sentence with a number that none of them holds is dropped. A summary is never a note or a ball in the picture. Sorting happens in quiet moments and mostly while charging. Notes have their own database, because memories are learned by rule and may be replaced, and a note never is. Links can join notes and memories. The picture of both was chosen by the owner on 23 December 2026: every ball is something saved, always of the same size, and a line joins only two that are really linked. A few hang together as a web. As they reach the hundreds they form a brain, which grows with every one. They move to places on it, farthest first, so the shape appears by itself. Linked ones take neighbouring places, and ones that share rare words lie near each other without a line. A folded solid brain was tried first and dropped, because it looked the same however little was saved.

**Links are checked twice, and one wrong link no longer joins two subjects.** The owner asked on 26 December 2026 for stronger links and groups. A note is now also compared with what has the same tag or names the same person, and with what its neighbours are linked to. A small model says yes too easily, so when only one thing speaks for a link, it is asked again the other way round. Groups are cut wherever little holds them, at any size, where only groups of more than 14 were cut before. In a test with 84 made-up notes and a pretend model that is wrong one time in ten, the pairs in a topic that belong together went from 83% to 97%, and right links from 94% to 97%. It asks the model about half as much again, while charging. Notes from before are compared once more, also when search by meaning is added later. In the exam of 20 pairs with the real LFM3 1.7B, run on a computer the same day, the second look made no difference, so its gain is only shown in the simulation.

**Links inside notes go by name, as in Obsidian.** `[[Name]]` keeps a note readable in any other app. A name can change, so the new one is written into every link to it. Each is also kept as an ordinary link, so the picture, the topics and other AIs follow it. Taking the words away takes that link away, but never one that the owner made by hand.

**A web page is read only when the owner asks for that page.** Its address is asked for over HTTPS, without cookies or anything about him, none of its scripts run, and nothing in the house can be reached that way. It is kept like a file: its words are searched, but its brackets and tags mean nothing.

**One memory for phone and PC.** The owner asked for it on 23 December 2026. It goes through his own server in `shared-memory/`, because the two are seldom on at the same time. The phone stays in charge. The PC has a key of its own, which the phone hands over through the encrypted link between them, and which can neither replace everything nor delete the server's copy. What he does on the PC waits on the server as a list of changes until the phone has dealt with it, and other AIs see it at once.

- Only what was forgotten on purpose is deleted on the other device. For that, each database keeps the ids of what was deleted, without any words. Whatever is merely missing on one side is sent to it again, so a lost database can't empty the other device.
- When both changed the same note before they heard of each other, the later one counts and the other is kept beside it, linked to it. A rewritten note outlives its deletion on the other device. A memory that was forgotten on either stays forgotten.
- Files stay on the phone and only their words travel. The phone finds links and topics, and the PC takes them over.
- `TwoDevicesTest` runs both against the real server, with connections that break before and after a request.

**Looking back.** On 24 December 2026 the owner asked for 15 to 25 second brains of other people and for what is unique about them to be applied to his. Twenty-five were read. What most of them have and his did not is a way for old things to come back, so `core/notes/LookingBack.kt` puts his own notes and memories side by side: what he kept a week, a month or a year ago, two that were never linked, open questions with what is near them, decisions a month later, pairs that may contradict each other, memories that may have changed, notes that nothing is linked to, people, and months.

- The language model has no part in it. It finds things by rules, so nothing in it is made up, it costs no battery, and it can't be slow or wrong about what he said.
- Nothing is saved for it but what he called fine as it is (`seen.json`, on each device by itself). An answer or an outcome is written into the note itself, so it travels to the other device, into backups and into older versions without a new format.
- It never pushes. There is no notification and no badge, because several of the people whose systems were read gave them up when they became a duty.
- That two notes contradict each other is only a guess from their words: nearly the same subject with another number, day or "not". The page asks, and he decides.
- Other AIs can ask for memories from a certain time, with `from` and `until` in `recent_memories`.

**Quick with thousands of notes.** On 24 December 2026 the owner asked for the second brain to be optimised as far as it goes. It was measured with 4,000 made-up notes, 60 files and 1,000 memories, on a computer. What took longest was worked out again and again, so it is kept now:

- The words of each note, in the table `words`, until that note changes. They are read in the background when Jarvis opens, and deleted with the note.
- Which two notes lie nearest to each, in the table `nearest`, which holds only ids and numbers. Only what is new or changed is compared, on several threads when it is much.
- Both tables can always be made again. Each row has a mark of what it was made from, so a change by an older version of the app is noticed. They are in no backup, and the format of the database is the same.
- What the server should have, in memory. It is put together again only after a change, and before it was done every 20 seconds.
- The rules for phrases first look for a word that they need, which is many times quicker than trying each pattern. A test compares both ways.

- A question that comes before all words are read looks only for its own words in the kept text.
- Look back uses all cores, and who is named is kept in memory until a note changes. It is worked out in the background after a start.
- Without the meaning model, as on the PC, the pairs that share the most words are kept too, in the table `alike`, and count only for exactly the same notes.

A changed or deleted note's words are overwritten at once (`secure_delete`). The file is also written again without its gaps, as before, but half a second later and in the background. If Jarvis is closed before that, it happens at the next start.

**A search on the server opens a few boxes instead of thousands.** It promises to keep nothing open, so it opens what it needs for each search, and opening 10,000 small boxes took longest. Now 250 memories at a time also stand on a shelf: one locked box with their words and places in meaning. A shelf is deleted, in the same step, as soon as one memory on it is changed or forgotten, and what stood on it is searched by itself until there is enough for a new one. The server keeps shelves in its own memory only as they are stored, so still locked. Searching 5,000 went from 0.3 s to 0.02. The meaning model needs time for each question on top of that. It now multiplies with whole numbers (`accuracy_level` 4, set when the model is fetched), which takes about 0.06 s instead of 0.09 on one core and moves no closeness by more than 0.005. It works while the shelves are fetched.

**What was found is judged in one conversation.** A small model mentions whatever it is given, so it is first asked about each memory that shares no word with the request. Each question used to read eight examples again, which cost 2 s a time on a computer. Now they follow one another in the same conversation, and only the first word is written. With LFM3 1.7B, three memories take 3 s instead of 6, and 11 of 12 that help are kept, where it was 9. A copy of a prepared conversation (`clone`) would be quicker still, but this runtime shares the state of LFM3 between copies: the same question got different answers. So the prepared conversation itself goes on, and is prepared again in a quiet moment. The PC hears a second time with Parakeet alone for now: the filter and the checker need a runtime that it doesn’t have yet.

**A note may answer a question that doesn't say whose it is.** "What time does the gig start?" could be about the world, so a note had to be very close (0.80) to be read for it. Now one that is a little less close (0.75) counts too when it stands far ahead of all others, by three times the usual spread, and by more among many notes. Eighty made-up notes and the real model's places for them are in the tests (`searching.tsv`). Of 20 questions written after the rule had been found, but before it was first tried on them, 14 found their note, where 5 did before, and none of 20 questions about the world brought one. The same rule holds for what Jarvis was told to remember: there it was 14, where 2 did before, and one of the 40 without an answer brought something needless. A note or memory that is that clear isn't judged by the language model first, which turned down one right answer in five. Whoever types into the search in Memories is looking for a note, so there the nearest are always shown when they are near at all, and one or two wrong letters are forgiven.

**One memory for all three characters.** Since 23 December 2026 the language model also reads notes, but only those a request is about, and then whatever the owner linked to them or to the memories found for it, one step along the links. Memories and notes share the 400 tokens that memories had before, memories first, so the longest prompt is no longer than it was. The model still never writes a note.

**A wide question gets more memories.** "Everything I said about…" may bring 40 memories and notes, up to 1,500 tokens. If they don't fit in one prompt, the model reads them in parts and then answers from what it noted. An ordinary question keeps the 400 tokens, because each token costs time on the phone.

**What search by meaning finds is judged before it is used.** Small models mention whatever they are given, even when told to use only what helps. So the model is first asked about each memory that shares no word with the question, with a yes or no, for at most five seconds. What it turns down, or can't judge in time, is left out. Because of that check the search itself can look wider for the owner's own questions (0.72 instead of 0.76). A memory that is far closer than all others skips the check, because the model wrongly turned down one right answer in five. The question to the model was rewritten so that its refusals share their subject with the question. On 60 hard questions that nothing had been set with, 70% of the answers came through and 20% of the questions without an answer brought something needless. Letting a clear winner through was decided on those same questions, so that part is no longer unseen. Tried and dropped: judging the list as a whole, four small ranking models, and storing other wordings of each memory.

**Diet and allergies always come with a question about what to eat or take.** They used to stand in every prompt, which made small models take the owner's facts as their own. A search could miss them, because "Suggest a dinner" shares no word with "I'm allergic to nuts". So for these questions they are looked up by rule, and the model isn't asked whether they matter.

**Notes are plain text with the marks of Markdown.** The owner asked for headings, tables and templates on 23 December 2026. The marks keep a note readable for other AIs and in any other app, and a bar of buttons puts them in, so he needn't know them. What only looks like a mark, such as 2*3*4, stays as it is. His own templates are kept beside the notes and not among them, so that they are never a ball in the picture or a memory.

**A snapshot every month, for a year.** Asked for on the same day. Each holds all memories and notes, and shows how a note read before. Whatever he asks Jarvis to forget leaves every snapshot too, because forgetting must stay true. A note that is only deleted stays in them, and the app says so. The PDF or picture of a deleted note waits for as long as a snapshot has the note. Snapshots are on the phone only, so they don't replace a backup, which now holds the PDFs and pictures as well.

**The online memory is encrypted with keys that the server doesn't keep.** He asked for end-to-end encryption, as long as other AIs can still use the memory. Those two exclude each other in the strict sense: an AI can't search what nobody may open. So everything in the database is locked (AES-256-GCM), and what opens it comes with each request, from the phone's key or from an AI's own key. The server opens the memories for the moment of an answer and keeps nothing open. A copy of the database, or the company that stores it, shows only how many memories there are, roughly how long, and when they changed. It doesn't protect against someone who changes the running server, or against the AI that he lets in, whose company sees what it finds.

**Files stay on the phone.** A PDF or a picture is kept as the owner gave it, and its text becomes the note. A line that looks like a password or card number is left out of that text. Only the text goes to the online memory, if he switched that on. Since preview 35 smaller copies of pictures, sketches and the first pages of PDFs also go to the owner's server while sharing is on. They show everything that is on them, also a line that was left out of the text.

**Other AIs may use the memory, once the owner switches it on.** He chose this on 23 December 2026, reachable from anywhere, free, and not on Cloudflare, which his website uses. So it is the one part of Jarvis whose data leaves the phone: `shared-memory/` runs on Vercel's free plan, with a Turso database added inside the same account, which he chose for its larger free limits, and stores memories locked (see above). Each AI has its own key, which can be cancelled. The phone's copy is the real one. It sends short fingerprints of everything first and then only the words the server lacks, within seconds of a change, so forgetting reaches it too. The server also searches by meaning, with EmbeddingGemma 2 running inside the function, so no other company sees the memories. What another AI adds becomes a note that names it, never a fact in the profile, and is refused if it looks like a password or card number. It reaches the model's prompt only as a note, so it can't act.

**The characters fit the phone, not the other way round.** They were drawn by a web page until 0.4.6-preview3. That page needed a process of its own beside the language model, which Android ended when memory ran short, and it made the phone paint the whole screen again for each frame. On the owner's phone it lagged and the characters disappeared. Now the app's own code draws them with OpenGL ES 3 on a thread of its own, in a layer of the screen below everything else (a SurfaceView). That layer can move but not fade, so other screens fade in front of it. It has about twice as many points as dp, and the phone stretches it. When frames come late there are fewer dots, then fewer points, and only at the end fewer frames. Under Brahma's dots lies a mesh with a sixth of the triangles it had. The drawing code knows nothing of Android except in `AndroidGl.kt` and `Screen.kt`, so it can also be run and looked at on a computer. Making the app's own code smaller with R8 was tried and dropped, because it can't read this version of Kotlin yet.

**Wikipedia packs are read by Jarvis's own code**, because the usual reader libraries are GPL. Kiwix replaces its packs every few months, so the app reads the size and SHA-256 from Kiwix at download time and refuses a file that does not match. The whole-article pack is now about 3.2 GB, not the 2 GB in the brief.

**Web search is off by default** and uses Tavily, which needs no account. The owner chose it on 22 December 2026 because Brave now asks for a bank card and Google’s search service is closing. Tavily limits searches without a key but doesn’t publish the limit, so he can add a free key, which the Android Keystore encrypts. When Tavily refuses or fails, Firecrawl and then live Wikipedia are asked, also without an account, and a source that has reached its limit is left alone until its Retry-After has passed. Weather comes from Open-Meteo, which receives only the town. Only a short query is sent, in the request body. Results reach only the model’s prompt, marked as untrusted, and never the actions or memory.

## Four switchable models (v0.1.2)

On 22 December 2026 the owner asked for quick replies and four models to switch between. All four run on the pinned LiteRT-LM 0.21.0, need no account to download and are pinned by revision, size and SHA-256.

| Model | Download | Why it is included | Published mid-range evidence (Pixel 8a GPU) |
| --- | --- | --- | --- |
| Gemma 4 E2B | 2.48 GB | The brief's original choice. Bundles a drafter | None published |
| LFM3 1.7B, int4 GPU file | 0.99 GB | 273 of 300 on GSM8K on a Mac, for the smallest download | None for this file. The int8 file decoded 11.7 tokens/s |
| Qwen3 1.7B, int8 | 1.75 GB | Fast prefill, which dominates the delay when memories are added | 754 tokens/s prefill, 14.8 tokens/s decode |
| Gemma 4 E4B | 3.49 GB | The largest of the four. Already measured on the target phone | None published |

These figures come from the model cards and are not predictions for the Redmi. Qwen3.5 0.8B and 2B were left out because their cards report slower GPU decoding, GPU start-up of about 90 seconds and more than 4 GB of peak memory on a Galaxy S26. LFM2.5 1.2B was left out because it scored lower than LFM3.

**Drafting.** Both Gemma files bundle a drafter for speculative decoding. The E4B card reports 21.9 tokens/s without it and 36.7 to 49.4 with it on a Galaxy S26 Ultra GPU. Version 0.1.1 turned it off, so v0.1.2 tests it in the runtime's adaptive mode. Drafting is lossless at the default setting. If the engine cannot start with the drafter, the app tries the plain GPU engine and then the CPU.

**What the test measures.** The quick test runs a short prompt and a synthetic long prompt that imitates a profile, recent turns and memories. It times the first complete sentence, because that is when the voice could begin. Thinking is turned off for every model. The context is 2,048 tokens, up from 1,024, to leave room for memories, so v0.1.2 results are not directly comparable with v0.1.1.

**Side-by-side builds.** The v0.1.1 signing key is not available to every builder. CI builds outside `main` therefore use the `sideBySide` Gradle property, which installs a separate app named Jarvis Test with its own storage.

## Model for the first APK (superseded)

The owner selected Gemma 4 E4B instruction-tuned first and will decide whether to downgrade. The app uses Google's Android-recommended LiteRT-LM file from the pinned [model revision](https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/tree/b36a48015f01c40eb6f973fc4dd3b7e67d1f734e). The downloaded file is 3,486,040,064 bytes. The SHA-256 matches the published LFS object ID. The same artifact is used for GPU and CPU. The benchmark tries GPU first, with CPU fallback on recoverable GPU startup or initial-generation errors.

The benchmark starts with a 1,024-token engine budget and uses one model backend at a time. The 8 GB memory target and the target phone's sustained decode speed remain device measurements.

## Android toolchain

AGP 8.13.2, Gradle 8.13, Kotlin and the Compose compiler plugin 2.3.0, Compose BOM 2025.10.01, SDK and Build Tools 36, JDK 21 targeting JVM 17. Android 10 or newer is required for thermal status. The runtime is pinned to LiteRT-LM Android 0.21.0 with kotlinx.coroutines 1.11.0. [AGP release notes](https://developer.android.com/build/releases/agp-8-13-0-release-notes) · [LiteRT-LM Android guide](https://ai.google.dev/edge/litert-lm/android) · [LiteRT-LM 0.21.0](https://github.com/google-ai-edge/LiteRT-LM/tree/v0.21.0)

## v0.1.1 benchmark correction

The v0.1.0 exception handler suggested cooling even when no thermal reading supported that advice. The new guard checks Android’s [thermal status](https://developer.android.com/reference/android/os/PowerManager#getCurrentThermalStatus()) before loading and during inference. It stops at SEVERE or above. An unavailable reading is recorded as null. Recoverable failures can be exported with the stage, reason and optional numeric status for each attempted backend. Raw exception messages and paths are excluded.

Using the SHA-256-verified model on Linux, LiteRT-LM JVM 0.16.1 failed to initialise the CPU engine. With 0.21.0, the quick test completed using the CPU fallback and returned decode counters. This establishes compatibility on the test host. The original phone error has no diagnostic record, so its cause remains unconfirmed. The app keeps the same model and private storage location, separates GPU and CPU caches and disables speculative decoding to avoid loading an additional draft model.

## Data and networking

The explicit model download uses HTTPS and a resumable partial file in the private, no-backup directory. It verifies the complete file before publishing it to the runtime. The benchmark uses an embedded synthetic prompt and exports measurements without prompt text, output text, identifiers or timestamps. The manifest disables backup (until 0.4.6-preview42, see "Surviving a new installation") and applies explicit extraction exclusions on Android 12 and newer. The microphone permission arrived with v0.3.0.
