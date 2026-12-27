# Jarvis for PC 0.5.14

Jarvis for a Windows PC, 10 or later. He thinks with a language model on the PC, and lets your phone think with it too when you connect the two.

- **Much better images, made on your PC.** Open Images and download FLUX 3 Image Klein (7.7 GB). Then say "Make me an image of a lighthouse in a storm", and "make it night". It is one of the best models that fit on a graphics card with 8 GB, and can also write words in an image. You see the image while it takes shape. "Best" gives 1024 x 1024 points, "Quicker" 768 x 768 in half the steps. Save puts an image into your Pictures folder, and Copy onto the clipboard.
- **Your phone gets its images from here too** while it is connected, with a phone app newer than preview 44. When the PC is off, the phone makes them by itself as before.
- **Images need a graphics card with Vulkan**, which is nearly every one with a current driver. If the language model is on the card too, it leaves while an image is made and loads again after it, so the next answer takes a little longer.
- **He is called Saraswati** in the app now, and is one ball of dots in a web of nerves. Iris, Plato and Brahma are his voices.
- **He always appears.** Once in a while the window opened without him, because the part that draws him started a moment too early.
- **Debates are spoken**, since 0.5.13. Ask "Let Plato and Brahma argue about tea or coffee". Before, you could only read them.
- **His voice is made more than twice as fast**, since 0.5.12, and he starts to speak sooner. That leaves more of the processor for thinking. The first time, Jarvis writes a second copy of the voices (79 MB), tries both on your PC and keeps the faster one.
- **English stays English.** A sum with two "plus" in it was read aloud in French.
- **He learns your names.** Say or type "No, I said Euston" and he writes it that way from then on. He also writes the names from your own notes the way you do.
- **Teach him how a word sounds:** "You said Saoirse wrong", and pick the right one by ear. "Undo that" takes back a memory or a note.
- **An almost instant memory**, since 0.5.11. What takes long is worked out once and kept on the PC, also when you close Jarvis. The numbers below are from a test computer with 5,000 made-up notes and memories. The first start after an older version still has to do the work once, in the background.
- **A shorter wait before an answer.** Jarvis asks the language model which of the memories that he found would help. For three memories that takes half as long now.
- **Search forgives** a wrong, missing or swapped letter, since 0.5.9. The notes for 0.5.9 and 0.5.10 also said that Jarvis finds notes by what they mean here. That was wrong: only the phone and the online memory can, and the PC searches by words.
- **Look back**, since 0.5.8, a page under Memories. It brings back what you kept a week, a month or a year ago, puts two notes beside each other that you never linked, and shows your open questions with what may help. After a month it asks how a decision turned out. It also asks about notes that may contradict each other, and lists everything by person and by month.
- **Ask for it in the chat too:** "look back", "surprise me with two notes", "what are my open questions?", "what did I note last week?", "how has my thinking about university changed?", "brief me on Priya", "my decision about the bike turned out great".
- **Memories can be searched, written and changed here**, not only read and deleted.
- **Names without a stutter**, since 0.5.7. Brahma, Nietzsche, Dharma and about 180 other names and foreign words are said whole and once. Before, a piece of the English word could stay next to the real one, or the start of the name could be missing.
- **Brahma's name is ready** before he first needs it, so "I'm Brahma" doesn't keep you waiting.
- **He speaks and listens**, since 0.5.6. Open Voice, download the voices (145 MB) and his hearing (171 MB), then click "Talk" in the chat and just speak. If you have them already, there is nothing new to download.

Everything happens on your PC, and no sound is kept. The microphone is off at every start, while he answers, and while the window is minimised. To interrupt him, click Stop.

| Seconds | 0.5.8 | Since 0.5.11 |
|---|---|---|
| Opening Memories the first time | 10.7 | 0.02 |
| First question about your notes | 1.8 | 0.05 |
| Look back | 1.6 | 0.04 to 0.1 |

**To install**, download the `.exe` below and open it. It goes over an older version and keeps your models, chats and memories if that version was 0.5.2 or later. Windows may say "Windows protected your PC", because Jarvis isn't signed.

The faster voices were timed on a Linux computer, and also work on an imitation of a processor from 2012. The faster memory, search and Look back were tested with made-up notes. The names were checked by a speech recogniser, not by a person, so say so if one still sounds wrong. GitHub's Windows machine made the three voices, understood what they said, and installed, opened, removed and scanned this file with Microsoft Defender before it was published. Not tested there: a real loudspeaker, microphone or human voice, a real graphics card, and a real phone with a real PC. **So the speed of images on a real card is not known.** GitHub's machine made one tiny image on its processor, and the same program started on an imitation of a processor from 2012. FLUX 3 Image Klein is free for private use and for businesses with less than US$5 million a year. By downloading it you accept its licence, which the page Images names.

[What Jarvis is made of](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/blob/pc-v0.5.14/THIRD_PARTY.md)
