# Jarvis

Jarvis is an Android project for a private, offline voice assistant. The current builds download local language models and measure them on the phone. Voice, conversation memory, phone actions and web search are later milestones.

## Install the diagnostic APK

[Download Jarvis v0.1.1 for Android](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/releases/download/v0.1.1/Jarvis-Astra63-debug.apk) · [Release notes and checksum](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/releases/tag/v0.1.1)

Use an arm64 Android 10 or newer phone. Open the debug APK on the phone and allow installation from the app you opened it with if Android asks. Installation has no account setup. The APK is a development build signed with a debug certificate, so an APK signed with a different key cannot update it in place.

Already installed v0.1.0? Open the new APK and select **Update**. Keep the app installed and leave its data intact to reuse the verified 3.49 GB E4B download.

## Compare models with Jarvis Test (v0.1.2)

Jarvis Test is a separate app, so an installed Jarvis and its model stay untouched. It needs about 9 GB of free space for all four models: Gemma 4 E2B, LFM3 1.7B, Qwen3 1.7B and Gemma 4 E4B.

1. On Wi-Fi, tap **Download all missing**, or pick one model and download it. Keep Jarvis Test on screen. Downloads can be paused and resumed.
2. Turn on aeroplane mode, close other apps and tap **Compare downloaded models**. The first load of each model can take a few minutes.
3. Read the sample replies, then tap **Save benchmark JSON** and share the file. If the app closes, test one model at a time and report which one closed it.

**First sentence** is the delay before a voice could start speaking. The JSON holds measurements only, without prompts or replies.

## Benchmark the Redmi with v0.1.1

1. If Jarvis shows **Installed on this phone**, skip to step 2. Otherwise, download Gemma 4 E4B (3.49 GB) over Wi-Fi. If the connection drops, open Jarvis again and tap **Resume download**. Wait until the checksum check finishes.
2. Enable aeroplane mode and turn Wi-Fi off. Tap **Run quick test**. Tap **Save benchmark JSON** even if the test reports an error. If it fails, share this report and skip the longer test.
3. For the longer test, start with a cool phone, unplug it and close other apps. Keep Jarvis visible and run the **15-minute test**. Save that JSON separately. The test repeats a fixed request and stops early if Android reports severe heat.
4. Send both JSON files and mention whether either run showed an error, paused, or closed the app. If Android killed Jarvis, report that even if there is no JSON.

The report uses a fixed synthetic prompt and runtime counters. It records backend, load time, prefill and decode rates where available, time to first token, sampled process memory and Android thermal status. Version 0.1.1 only advises cooling when Android reports severe thermal stress or above (level 3–6). A failed run records the stage and a predefined reason where available. Speech metrics remain unavailable until the voice loop is implemented. The sustained test measures repeated generation with fresh contexts. A real 15-minute conversation is a separate check for the voice milestone.

## Build

Install JDK 21 and Android SDK Platform 36 with Build Tools 36.0.0, and run the checks below.

```sh
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The installable debug package is `app/build/outputs/apk/debug/app-debug.apk`.

## Privacy

The first build connects to Hugging Face when you request a model download. The benchmark runs on the phone and has no analytics. Model files are kept in private storage, and Android backup is disabled. Export creates a benchmark report only at the location you choose.

See [the brief](docs/SPEC.md), [technical decisions](docs/DECISIONS.md), [licences](THIRD_PARTY.md) and [delivery status](PLANS.md).
