package dev.jarvis.astra63.core.speaking

import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.FileSet
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.ModelFile
import java.io.File
import java.io.IOException

/**
 * The people behind the voices.
 *
 * @property id Their number in the downloaded model, or null for the voice that is already on the phone.
 */
enum class Speaker(val id: Int?) {
    /** The phone’s own voice. */
    Phone(null),

    /** A warm, soft-spoken man. */
    Arthur(9),

    /** A calm woman with a lower voice. */
    Iris(0),

    /** A deep, calm and serious man. */
    Marcus(6),
}

/**
 * How a voice is used.
 *
 * @property pitch How high it sounds next to the voice itself. Lower also sounds larger and older.
 * @property pace How fast it talks next to the speed that the owner chose.
 * @property hall Whether it echoes a little, as in a temple.
 */
data class Manner(val speaker: Speaker, val pitch: Float = 1f, val pace: Float = 1f, val hall: Boolean = false) {
    companion object {
        /** A calm woman. */
        val Iris = Manner(Speaker.Iris)

        /** An old teacher: a warm storyteller, a little lower and in no hurry. Much lower sounded like a machine. */
        val Plato = Manner(Speaker.Arthur, pitch = 0.95f, pace = 0.93f)

        /** Deep, calm and slow, in a stone hall. */
        val Brahma = Manner(Speaker.Marcus, pitch = 0.9f, pace = 0.86f, hall = true)
    }
}

/** The voices that the owner can choose from. Before the downloaded ones are here, the phone's own voice speaks as nearly like them as it can. */
enum class ChosenVoice(val about: String, val manner: Manner) {
    Iris("A calm woman", Manner.Iris),
    Plato("A warm old teacher", Manner.Plato),
    Brahma("Deep and slow, in a stone hall", Manner.Brahma),
    System("Your phone’s own voice", Manner(Speaker.Phone));

    companion object {
        fun named(name: String?) = entries.find { it.name == name }

        /**
         * The voice that spoke before the owner could choose one here. Then it was that of the [character] on the screen, or with
         * [one] for all of them that of a [speaker].
         */
        fun before(character: String?, one: Boolean, speaker: String?) = if (!one) named(character) ?: Iris else when (speaker) {
            "Iris", "Clara" -> Iris
            "Arthur", "Theo" -> Plato
            "Marcus" -> Brahma
            else -> System
        }
    }
}

/** The verified files that the downloaded voices need. */
data class VoiceFiles(
    val vectorEstimator: File, val textEncoder: File, val vocoder: File, val durationPredictor: File,
    val voices: File, val characters: File, val settings: File,
) {
    /**
     * The same voices, but the largest file comes from [made], which does the same work faster. It is written the first
     * time, which takes about a second. Without room for it, they stay as they are.
     */
    fun quick(made: File): VoiceFiles = try {
        made.absoluteFile.parentFile?.mkdirs()
        QuickVoice.write(vectorEstimator, made)
        copy(vectorEstimator = made)
    } catch (_: IOException) {
        this
    }
}

/** Supertonic 3 (OpenRAIL-M), made smaller by the sherpa-onnx project. The files are identical to those in its release. */
private fun voice(name: String, bytes: Long, sha256: String) = ModelFile(
    name = name,
    url = "https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11" +
        "/resolve/cca5a0e6c96e1d2c720986bf7e75fcc81dee3ae4/$name",
    bytes = bytes,
    sha256 = sha256,
)

/** Everything that the extra voices download. The largest file comes first, so a lack of space shows at once. */
class VoiceModels(folder: File, download: (ModelFile) -> ModelDownload = { ModelDownload(folder, it) }) {
    private val set = FileSet(files, download)

    fun installed(): VoiceFiles? = set.installed()?.let { VoiceFiles(it[0], it[1], it[2], it[3], it[4], it[5], it[6]) }
    fun downloadedBytes() = set.downloadedBytes()
    suspend fun download(onProgress: (DownloadProgress) -> Unit) = set.download(onProgress)

    /** Close the voice first. */
    suspend fun delete() = set.delete()

    companion object {
        val files = listOf(
            voice("vector_estimator.int8.onnx", 78_400_833L, "20cd86fa5c6effedfda0e7cffe5b0569ca401c440a0c3a1d72bf39286c0db3fd"),
            voice("text_encoder.int8.onnx", 36_416_150L, "c7befd5ea8c3119769e8a6c1486c4edc6a3bc8365c67621c881bbb774b9902ff"),
            voice("vocoder.int8.onnx", 25_991_073L, "e923d60f53f95eb1ce235f1dc33ec56d9c057823c96fa6f8acf98f32b0da6152"),
            voice("duration_predictor.int8.onnx", 3_700_147L, "c3eb91414d5ff8a7a239b7fe9e34e7e2bf8a8140d8375ffb14718b1c639325db"),
            voice("voice.bin", 517_168L, "67d5209b0ee8ce6c74105ffbe12fe6a7628aea3b4ba2fcb308a4a67938a93ce8"),
            voice("unicode_indexer.bin", 262_144L, "8402ca48e5189a8950138580b0fff64db6f072f24ac07cd54ba8b2fbb9883b30"),
            voice("tts.json", 8_253L, "42078d3aef1cd43ab43021f3c54f47d2d75ceb4e75f627f118890128b06a0d09"),
        )
        val totalBytes = files.sumOf { it.bytes }
    }
}
