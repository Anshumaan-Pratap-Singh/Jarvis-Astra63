# Jarvis

Jarvis is an Android project for a private, offline voice assistant. The first Android build sets up **Gemma 4 E4B** and measures inference on the phone. Voice, conversation memory, phone actions and web search are later milestones.

## Install the diagnostic APK

[Download Jarvis v0.1.0 for Android](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/releases/download/v0.1.0/Jarvis-Astra63-debug.apk) · [Release notes and checksum](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/releases/tag/v0.1.0)

Use an arm64 Android 10 or newer phone. Open the debug APK on the phone and allow installation from the app you opened it with if Android asks. Installation has no account setup. The APK is a development build signed with a debug certificate, so an APK signed with a different key cannot update it in place.

## Benchmark the Redmi

1. Open Jarvis on Wi-Fi and download Gemma 4 E4B (3.49 GB). If the connection drops, open Jarvis again and tap **Resume download**. Wait until the checksum check finishes.
2. Enable aeroplane mode and turn Wi-Fi off. Tap **Run quick test**. If it finishes, save the benchmark JSON.
3. Let the phone cool, unplug it and close other apps. Keep Jarvis visible and run the **15-minute test**. Save that JSON separately. The test repeats a fixed request and stops early if Android reports severe heat.
4. Send both JSON files and mention whether either run showed an error, paused, or closed the app. If Android killed Jarvis, report that even if there is no JSON.

The report uses a fixed synthetic prompt and runtime counters. It records backend, load time, prefill and decode rates where available, time to first token, sampled process memory and Android thermal status. Speech metrics remain unavailable until the voice loop is implemented. The sustained test measures repeated generation with fresh contexts. A real 15-minute conversation is a separate check for the voice milestone.

## Build

Install JDK 21 and Android SDK Platform 36 with Build Tools 36.0.0, then run:

```sh
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The installable debug package is `app/build/outputs/apk/debug/app-debug.apk`.

## Privacy

The first build connects to Hugging Face when you request a model download. The benchmark runs on the phone and has no analytics. Model files are kept in private storage, and Android backup is disabled. Export creates a benchmark report only at the location you choose.

See [the brief](docs/SPEC.md), [technical decisions](docs/DECISIONS.md), [licences](THIRD_PARTY.md) and [delivery status](PLANS.md).
