# Jarvis delivery plan

The owner requested Gemma 4 E4B first. After measuring it, the owner asked for four switchable models and quicker replies. The default is still to be chosen from the comparison below. The public [brief](docs/SPEC.md) omits the owner's personal background. The original is preserved privately.

1. **Foundation — diagnostic APK built.** The Android CI workflow runs JVM tests, lint and packaging. The [v0.1.1 pre-release](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/releases/tag/v0.1.1) contains the signed debug APK and checksum for the resumable E4B download and benchmark screen. The owner has measured E4B on the target phone. Version 0.1.2, on the `model-comparison` branch, adds the four-model picker and the comparison test. Its device measurements are pending.
2. **Voice loop — pending.** Add local detection, transcription and speech. Implement the request state machine before wiring microphone and typing. Force stage failures and timeouts in tests.
3. **Main design — pending.** Build the audio-driven states, mute and interruption controls. Check light and dark themes, large text, TalkBack and reduced motion. Send the APK, real screenshots and benchmark steps, then wait for approval.
4. **Memory and Wikipedia — approval required after Step 3.** Add bounded retrieval, deletion and edits. Measure on 10,000 synthetic memories and at least 100 questions. Implement the removable, licensed offline pack.
5. **Actions and web — approval required after Step 3.** Test deterministic command phrasings, persistent scheduling and phone controls. Isolate Brave results from actions and memory writes.
6. **Release — approval required after Step 3.** Check real-phone reliability, licence compatibility and accessibility. Update installation and privacy docs, publish the APK and write the desktop plan.

## Current verification

- Gradle built the arm64-v8a APK. All ten JVM tests passed (four download tests and six benchmark-report tests). Android lint reported no errors for v0.1.1. Android SDK tools verified the APK signature and ZIP alignment.
- After a report of repeated cooling advice in v0.1.0, v0.1.1 ties the warning to Android thermal status and adds exportable failure reports. The model download and application ID are unchanged.
- **Linux JVM** — verified the full E4B file against its SHA-256. Tested the quick benchmark with simulated Android services. LiteRT-LM 0.16.1 failed at CPU startup. With 0.21.0 the CPU fallback generated output and recorded decode counters. This provides no phone performance estimate.
- **Emulator — v0.1.2 launch and picker tested.** On an Android 14 x86_64 emulator in GitHub Actions, the Jarvis Test build launched, switched model, started a real download, paused it, kept the partial file across a restart in dark mode, and deleted it. No model was loaded, so this gives no evidence about speed, memory or the GPU.
- **Real phone: v0.1.2 not tested.** Speech metrics become measurable in Step 2.

## Real-phone results: Gemma 4 E4B, v0.1.1

The owner ran both tests on the Redmi on 22 December 2026 and supplied the JSON. The prompt was 26 tokens, each reply was 96 tokens, the context was 1,024 tokens and drafting was off.

| Measurement | Quick test (1 run) | 15-minute test (51 runs) |
| --- | --- | --- |
| Backend | GPU | GPU, no errors |
| Median decode | 5.18 tokens/s | 5.74 tokens/s |
| Median first token | 1.83 s | 1.21 s |
| Load time | 35.5 s | 15.1 s |
| Peak sampled process memory | 4.03 GiB | 3.98 GiB |
| Peak Android thermal status | 0 (none) | 0 (none) |
| Decode slowdown | – | None (−1.0%) |

E4B is stable but misses the brief's 7 tokens/s. These runs do not show the delay with a realistic prompt that carries a profile, recent turns and memories, so v0.1.2 measures that directly. Aeroplane mode and a real 15-minute conversation remain unconfirmed.
