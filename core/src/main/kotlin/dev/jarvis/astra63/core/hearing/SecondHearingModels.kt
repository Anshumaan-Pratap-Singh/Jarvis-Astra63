package dev.jarvis.astra63.core.hearing

import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.FileSet
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.ModelFile
import java.io.File

/** The verified files that hear a sentence a second time. */
data class SecondHearingFiles(val encoder: File, val decoder: File, val joiner: File, val tokens: File)

/** NVIDIA's Parakeet Unified 0.6B for English, quantised to 8 bits by the sherpa-onnx project and identical to its release. */
private fun parakeet(name: String, bytes: Long, sha256: String) = ModelFile(
    name = name,
    url = "https://huggingface.co/csukuangfj2/sherpa-onnx-nemo-parakeet-unified-en-0.6b-int8-non-streaming" +
        "/resolve/8c3a10fb13408c7a7054f6898958bf1c64a8d6c7/$name",
    bytes = bytes,
    sha256 = sha256,
)

/** An optional download that makes speech input more accurate. The largest file comes first, so a lack of space shows at once. */
class SecondHearingModels(folder: File, download: (ModelFile) -> ModelDownload = { ModelDownload(folder, it) }) {
    private val set = FileSet(files, download)

    fun installed(): SecondHearingFiles? = set.installed()?.let { SecondHearingFiles(it[0], it[1], it[2], it[3]) }
    fun downloadedBytes() = set.downloadedBytes()
    suspend fun download(onProgress: (DownloadProgress) -> Unit) = set.download(onProgress)

    /** Close the ears first. */
    suspend fun delete() = set.delete()

    companion object {
        val files = listOf(
            parakeet("encoder.int8.onnx", 654_040_552L, "6716910b7a0833997fec7a410494c995d70124001a0e9b66d6370d6aced577e0"),
            parakeet("decoder.int8.onnx", 7_257_753L, "a5e223392c90e75f8144cdb5eb95af7625db389e39edef2bd1a9c872b3298fe6"),
            parakeet("joiner.int8.onnx", 1_735_860L, "869f43f7d24595c55581ad3bf249a935fb8a71389fbdaa7504b9f46f93140f8a"),
            parakeet("tokens.txt", 8_952L, "dc0b4584ab2e4ddbf888425c076c61b736e7356a015250db7d307e6f1a8188ff"),
        )
        val totalBytes = files.sumOf { it.bytes }
    }
}
