package dev.jarvis.astra63.core.hearing

import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.FileSet
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.ModelFile
import java.io.File

/** The verified files that keep one voice and take the others out: [learner] gets to know it once, and [filter] uses that. */
data class FilterFiles(val filter: File, val learner: File)

/** VoxLock 1.1.1 (Apache-2.0), from its author. */
private fun voxlock(name: String, bytes: Long, sha256: String) = ModelFile(
    name = "voxlock-$name",
    url = "https://huggingface.co/arbazsiddiqui/voxlock/resolve/1df3074af3359070ec1c08d9627f3a28d711b9b9/onnx/$name",
    bytes = bytes,
    sha256 = sha256,
)

/** An optional download that leaves out what a television or somebody else says. */
class FilterModels(folder: File, download: (ModelFile) -> ModelDownload = { ModelDownload(folder, it) }) {
    private val set = FileSet(files, download)

    fun installed(): FilterFiles? = set.installed()?.let { FilterFiles(it[0], it[1]) }
    fun downloadedBytes() = set.downloadedBytes()
    suspend fun download(onProgress: (DownloadProgress) -> Unit) = set.download(onProgress)

    /** Close the ears first. */
    suspend fun delete() = set.delete()

    companion object {
        val files = listOf(
            voxlock("chunk_int8.onnx", 66_608_213L, "f0d2b0aaf95affe8894ea008d0105be4f5f5354f7244835534c31b1a7dd4699a"),
            voxlock("enroll.onnx", 12_475_387L, "86645cba23f207def0b31a6e74a615d3b7a813b4fdf957c53b3af2905ba2ffd3"),
        )
        val totalBytes = files.sumOf { it.bytes }
    }
}
