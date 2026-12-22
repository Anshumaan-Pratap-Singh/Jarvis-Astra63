# Third-party licences

| Component used in Step 1 | Licence |
| --- | --- |
| AndroidX Activity, Lifecycle, Jetpack Compose and Material 3 | [Apache-2.0](https://github.com/androidx/androidx/blob/androidx-main/LICENSE.txt) |
| Kotlin and kotlinx.coroutines | [Apache-2.0](https://github.com/JetBrains/kotlinx.coroutines/blob/master/LICENSE.txt) |
| LiteRT-LM | [Apache-2.0](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.21.0/LICENSE) |
| LiteRT GPU and YNNPACK runtime libraries | [Apache-2.0](https://github.com/google-ai-edge/LiteRT/blob/main/LICENSE) |
| Gemma 4 E4B instruction-tuned, LiteRT-LM conversion, downloaded separately | [Apache-2.0](https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/blob/b36a48015f01c40eb6f973fc4dd3b7e67d1f734e/README.md) |
| Gemma 4 E2B instruction-tuned, LiteRT-LM conversion, downloaded separately | [Apache-2.0](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/blob/c6a1202a829ddd234650c1adaebfa7215c935c8b/README.md) |
| Qwen3 1.7B, LiteRT-LM conversion, downloaded separately | [Apache-2.0](https://huggingface.co/litert-community/Qwen3-1.7B/blob/3e71fdc616e563401dead2e0992fbf39c79390f6/README.md) |
| LFM3 1.7B, LiteRT-LM conversion, downloaded separately | [LFM Open License v1.0](https://huggingface.co/litert-community/LFM3-1.7B-LiteRT/blob/b14a9e8a2b47554364a7b510fb7783590c83805e/LICENSE) |
| Gson | [Apache-2.0](https://github.com/google/gson/blob/main/LICENSE) |
| Gradle Wrapper (build only) | [Apache-2.0](https://github.com/gradle/gradle/blob/v8.13.0/LICENSE) |
| JUnit 4 and Hamcrest (test only) | [EPL-1.0](https://github.com/junit-team/junit4/blob/r4.13.2/LICENSE-junit.txt) and [BSD-3-Clause](https://hamcrest.org/JavaHamcrest/) |

The LFM licence does not grant commercial use to organisations with annual revenue of US$10 million or more. Jarvis does not bundle the model: the phone downloads it from Hugging Face.

Piper, sherpa-onnx, Silero, EmbeddingGemma and Kiwix are pending evaluation. Before choosing a Piper integration, verify the exact voice model's licence, the chosen build's linking and distribution terms for eSpeak NG (GPL-3.0-or-later), and the obligations for any bundled source or notices. Review the ZIM and Wikipedia content's terms and attribution before packaging or downloading a pack.
