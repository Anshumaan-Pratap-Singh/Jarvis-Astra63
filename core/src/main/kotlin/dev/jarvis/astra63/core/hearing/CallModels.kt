package dev.jarvis.astra63.core.hearing

import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.FileSet
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.ModelFile
import java.io.File

/** The verified files that listening for a name needs. */
data class CallFiles(val encoder: File, val decoder: File, val joiner: File, val tokens: File)

/**
 * A very small listener (Apache-2.0) that the icefall project trained on GigaSpeech and that only waits for given words.
 * This repository holds the single files from sherpa-onnx's own release archive, checked to be identical.
 */
private fun call(name: String, bytes: Long, sha256: String, source: String = name) = ModelFile(
    name = "call-$name",
    url = "https://huggingface.co/mobilebytesensei/sherpa-onnx-kws-zipformer-gigaspeech-3.3M/resolve/e8ca74a794ce66e38a100e7c60c0214189ff4100/$source",
    bytes = bytes,
    sha256 = sha256,
)

/** Everything that listening for a name downloads. */
class CallModels(folder: File, download: (ModelFile) -> ModelDownload = { ModelDownload(folder, it) }) {
    private val set = FileSet(files, download)

    fun installed(): CallFiles? = set.installed()?.let { CallFiles(it[0], it[1], it[2], it[3]) }
    fun downloadedBytes() = set.downloadedBytes()

    /** Resumes where it stopped. Transferred bytes count towards [totalBytes]. */
    suspend fun download(onProgress: (DownloadProgress) -> Unit): CallFiles {
        set.download(onProgress)
        return checkNotNull(installed())
    }

    /** Stop listening first. */
    suspend fun delete() = set.delete()

    companion object {
        private const val CHUNK = "epoch-12-avg-2-chunk-16-left-64"
        val files = listOf(
            call("encoder.int8.onnx", 4_807_159L, "1e721676515bcd42a186979733981213c66c80db680e1cc582dfedf3be76e678", "encoder-$CHUNK.int8.onnx"),
            call("decoder.onnx", 1_063_189L, "f61ebd3eed3773a44d088d53dfae92dbb6aec4839f4dcaee2d402414741663a3", "decoder-$CHUNK.onnx"),
            call("joiner.int8.onnx", 163_380L, "eae9da0c7e1e6c6a3f4cc42d167899c388f6c6701b94cb96320e4f55df79624c", "joiner-$CHUNK.int8.onnx"),
            call("tokens.txt", 5_006L, "fd2ded4050a55d2b1578870ba8697d02371980217806b7558bd0a5cc60f3ba53"),
        )
        val totalBytes = files.sumOf { it.bytes }
    }
}
