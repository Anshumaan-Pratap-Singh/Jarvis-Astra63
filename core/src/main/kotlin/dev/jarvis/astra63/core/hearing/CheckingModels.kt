package dev.jarvis.astra63.core.hearing

import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.FileSet
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.ModelFile
import java.io.File

/** The verified files of the model that checks what the second hearing heard. */
data class CheckingFiles(val encoder: File, val decoder: File, val tokens: File)

/**
 * Cohere Transcribe 2 Nano (Apache-2.0), quantised to 8 bits. The names have to stay, because each model looks for its
 * weights in the file next to it.
 */
private fun cohere(name: String, bytes: Long, sha256: String, source: String = name) = ModelFile(
    name = name,
    url = "https://huggingface.co/Masterx/cohere-transcribe-2.0-nano-ONNX/resolve/631c0c4e359270fa367d66941638e028265efdc4/$source",
    bytes = bytes,
    sha256 = sha256,
)

/** An optional download that finds the mistakes of the second hearing. The largest file comes first. */
class CheckingModels(folder: File, download: (ModelFile) -> ModelDownload = { ModelDownload(folder, it) }) {
    private val set = FileSet(files, download)

    fun installed(): CheckingFiles? = set.installed()?.let { CheckingFiles(it[1], it[3], it[4]) }
    fun downloadedBytes() = set.downloadedBytes()
    suspend fun download(onProgress: (DownloadProgress) -> Unit) = set.download(onProgress)

    /** Close the ears first. */
    suspend fun delete() = set.delete()

    companion object {
        val files = listOf(
            cohere("encoder_model_int8.onnx_data", 496_539_648L, "058aae3ee693e8ad2bcf0bd30bc1cb2310c47517ca9377229ce1675641b3657f", "onnx/encoder_model_int8.onnx_data"),
            cohere("encoder_model_int8.onnx", 1_653_432L, "b9759b08bc4b4a1d330802d99f7447ba1d993cefa83fbbfc3d901f53c789b965", "onnx/encoder_model_int8.onnx"),
            cohere("decoder_model_merged_int8.onnx_data", 142_659_584L, "55036fc206fad17e8b4b9f40072d384c148610f4b4e80a40bc3ebaeb9add1b2e", "onnx/decoder_model_merged_int8.onnx_data"),
            cohere("decoder_model_merged_int8.onnx", 564_381L, "82203c04bc1327ca01727366b31bf9ce1c1db339039382538de178009950d42a", "onnx/decoder_model_merged_int8.onnx"),
            cohere("cohere-tokenizer.json", 1_816_684L, "e1d0e811976d86979b8d4320d26b52c626b45588b1d9bb39846613bdb054fee5", "tokenizer.json"),
        )
        val totalBytes = files.sumOf { it.bytes }
    }
}
