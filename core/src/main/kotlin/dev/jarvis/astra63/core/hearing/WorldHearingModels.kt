package dev.jarvis.astra63.core.hearing

import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.FileSet
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.ModelFile
import java.io.File

/** The verified files that hear many languages. */
data class WorldHearingFiles(val encoder: File, val decoder: File, val joiner: File, val tokens: File)

/**
 * NVIDIA's Nemotron 3.5 ASR Streaming 0.6B (OpenMDW-1.1), in 560 ms steps, quantised to 8 bits by the sherpa-onnx project
 * and identical to its release. It works out by itself which language is spoken.
 */
private fun nemotron(name: String, bytes: Long, sha256: String) = ModelFile(
    name = name,
    url = "https://huggingface.co/csukuangfj2/sherpa-onnx-nemotron-3.5-asr-streaming-0.6b-560ms-int8-2026-06-11" +
        "/resolve/ab43d895f5985b1bbab8b6eac8607fcdc05343f3/$name",
    bytes = bytes,
    sha256 = sha256,
)

/** An optional download, so that the owner can speak Hindi and other languages. The largest file comes first, so a lack of space shows at once. */
class WorldHearingModels(folder: File, download: (ModelFile) -> ModelDownload = { ModelDownload(folder, it) }) {
    private val set = FileSet(files, download)

    fun installed(): WorldHearingFiles? = set.installed()?.let { WorldHearingFiles(it[0], it[1], it[2], it[3]) }
    fun downloadedBytes() = set.downloadedBytes()
    suspend fun download(onProgress: (DownloadProgress) -> Unit) = set.download(onProgress)

    /** Close the ears first. */
    suspend fun delete() = set.delete()

    companion object {
        val files = listOf(
            nemotron("encoder.int8.onnx", 657_601_403L, "012e9321373af99021415e0b0eb3ec827b4be3153be6f30d9b448fe65e896e68"),
            nemotron("decoder.int8.onnx", 14_978_075L, "19f9c98fc6d0a2c33a65a43b36fdb2e914c26c0aa9764be3aebc502a1e982fb0"),
            nemotron("joiner.int8.onnx", 9_504_438L, "4101c7c679a0bc30483794b27a059e34e79232aa2068d78d51231a22c8b0d7ce"),
            nemotron("tokens.txt", 131_440L, "729cc103155bafa785f9cd45746cd41cabe97eab7182fc04d594129587958f8a"),
        )
        val totalBytes = files.sumOf { it.bytes }
    }
}
