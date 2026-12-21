# Decisions

## Model for the first APK

The owner selected Gemma 4 E4B instruction-tuned first and will decide whether to downgrade. The app uses Google's Android-recommended LiteRT-LM file from the pinned [model revision](https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/tree/b36a48015f01c40eb6f973fc4dd3b7e67d1f734e). The downloaded file is 3,486,040,064 bytes. The SHA-256 matches the published LFS object ID. The same artifact is used for GPU and CPU. The benchmark tries GPU first, with CPU fallback on recoverable GPU startup or initial-generation errors.

The benchmark starts with a 1,024-token engine budget and uses one model backend at a time. The 8 GB memory target and the target phone's sustained decode speed remain device measurements.

## Android toolchain

AGP 8.13.2, Gradle 8.13, Kotlin and the Compose compiler plugin 2.3.0, Compose BOM 2025.10.01, SDK and Build Tools 36, JDK 21 targeting JVM 17. Android 10 or newer is required for thermal status. LiteRT-LM Android 0.16.1 is pinned because it exposes the benchmark counters and supports the Kotlin generation in this build. [AGP release notes](https://developer.android.com/build/releases/agp-8-13-0-release-notes) · [LiteRT-LM Android guide](https://ai.google.dev/edge/litert-lm/android) · [LiteRT-LM 0.16.1](https://github.com/google-ai-edge/LiteRT-LM/tree/v0.16.1)

## Data and networking

The explicit model download uses HTTPS and a resumable partial file in the private, no-backup directory. It verifies the complete file before publishing it to the runtime. The benchmark uses an embedded synthetic prompt and exports measurements without prompt text, output text, identifiers or timestamps. The manifest disables backup and applies explicit extraction exclusions on Android 12 and newer. The Step 1 build has no microphone permission.
