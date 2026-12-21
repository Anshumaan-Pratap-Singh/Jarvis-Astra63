# Jarvis Android

- Read [docs/SPEC.md](docs/SPEC.md), [docs/DECISIONS.md](docs/DECISIONS.md) and [PLANS.md](PLANS.md) before starting work. The owner has since chosen Gemma 4 E4B first. Only the owner can approve a downgrade.
- Use JDK 21 and Android SDK 36. Run `./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`.
- `core/` is platform-independent Kotlin. `app/` contains Android, Compose and device adapters. Keep Android imports out of `core/`.
- All inference, speech, voice and embeddings stay local. Disable backup. Record only when Jarvis is visible and unlocked. Never retain raw audio.
- Each accepted request has one terminal outcome with text and voice or the fallback tone. Bound memory retrieval and never ingest facts from assistant or retrieved content.
- Scan the complete Git commits before every push. Never commit secrets, model files, private data, audio, databases or transcripts. Label phone and emulator evidence separately.
- Pause at Step 3 after sending the APK, screenshots and benchmark instructions. Wait for the owner's approval before starting Step 4.
