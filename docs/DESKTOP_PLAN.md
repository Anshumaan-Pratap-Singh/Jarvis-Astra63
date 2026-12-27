# Jarvis on a PC

The owner asked for it on 23 December 2026, for Windows first and the Mac after that. What works and what doesn't yet is in [TRACKER.md](../TRACKER.md).

## How it is made

`desktop/` holds the PC app. It copies the files that draw the characters, the glass, the pictures and the chat's storage out of `app/` while it is built, and puts small stand-ins from its package `droid` where they use Android. So a change to the phone's look reaches the PC with the next build. A new file that one of them needs must be added to the list in `desktop/build.gradle.kts`.

`core/link` holds what the phone and the PC say to each other, and `link/` the way between them, over iroh.

- The PC shows a code once. It holds where the PC is, its public key, and a secret that is good for ten minutes, one phone and five tries.
- After that both sides know each other by their keys. The owner can remove a phone on the PC, or forget the PC on the phone.
- The phone asks the PC's language model first and its own when the PC doesn't answer. If the way breaks in the middle of an answer, the phone's own model carries on with it.
- Photos go along with the question. Files are read on the phone, and their text goes along.
- The PC app isn't on the network at all until the owner asks for a code.

**The PC app never controls the PC.** The owner's words: "Jarvis should not gain control of my PC." It opens only what the owner hands it and what is in its own folder. A phone can ask its language model and nothing else.

## Building

`.github/workflows/pc.yml` builds the Windows installer, which only a Windows machine can do, and tries it there. LiteRT-LM for a PC needs Java 25, which the installer brings. Everything is compiled with Java 21, so both are needed: `gradle :desktop:run -Pjava25=<folder of JDK 25>`.

`Jarvis check <model id> <file> [Processor|Chip] [photo]` tries a language model without the window. Technical problems are in `problems.txt` in Jarvis's folder, `%LOCALAPPDATA%\Jarvis Data` on Windows. The app itself is in `%LOCALAPPDATA%\Jarvis`, which the installer empties before each new version. Nothing that the owner says is in it.

Everything that isn't Java (the drawing, LiteRT-LM, iroh, SQLite, the shader compiler) lies in `app/resources` of the installed app, put there by the Gradle task `libraries` and found by `Libraries.kt`. Nothing is unpacked into the temporary folder, and the Windows build fails if something is.

`Start.kt` notes whether a start got to an open window. After one that didn't, the next does without the graphics card for the window, and the one after that without the character as well. A new version tries everything again.

The drawing is built twice, `face` with AVX2 and FMA and `face_old` with AVX only. Java's own look at the processor decides. To try an old one: on Windows Intel's SDE (`sde.exe -snb -- Jarvis.exe`, the start takes about a minute and a half), on Linux `qemu-x86_64 -cpu SandyBridge java -Xint -XX:+UseSerialGC`, since that emulator doesn't get along with Java's compilers and is too slow for a language model.

## Models

The PC offers the phone's four and two larger ones (`ComputerModels`). The phone's list stays as it is.

- **Gemma 4 12B**: its makers measured about 7.3 GB on a graphics card in Windows, so 8 GB is tight. When it can't load there, the processor takes over.
- **Gemma 4 26B**: about 15 GB on a graphics card. Automatic therefore uses the processor and the PC's own memory. Its makers only describe graphics cards, but the same file answered on a processor here.

Gemma 4 E4B stays the one that is chosen by itself when several are there.

## Images

`Painting.kt` runs stable-diffusion.cpp from the folder `paint` of the app's resources, which the Gradle task `easel` fills. `Jarvis check image <folder>` makes a tiny image without a window or a graphics card. Why it is built this way is in [DECISIONS.md](DECISIONS.md), "Images on the PC".

## Left

1. Measure the six models on the owner's graphics card.
2. Listening while he speaks, and being called by name, on the PC. Speaking and listening came with 0.5.6: the phone's voices and ears through sherpa-onnx, with Java's own sound for the loudspeaker and the microphone. A PC has nothing that takes his voice out of what the microphone hears, so it is closed while he answers.
3. Wikipedia and web search on the PC.
4. A build for the Mac, tried on one.
5. Decided on 23 December 2026: the phone and the PC share one memory, see "One memory for phone and PC" in [DECISIONS.md](DECISIONS.md).
6. Sending a file to keep on the PC, if the owner wants that.
