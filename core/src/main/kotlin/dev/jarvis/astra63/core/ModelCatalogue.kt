package dev.jarvis.astra63.core

/**
 * A language model the owner can switch to.
 *
 * @property id Stable name for saved settings, cache folders and reports.
 * @property drafts Whether the file bundles a drafter for speculative decoding.
 * @property sees Whether it can look at photos.
 * @property draftsInChat Whether drafting measured faster on the owner's phone (22 December 2026).
 */
data class LocalModel(
    val id: String,
    val name: String,
    val summary: String,
    val drafts: Boolean,
    val draftsInChat: Boolean,
    val file: ModelFile,
    val sees: Boolean = false,
)

private fun pinned(repository: String, revision: String, name: String, bytes: Long, sha256: String) = ModelFile(
    name = name,
    url = "https://huggingface.co/litert-community/$repository/resolve/$revision/$name",
    bytes = bytes,
    sha256 = sha256,
)

val GemmaE2B = LocalModel(
    id = "gemma-4-e2b",
    name = "Gemma 4 E2B",
    summary = "Quickest to start speaking",
    drafts = true,
    draftsInChat = false,
    file = pinned(
        "gemma-4-E2B-it-litert-lm", "c6a1202a829ddd234650c1adaebfa7215c935c8b", "gemma-4-E2B-it.litertlm",
        2_481_831_936L, "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415",
    ),
    sees = true,
)

val Lfm3 = LocalModel(
    id = "lfm3-1.7b",
    name = "LFM3 1.7B",
    summary = "Smallest, and good with detail",
    drafts = false,
    draftsInChat = false,
    file = pinned(
        "LFM3-1.7B-LiteRT", "b14a9e8a2b47554364a7b510fb7783590c83805e", "LFM3-1.7B_int4_gpu_ekv2048.litertlm",
        989_282_304L, "b78c1171786072fe6a820df196392b7823822ab6206bb8df4113051642ecf7a0",
    ),
)

val Qwen3 = LocalModel(
    id = "qwen3-1.7b",
    name = "Qwen3 1.7B",
    summary = "Short, practical replies",
    drafts = false,
    draftsInChat = false,
    file = pinned(
        "Qwen3-1.7B", "3e71fdc616e563401dead2e0992fbf39c79390f6", "Qwen3_1.7B.litertlm",
        1_754_890_240L, "e40599625f3e446d6522674586a40566d6a3a117af608f6e9ea46ac86d326461",
    ),
)

val GemmaE4B = LocalModel(
    id = "gemma-4-e4b",
    name = "Gemma 4 E4B",
    summary = "Largest and slowest",
    drafts = true,
    draftsInChat = true,
    file = pinned(
        "gemma-4-E4B-it-litert-lm", "b36a48015f01c40eb6f973fc4dd3b7e67d1f734e", "gemma-4-E4B-it.litertlm",
        3_486_040_064L, "5fe10535721076d52470ace26f54952b1648fbbaf5e56f707e5432a74dc5bd1d",
    ),
    sees = true,
)

val JarvisModels = listOf(GemmaE2B, Lfm3, Qwen3, GemmaE4B)
