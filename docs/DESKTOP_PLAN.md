# Desktop plan

Not started. Work begins only after the owner approves the Android app.

## What can be reused

`core/` has no Android imports, so a desktop app can use it as it is: one outcome per request, prompt building, model downloads with checksums, turn detection, sentence splitting, command parsing, memory rules, and the Wikipedia reader.

## What needs a desktop version

| Seam in `Contracts.kt` | Android today | Desktop needs |
| --- | --- | --- |
| `Brain` | LiteRT-LM for Android | LiteRT-LM for the JVM, which already ran the CPU path on Linux. GPU support must be measured on the owner's PC |
| `Ears` | `AudioRecord` and sherpa-onnx | `javax.sound.sampled` or the system's own audio, with sherpa-onnx's desktop library |
| `Voice` | The phone's offline voice | An offline voice with a clear licence. Android's is not available |
| `Actions` | Android alarms, torch and media | A smaller set: timers, reminders, opening apps, volume |
| `MemoryStore` | Bundled SQLite | The same schema through a JDBC driver, which the tests already use |
| Web search key | Android Keystore | The system's credential store |

## Order of work

1. A Compose Multiplatform window with typed chat, using the existing `Assistant`.
2. Measure the four models on the owner's PC and choose a default. A PC may run a larger one.
3. Listening and speaking.
4. Timers and reminders that survive closing the app.
5. Sync, only if the owner wants it.

## Sync

Memories have stable IDs and a schema version so that they can be merged later. Until sync exists, the export file is the way to move them. Sync would stay on the home network, encrypted, with both devices confirmed by the owner. A deletion must reach the other device before the memory can come back from it. No cloud service is planned.

## Decisions for the owner

- Which PC, and its GPU and memory.
- Whether the two devices should share memories at all.
