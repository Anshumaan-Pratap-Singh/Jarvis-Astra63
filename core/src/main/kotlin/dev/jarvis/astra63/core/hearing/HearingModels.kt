package dev.jarvis.astra63.core.hearing

import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.ModelFile
import java.io.File

/** The verified files that speech input needs. */
data class HearingFiles(val encoder: File, val decoder: File, val joiner: File, val tokens: File, val detector: File)

/**
 * X-ASR (Apache-2.0): English and Chinese, streaming in 480 ms steps, quantised to 8 bits by the sherpa-onnx
 * project. This repository holds the single files from sherpa-onnx's own release archive, checked to be identical.
 */
private fun speech(name: String, bytes: Long, sha256: String) = ModelFile(
    name = name,
    url = "https://huggingface.co/lorneluo/sherpa-onnx-x-asr-480ms-streaming-zipformer-transducer-zh-en-punct-int8-2026-06-05" +
        "/resolve/4b86b17a5b96dcf6026a73e2239271faa9d6f5df/$name",
    bytes = bytes,
    sha256 = sha256,
)

/** Everything speech input downloads. The largest file comes first, so a lack of space shows at once. */
class HearingModels(folder: File, download: (ModelFile) -> ModelDownload = { ModelDownload(folder, it) }) {
    private val downloads = files.map(download)

    fun installed(): HearingFiles? {
        val (encoder, decoder, joiner, tokens, detector) = downloads.map { it.installed() ?: return null }
        return HearingFiles(encoder, decoder, joiner, tokens, detector)
    }

    /** Includes finished files and the part of an interrupted one. */
    fun downloadedBytes(): Long = files.indices.sumOf(::bytesOf)

    /** Resumes where it stopped. Transferred bytes count towards [totalBytes]. */
    suspend fun download(onProgress: (DownloadProgress) -> Unit): HearingFiles {
        for ((index, download) in downloads.withIndex()) {
            val others = files.indices.sumOf { if (it == index) 0 else bytesOf(it) }
            download.fetch {
                onProgress(if (it is DownloadProgress.Transferring) DownloadProgress.Transferring(others + it.bytes) else it)
            }
        }
        return checkNotNull(installed())
    }

    /** Close the ears first. */
    suspend fun delete() = downloads.forEach { it.delete() }

    private fun bytesOf(index: Int) = if (downloads[index].installed() != null) files[index].bytes else downloads[index].downloadedBytes()

    companion object {
        val files = listOf(
            speech("encoder.int8.onnx", 155_278_641L, "908596dcc137a73b95be908ca55e88caa1b3dbbe8027c171615f4b0609c5eb1e"),
            speech("decoder.onnx", 11_309_084L, "a1cbc9eac2d5e3fb6617a218c67ad6daaa7f4e0fd225f08b2c22ab0413c8c257"),
            speech("joiner.int8.onnx", 2_581_422L, "aedb7fa697b2ab43f20499826fff7c997eea7d67db77be97769aeeeb726e63b3"),
            speech("tokens.txt", 58_806L, "b818a60878b9aae978cbb8ad594acbd403d76d1af2e31ef4197c84e2dbdba27c"),
            // Silero VAD 6.3 (MIT), from the author's own repository at the v6.3 tag.
            ModelFile(
                name = "silero_vad.onnx",
                url = "https://raw.githubusercontent.com/snakers4/silero-vad/63d4a2a7bfce8cd9bb39ed8fa0afcb5236d73e01/src/silero_vad/data/silero_vad.onnx",
                bytes = 2_204_103L,
                sha256 = "f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31",
            ),
        )
        val totalBytes = files.sumOf { it.bytes }
    }
}
