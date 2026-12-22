# Jarvis delivery plan

The owner requested Gemma 4 E4B first and will decide about downgrading. The public [brief](docs/SPEC.md) omits the owner's personal background. The original is preserved privately.

1. **Foundation — diagnostic APK built.** The Android CI workflow runs JVM tests, lint and packaging. The [v0.1.1 pre-release](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/releases/tag/v0.1.1) contains the signed debug APK and checksum for the resumable E4B download and benchmark screen. Device measurements are pending.
2. **Voice loop — pending.** Add local detection, transcription and speech. Implement the request state machine before wiring microphone and typing. Force stage failures and timeouts in tests.
3. **Main design — pending.** Build the audio-driven states, mute and interruption controls. Check light and dark themes, large text, TalkBack and reduced motion. Send the APK, real screenshots and benchmark steps, then wait for approval.
4. **Memory and Wikipedia — approval required after Step 3.** Add bounded retrieval, deletion and edits. Measure on 10,000 synthetic memories and at least 100 questions. Implement the removable, licensed offline pack.
5. **Actions and web — approval required after Step 3.** Test deterministic command phrasings, persistent scheduling and phone controls. Isolate Brave results from actions and memory writes.
6. **Release — approval required after Step 3.** Check real-phone reliability, licence compatibility and accessibility. Update installation and privacy docs, publish the APK and write the desktop plan.

## Current verification

- Gradle built the arm64-v8a APK. All ten JVM tests passed (four download tests and six benchmark-report tests). Android lint reported no errors. Android SDK tools verified the APK signature and ZIP alignment.
- After a report of repeated cooling advice in v0.1.0, v0.1.1 ties the warning to Android thermal status and adds exportable failure reports. The model download and application ID are unchanged.
- **Linux JVM** — verified the full E4B file against its SHA-256. Tested the quick benchmark with simulated Android services. LiteRT-LM 0.16.1 failed at CPU startup. With 0.21.0 the CPU fallback generated output and recorded decode counters. This provides no phone performance estimate.
- **Emulator: not tested.** The image extraction ran out of disk space and the host lacks KVM acceleration. **Real phone: v0.1.1 not tested.** Install, quick and sustained benchmark, peak memory, GPU/CPU behaviour and heat readings await the owner’s Redmi. Speech metrics become measurable in Step 2.
