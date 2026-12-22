# Jarvis delivery plan

On 22 December 2026 the owner asked for every feature first and the redesign later. The public [brief](docs/SPEC.md) omits the owner's personal background. The original is preserved privately.

| Step | State |
| --- | --- |
| 1. Foundation: downloads, benchmark, CI | Done. Measured on the owner's phone |
| 2. Voice loop | Built. Not yet tried on the phone |
| 3. Main design | Postponed by the owner. The screens are plain on purpose |
| 4. Memory and offline Wikipedia | Built. Memory misses one target, see below. Not yet tried on the phone |
| 5. Actions and web search | Built. Not yet tried on the phone |
| 6. Release | README, licences and [desktop plan](docs/DESKTOP_PLAN.md) written. Accessibility review, real-phone checks and release remain |

## Targets from the brief

| Target | Result | Where |
| --- | --- | --- |
| At least 7 tokens a second | 12.7 with Gemma 4 E2B | Phone |
| First speech within 3 s for model replies | First sentence of text at 2.0 s for a short prompt, 3.8 s with a profile, recent turns and memories. Speech itself is not measured | Phone |
| One outcome per request when any stage fails or stalls | Met in tests | Linux |
| 150 command phrasings | 329 pass, and 103 ordinary sentences are left alone | Linux |
| **Right memory in the top 5 for 90% of questions** | **Missed: 83.3% of 108 unseen questions, by keyword only.** Later fixes have no unseen score | Linux |
| Needless memory retrieval under 5% | 4.5% of 110 unseen questions | Linux |
| Memory search under 100 ms on the phone | Median 2.4 ms, slowest 61 ms, on a computer. Not measured on the phone | Linux |
| Prompt does not grow with history | Met in tests | Linux |
| Deleted memories cannot be found | Met for memory, down to the raw file. The chat drops messages that repeat the fact, matched by shared words | Linux |
| Web text cannot act or be remembered | Met in tests | Linux |

`MemoryExamTest` checks practised questions, so a green build does not mean the 90% target was met. EmbeddingGemma 2, an optional download, is meant to close the gap. It has not been scored.

## Emulator evidence

GitHub Actions runs the app on an Android 14 x86_64 emulator, with airplane mode on after the downloads. This proves that the parts work together. It says nothing about the phone's speed, GPU, microphone or HyperOS.

Passed in [run 51009798242](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51009798242):

- Downloads pause, resume, survive a restart and pass their checksums. This covers LFM3, Qwen3, speech recognition and EmbeddingGemma 2.
- LFM3 answered a question. After a live switch, Qwen3 answered "And of Spain?" from the same conversation.
- A 20-second timer was set, rang and stopped.
- **Stop** ended a long reply, and the chat was still there after a forced restart.
- A remembered fact was recalled after that restart with the chat cleared, then forgotten, and the memory screen was empty.
- Speech recognition loaded and opened the microphone.

Not tested on the emulator: **a spoken question**, because its microphone gave Jarvis no speech; any spoken reply, because it has no offline voice; Wikipedia downloads; web search; both Gemma models; and alarms after a restart.

## Phone checks for the owner

1. **Models:** choose Gemma 4 E2B in the chat, ask a question, then switch to another model and ask a follow-up.
2. **Voice:** check which voice speaks, whether it is British, and that **Stop** silences it at once.
3. **Listening:** download speech recognition, tap **Talk** and speak from arm's length. Leave the app and check that Android's microphone dot goes off.
4. **Aeroplane mode:** repeat checks 1 to 3.
5. **Alarms:** set a 1-minute timer and lock the phone. Set a 5-minute timer and swipe Jarvis away. Set an alarm for 10 minutes ahead and restart the phone without unlocking it.
6. **HyperOS:** open each step under **Timers, alarms and reminders** and check that the right page appears.
7. **Memory:** say "remember that…", close Jarvis, open it again and ask. Then forget it and ask again.
8. **Wikipedia:** download the small pack, pause it, resume it, and ask about a person.
9. **Interruptions:** take a call while Jarvis speaks and while it listens. Try a Bluetooth headset.
10. **Fifteen minutes of real conversation**, watching for heat, slowing or the app closing.

## Real-phone results: four models, v0.1.2

The owner ran the comparison on the Redmi on 22 December 2026. The long prompt imitates a profile, recent turns and memories. Each figure is one run on the GPU after a warm-up, with no heat warning.

| Model | First sentence, short prompt | First sentence, long prompt | Decode | Peak sampled memory |
| --- | --- | --- | --- | --- |
| **Gemma 4 E2B** | 2.0 s | 3.8 s | 12.7 tokens/s | 2.6 GiB |
| Qwen3 1.7B | 2.5 s | 4.3 s | 9.5 tokens/s | 2.9 GiB |
| LFM3 1.7B | 3.0 s | 6.2 s | 14.0 tokens/s | 1.8 GiB |
| Gemma 4 E4B, with drafting | 3.7 s | 6.9 s | 6.9 tokens/s | 4.6 GiB |

The E2B short-prompt row had drafting off and its long-prompt figure had it on. Drafting slowed E2B's short prompt slightly (12.0 tokens/s) and sped up E4B's (5.7 to 6.9), so the chat uses it only for E4B. The chat's own setup, E2B with a long prompt and no drafting, has not been measured.

Gemma 4 E2B is the default because it starts answering soonest. The owner reports that its 15-minute test passed. No JSON from that test has been supplied.

## Real-phone results: Gemma 4 E4B, v0.1.1

The owner supplied the JSON for both tests. The prompt was 26 tokens, each reply was 96 tokens, the context was 1,024 tokens and drafting was off.

| Measurement | Quick test (1 run) | 15-minute test (51 runs) |
| --- | --- | --- |
| Backend | GPU | GPU, no errors |
| Median decode | 5.18 tokens/s | 5.74 tokens/s |
| Median first token | 1.83 s | 1.21 s |
| Load time | 35.5 s | 15.1 s |
| Peak sampled process memory | 4.03 GiB | 3.98 GiB |
| Peak Android thermal status | 0 (none) | 0 (none) |
| Decode slowdown | – | None (−1.0%) |
