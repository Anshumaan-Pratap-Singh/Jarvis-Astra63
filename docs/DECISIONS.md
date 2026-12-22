# Decisions

## Model for the first APK

The owner selected Gemma 4 E4B instruction-tuned first and will decide whether to downgrade. The app uses Google's Android-recommended LiteRT-LM file from the pinned [model revision](https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/tree/b36a48015f01c40eb6f973fc4dd3b7e67d1f734e). The downloaded file is 3,486,040,064 bytes. The SHA-256 matches the published LFS object ID. The same artifact is used for GPU and CPU. The benchmark tries GPU first, with CPU fallback on recoverable GPU startup or initial-generation errors.

The benchmark starts with a 1,024-token engine budget and uses one model backend at a time. The 8 GB memory target and the target phone's sustained decode speed remain device measurements.

## Android toolchain

AGP 8.13.2, Gradle 8.13, Kotlin and the Compose compiler plugin 2.3.0, Compose BOM 2025.10.01, SDK and Build Tools 36, JDK 21 targeting JVM 17. Android 10 or newer is required for thermal status. The runtime is pinned to LiteRT-LM Android 0.21.0 with kotlinx.coroutines 1.11.0. [AGP release notes](https://developer.android.com/build/releases/agp-8-13-0-release-notes) · [LiteRT-LM Android guide](https://ai.google.dev/edge/litert-lm/android) · [LiteRT-LM 0.21.0](https://github.com/google-ai-edge/LiteRT-LM/tree/v0.21.0)

## v0.1.1 benchmark correction

The v0.1.0 exception handler suggested cooling even when no thermal reading supported that advice. The new guard checks Android’s [thermal status](https://developer.android.com/reference/android/os/PowerManager#getCurrentThermalStatus()) before loading and during inference. It stops at SEVERE or above. An unavailable reading is recorded as null. Recoverable failures can be exported with the stage, reason and optional numeric status for each attempted backend. Raw exception messages and paths are excluded.

Using the SHA-256-verified model on Linux, LiteRT-LM JVM 0.16.1 failed to initialise the CPU engine. With 0.21.0, the quick test completed using the CPU fallback and returned decode counters. This establishes compatibility on the test host. The original phone error has no diagnostic record, so its cause remains unconfirmed. The app keeps the same model and private storage location, separates GPU and CPU caches and disables speculative decoding to avoid loading an additional draft model.

## Data and networking

The explicit model download uses HTTPS and a resumable partial file in the private, no-backup directory. It verifies the complete file before publishing it to the runtime. The benchmark uses an embedded synthetic prompt and exports measurements without prompt text, output text, identifiers or timestamps. The manifest disables backup and applies explicit extraction exclusions on Android 12 and newer. The Step 1 build has no microphone permission.
