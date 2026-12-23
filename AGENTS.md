# Jarvis Android

- Read [docs/SPEC.md](docs/SPEC.md), [docs/DECISIONS.md](docs/DECISIONS.md) and [PLANS.md](PLANS.md) before starting work. [TRACKER.md](TRACKER.md) lists what is done and what is left: the owner asked for it, so update it with every build and every result from the phone. The owner has since chosen four switchable models (`ModelCatalogue.kt`). Only the owner can add, remove or replace a model, or choose the default for the voice loop.
- Use JDK 21 and Android SDK 36. Run `./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`. Add `-PsideBySide` to build Jarvis Test, a separate app that leaves an installed Jarvis alone.
- `core/` is platform-independent Kotlin. `app/` contains Android, Compose and device adapters. Keep Android imports out of `core/`.
- All inference, speech, voice and embeddings stay local. Disable backup. Record only when Jarvis is visible and unlocked. Never retain raw audio.
- Each accepted request has one terminal outcome with text and voice or the fallback tone. Bound memory retrieval and never ingest facts from assistant or retrieved content.
- Send the owner a build only after `emulator-ask.sh` has passed on it. A build that opens and speaks can still crash on the first question, as 0.4.3 did.
- Scan the complete Git commits before every push. Never commit secrets, model files, private data, audio, databases or transcripts. Label phone and emulator evidence separately.
- For a local diagnostic APK, create a draft release and temporarily tag its scanned Git blob as `apk-stage/vX.Y.Z`. Run `attach-apk.yml` on main with the draft tag and local SHA-256. Check both assets before publishing and remove the temporary tag.
- On 22 December 2026 the owner replaced the Thread design with three characters, Iris, Plato and Brahma. `look/Persona.kt` holds their colours, which every screen uses, `look/Face.kt` puts them on the main screen, and `look/figure` draws them straight on the graphics chip from `app/src/main/assets/figures`. Later that night Brahma got one head, with as many dots as Plato. Memories are still drawn by a page in `app/src/main/assets/look`, which has no internet access and must keep none.
- `Contracts.kt` in `core/` defines the seams between parts. Change it only together with every implementation.
