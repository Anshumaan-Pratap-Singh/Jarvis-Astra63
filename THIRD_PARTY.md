# Third-party licences

| Component | Licence |
| --- | --- |
| AndroidX Activity, Lifecycle, Jetpack Compose and Material 3 | [Apache-2.0](https://github.com/androidx/androidx/blob/androidx-main/LICENSE.txt) |
| Kotlin and kotlinx.coroutines | [Apache-2.0](https://github.com/JetBrains/kotlinx.coroutines/blob/master/LICENSE.txt) |
| LiteRT-LM | [Apache-2.0](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.21.0/LICENSE) |
| LiteRT GPU and YNNPACK runtime libraries | [Apache-2.0](https://github.com/google-ai-edge/LiteRT/blob/main/LICENSE) |
| Gemma 4 E4B instruction-tuned, LiteRT-LM conversion, downloaded separately | [Apache-2.0](https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/blob/b36a48015f01c40eb6f973fc4dd3b7e67d1f734e/README.md) |
| Gemma 4 E2B instruction-tuned, LiteRT-LM conversion, downloaded separately | [Apache-2.0](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/blob/c6a1202a829ddd234650c1adaebfa7215c935c8b/README.md) |
| Gemma 4 12B instruction-tuned, LiteRT-LM conversion, downloaded separately, on a computer only | [Apache-2.0](https://huggingface.co/litert-community/gemma-4-12B-it-litert-lm/blob/605165c0f60f56592983fdf2a4a46af608ff37a0/README.md) |
| Gemma 4 26B A4B instruction-tuned, LiteRT-LM conversion, downloaded separately, on a computer only | [Apache-2.0](https://huggingface.co/litert-community/gemma-4-26B-A4B-it-litert-lm/blob/788bd329d7d49457da2750fc83897fb99abce641/README.md) |
| Ternary Bonsai 2 9B by Prism ML, made from Qwen3.5 9B, LiteRT-LM conversion, downloaded separately, on a computer only. Created using Bonsai by Prism ML | [Apache-2.0](https://huggingface.co/litert-community/Ternary-Bonsai-2-9B/blob/8f7c53985c9243279b6c4f0f82e0ecc8fd4d1eaf/README.md) |
| Qwen3 1.7B, LiteRT-LM conversion, downloaded separately | [Apache-2.0](https://huggingface.co/litert-community/Qwen3-1.7B/blob/3e71fdc616e563401dead2e0992fbf39c79390f6/README.md) |
| LFM3 1.7B, LiteRT-LM conversion, downloaded separately | [LFM Open License v1.0](https://huggingface.co/litert-community/LFM3-1.7B-LiteRT/blob/b14a9e8a2b47554364a7b510fb7783590c83805e/LICENSE) |
| Gson | [Apache-2.0](https://github.com/google/gson/blob/main/LICENSE) |
| AndroidX SQLite 2.7.1, with SQLite inside it | [Apache-2.0](https://github.com/androidx/androidx/blob/androidx-main/LICENSE.txt) and [public domain](https://www.sqlite.org/copyright.html) |
| EmbeddingGemma 2 text 270M, LiteRT-LM conversion, an optional download | [Apache-2.0](https://huggingface.co/litert-community/embeddinggemma-2-text-270m-litert-lm) |
| sherpa-onnx 2.0.4 | [Apache-2.0](https://github.com/k2-fsa/sherpa-onnx/blob/v2.0.4/LICENSE) |
| ONNX Runtime 1.32.0, and another copy inside the sherpa-onnx library | [MIT](https://github.com/microsoft/onnxruntime/blob/main/LICENSE) |
| X-ASR streaming speech recognition, 480 ms int8, downloaded separately | [Apache-2.0](https://github.com/Gilgamesh-J/X-ASR/blob/838297cd47fed858e6cf72eaf5a52f948a3edd73/LICENSE). See the note below |
| The listener for the characters' names: a [keyword model of 3.3 million weights](https://github.com/k2-fsa/sherpa-onnx/releases/tag/kws-models) trained on GigaSpeech by the icefall project, 8-bit files, an optional download | [Apache-2.0](https://github.com/k2-fsa/icefall/blob/master/LICENSE) |
| The judge of calls (`app/src/main/assets/calls/judge.bin`, 0.15 MB), made for this app. It learned from synthetic voices: Piper's [VCTK](https://huggingface.co/rhasspy/piper-voices/tree/main/en/en_GB/vctk) and [LibriTTS-R](https://huggingface.co/rhasspy/piper-voices/tree/main/en/en_US/libritts_r) voices and Supertonic 3. And from other people's talk: [LibriSpeech](https://www.openslr.org/12), [People's Speech](https://huggingface.co/datasets/MLCommons/peoples_speech) and the [AMI meetings](https://groups.inf.ed.ac.uk/ami/corpus/) | The voices' and the talk's recordings: [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). None of them is in the app |
| Silero VAD v6.3, downloaded separately | [MIT](https://github.com/snakers4/silero-vad/blob/v6.3/LICENSE) |
| zstd-jni and the Zstandard library inside it | [BSD-2-Clause](https://github.com/luben/zstd-jni/blob/master/LICENSE) and [BSD-3-Clause](https://github.com/facebook/zstd/blob/dev/LICENSE) |
| Parakeet Unified 0.6B for English, 8-bit files from the sherpa-onnx project, an optional download | [NVIDIA Open Model License](https://huggingface.co/nvidia/parakeet-unified-en-0.6b) |
| Cohere Transcribe 2 Nano, [8-bit ONNX files by Masterx](https://huggingface.co/Masterx/cohere-transcribe-2.0-nano-ONNX), an optional download | [Apache-2.0](https://huggingface.co/CohereLabs/cohere-transcribe-2.0-nano) |
| VoxLock 1.1.1 by Arbaz Siddiqui, an optional download | [Apache-2.0](https://huggingface.co/arbazsiddiqui/voxlock) |
| Nemotron 3.5 ASR Streaming 0.6B, 8-bit files from the sherpa-onnx project, an optional download | [OpenMDW-1.1](https://huggingface.co/nvidia/nemotron-3.5-asr-streaming-0.6b) |
| Supertonic 3, 8-bit files from the sherpa-onnx project, an optional download | Weights: [OpenRAIL-M](https://huggingface.co/Supertone/supertonic-3), see the note below. Conversion: MIT |
| PP-OCRv5 by PaddlePaddle, ONNX files from the npm package `pdfmarkdown-ppocrv5-models` 1.0.0, an optional download | [Apache-2.0](https://github.com/PaddlePaddle/PaddleOCR/blob/main/LICENSE) |
| SD-Turbo by Stability AI, [8-bit LiteRT files by frankdu](https://huggingface.co/frankdu/SD-Turbo-Mobile-INT8-LiteRT), an optional download | [Stability AI Community License](https://huggingface.co/stabilityai/sd-turbo/blob/main/LICENSE.md), see the note below |
| TAESD by Ollin Boer Bohan: its [weights](https://huggingface.co/madebyollin/taesd) come with that download, and its structure as a LiteRT file is in the app | [MIT](https://github.com/madebyollin/taesd/blob/main/LICENSE) |
| Depth Anything V2 Small, [LiteRT file by Google](https://huggingface.co/litert-community/depth-anything-v2-small), comes with that download | [Apache-2.0](https://huggingface.co/depth-anything/Depth-Anything-V2-Small/blob/main/README.md) |
| LiteRT 2.5.0 | [Apache-2.0](https://github.com/google-ai-edge/LiteRT/blob/main/LICENSE) |
| three.js r128, included in the app | [MIT](https://github.com/mrdoob/three.js/blob/r128/LICENSE) |
| Famous faces, refitted and turned into dots: [“Abraham Lincoln Bust” by Brad Short](https://sketchfab.com/3d-models/9de8ac4a7ee546ee92a3b6f6b9b123d9), [“Albert Einstein - stone bust” by ewa_podermanska](https://sketchfab.com/3d-models/71b53c77266648bc90c4fb7231ccf149), [“Darwin bust” by Manun](https://sketchfab.com/3d-models/f684af09099449978b2aa0e677a5db04), [“Bust of Benjamin Franklin” by Wes Bedrosian](https://sketchfab.com/3d-models/f5cf2007e6f04cf9b48bc43319239301), [“Da Vinci Bust” by Mario Stocco](https://sketchfab.com/3d-models/e0b7ecf8a49b4eaeb8df289ca486848c), [“Shakespeare Bust” by Huuxloc](https://sketchfab.com/3d-models/82c3a8c2c84842449f80754761ee9f89), [“Mozart Bust” by pixelsound](https://sketchfab.com/3d-models/0357e51daabf4a16a31268473e6757e2), [“Beethoven - Photocatch” by Moshe Caine](https://sketchfab.com/3d-models/4cb7eab775954d2081a3fc0d955c71e8), [“The bust of Napoleon Bonaparte” by Virtual Museums of Małopolska](https://sketchfab.com/3d-models/a177bf0e121641bea6cf1d58ad3efc5b), [“Bust of the Ancient Greek Philosopher Socrates” by nikolettarok](https://sketchfab.com/3d-models/34d7fd9ffa954e2e81a8f14a9bb51c91), [“Marcus Aurelius” by Geoffrey Marchal](https://sketchfab.com/3d-models/03d7639ecbe943bba20b22ba1f9746d3), [“The Emperor Augustus” by Geoffrey Marchal](https://sketchfab.com/3d-models/63a44fbcb9394b8999a92cc751525dc9) | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The settings name everyone, as the licence asks |
| Face of George Washington: [“George Washington Bust” by The Smithsonian Institution](https://sketchfab.com/3d-models/23630d35f855409e9c00c810b1416c71), refitted and turned into dots | CC0 1.0 |
| [pdfbox-android](https://github.com/TomRoush/PdfBox-Android) 2.0.27.0, which reads PDF files | [Apache-2.0](https://github.com/TomRoush/PdfBox-Android/blob/master/LICENSE.txt) |
| [Bouncy Castle](https://www.bouncycastle.org/), which pdfbox-android uses | [Bouncy Castle licence](https://www.bouncycastle.org/licence.html), an MIT licence |
| [iroh](https://github.com/n0-computer/iroh) 2.0.0, the way between the phone and a PC | [MIT](https://github.com/n0-computer/iroh/blob/main/LICENSE-MIT) or [Apache-2.0](https://github.com/n0-computer/iroh/blob/main/LICENSE-APACHE) |
| ZXing 3.5.3 and JNA | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| PC app only: Compose Multiplatform and Skiko | [Apache-2.0](https://github.com/JetBrains/compose-multiplatform/blob/master/LICENSE.txt) |
| PC app only: OpenJDK 25, inside the installer | [GPL-2.0 with the Classpath Exception](https://openjdk.org/legal/gplv2+ce.html) |
| PC app only: Apache PDFBox 2.0.35 | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| PC app only: FLUX 3 Image Klein by Black Forest Labs, [6-bit GGUF file by leejet](https://huggingface.co/leejet/flux-3-image-klein-GGUF), with its [image decoder](https://huggingface.co/Comfy-Org/flux2-dev), an optional download | [FLUX Kommunity License v1.0](https://huggingface.co/black-forest-labs/flux-3-image-klein), see the note below |
| PC app only: Qwen3-VL 4B, [4-bit GGUF file by Qwen](https://huggingface.co/Qwen/Qwen3-VL-4B-Instruct-GGUF), comes with that download | [Apache-2.0](https://huggingface.co/Qwen/Qwen3-VL-4B-Instruct) |
| PC app only: [stable-diffusion.cpp](https://github.com/leejet/stable-diffusion.cpp) build master-1350-f8259ea and ggml, inside the installer | MIT |
| PC app only: libwebp, libwebm, Opus and BoringSSL, inside that build | BSD-3-Clause, and Apache-2.0 for BoringSSL. Their texts are in the app's folder `paint` |
| PC app only: Microsoft's Visual C++ runtime, five of its files | [Redistributable under Microsoft's terms](https://visualstudio.microsoft.com/license-terms/) |
| PC app only: Microsoft's DirectX shader compiler, dxcompiler.dll and dxil.dll | [Its licences](https://github.com/microsoft/DirectXShaderCompiler/blob/main/LICENSE.TXT) |
| [Bricolage Grotesque](https://github.com/ateliertriay/bricolage) and [Hanken Grotesk](https://github.com/marcologous/hanken-grotesk) typefaces: one weight of the first and four of the second in the app, and two of each on the brain page of the server | [OFL-1.1](app/src/main/assets/licences/Bricolage-Grotesque-OFL.txt) for the one and [for the other](app/src/main/assets/licences/Hanken-Grotesk-OFL.txt), included in the app, and [on the server](shared-memory/page/FONTS-OFL.txt) |
| Wikipedia text packaged by [Kiwix](https://kiwix.org), an optional download | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), by Wikipedia contributors. Jarvis shows the article title, link and pack date with each answer |
| Famous names, the titles of the [articles that Wikipedia calls vital](https://en.wikipedia.org/wiki/Wikipedia:Vital_articles), included in the app | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), by Wikipedia contributors. Titles with brackets or in other scripts are left out |
| Names of cities and countries from [GeoNames](https://www.geonames.org), taken from [geonamescache](https://github.com/yaph/geonamescache) 3.0.2 (MIT) and included in the app | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Only the name, the country and the rounded number of people are kept. A few cities have their English names, and a few that share a name with another count as larger |
| Gradle Wrapper (build only) | [Apache-2.0](https://github.com/gradle/gradle/blob/v8.13.0/LICENSE) |
| sqlite-jdbc (test only) | [Apache-2.0](https://github.com/xerial/sqlite-jdbc/blob/master/LICENSE) |
| Robolectric (test only) | [MIT](https://github.com/robolectric/robolectric/blob/master/LICENSE) |
| JUnit 4 and Hamcrest (test only) | [EPL-1.0](https://github.com/junit-team/junit4/blob/r4.13.2/LICENSE-junit.txt) and [BSD-3-Clause](https://hamcrest.org/JavaHamcrest/) |
| 1,465 models of things from Objaverse, turned into dots, some recoloured, turned or cropped | Each under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) or CC0, with maker, title and link in [credits.txt](core/src/main/resources/things/credits.txt) and in the app under Settings, Licences |

The LFM licence does not grant commercial use to organisations with annual revenue of US$10 million or more. Jarvis does not bundle the model: the phone downloads it from Hugging Face.

**Speech recognition.** The model's author publishes it under Apache-2.0. The phone downloads the smaller int8 files from a Hugging Face mirror that carries no licence tag. Their SHA-256 hashes match the files in sherpa-onnx's own release, which were converted from the author's model.

**Supertonic.** The app does not bundle the voices: the phone downloads them from Hugging Face. OpenRAIL-M limits some uses, so read it before you share anything made with them.

**FLUX 3 Image Klein.** This FLUX Model is licensed by Black Forest Labs Inc. under the FLUX Kommunity License. Copyright Black Forest Labs Inc. IN NO EVENT SHALL BLACK FOREST LABS INC. BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH USE OF THIS MODEL. It is free for non-commercial use and for those with less than US$5 million of annual revenue. leejet made the file smaller. The app doesn't contain it: the PC downloads it from Hugging Face. Wishes for indecent images are refused before it sees them, as its licence asks for a filter.

**SD-Turbo.** This Stability AI Model is licensed under the Stability AI Community License, Copyright © Stability AI Ltd. All Rights Reserved. Powered by Stability AI. The licence is free for research, non-commercial use, and commercial use by people or organisations with less than US$1 million of annual revenue, who then have to register with Stability AI. The app carries a copy of it, but not the model: the phone downloads that from Hugging Face.

**eSpeak NG (GPL-3.0-or-later) is not included.** sherpa-onnx removed it in version 2.0.0, and Supertonic reads letters directly.

**Wikipedia reader.** Jarvis reads the pack format with its own code. It contains no code from libzim, libkiwix or Xapian, which are GPL.

**Tavily** is an online search service, used only while web search is turned on. It needs no account, and the owner can add a free key.

**Firecrawl** is an online search service, used without an account when Tavily can't answer.

**Wikipedia** is also searched online when neither service answers. Its text is under CC BY-SA 4.0.

**Open-Meteo** supplies the weather without an account, for non-commercial use only. Its data is under CC BY 4.0, and each answer names it as the source.

**Sites that Jarvis learns from by itself**, only while the owner has that switched on. Every answer names the site and links to the page. Wikipedia, Wikibooks, Wikiversity and Wikivoyage: text by their contributors, CC BY-SA 4.0. GOV.UK: contains public sector information licensed under the Open Government Licence v3.0. MedlinePlus: health topic summaries from MedlinePlus.gov, National Library of Medicine, which doesn't endorse this app.
