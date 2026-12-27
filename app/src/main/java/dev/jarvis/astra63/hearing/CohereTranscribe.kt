package dev.jarvis.astra63.hearing

import ai.onnxruntime.OnnxTensor
import dev.jarvis.astra63.core.hearing.CheckingFiles
import dev.jarvis.astra63.core.hearing.Hearing
import dev.jarvis.astra63.core.hearing.HearingModel
import dev.jarvis.astra63.core.hearing.MelSpectrum
import java.io.ByteArrayOutputStream
import org.json.JSONObject

/**
 * Cohere Transcribe 2 Nano, which hears the whole turn and then writes it down piece by piece, like a language model. It makes
 * other mistakes than Parakeet, which is why it is the one to check it.
 */
internal class CohereTranscribe(files: CheckingFiles, threads: Int) : HearingModel, AutoCloseable {
    private val pieces = pieces(files)
    private val encoder = OnnxModel(files.encoder, threads)
    private val decoder = OnnxModel(files.decoder, threads)
    private val layers = decoder.takes.filter { it.startsWith("cross_attn") }
    private val memories = decoder.takes.filter { it.startsWith("past_key_values") }

    override fun hear(samples: FloatArray): Hearing {
        val columns = MelSpectrum.columns(samples.size).toLong()
        return tensor(MelSpectrum.of(samples), 1, columns, MelSpectrum.BANDS.toLong()).use { sound ->
            tensor(longArrayOf(columns), 1).use { length ->
                encoder.run(mapOf("input_features" to sound, "input_lengths" to length)) { heard -> write(layers.associateWith { heard(it) }) }
            }
        }
    }

    private fun write(heard: Map<String, OnnxTensor>): Hearing {
        val steps = heard.values.first().info.shape[2]
        val written = ArrayList<Int>()
        var sureness = 0f
        var given = PROMPT
        var at = 0
        // What the decoder remembers of the pieces so far belongs to the results of the step before.
        var before: AutoCloseable? = null
        var memory = memories.associateWith { tensor(FloatArray(0), 1, HEADS, 0, WIDTH) }
        try {
            tensor(FloatArray(steps.toInt()), 1, 1, 1, steps).use { all ->
                while (written.size < MOST) {
                    val count = given.size
                    val results = tensor(given, 1, count.toLong()).use { ids ->
                        tensor(LongArray(count) { (at + it).toLong() }, 1, count.toLong()).use { places ->
                            decoder.keep(heard + memory + mapOf("input_ids" to ids, "position_ids" to places, "cross_bias" to all))
                        }
                    }
                    before?.close() ?: memory.values.forEach(OnnxTensor::close)
                    before = results
                    memory = memories.associateWith { results(it.replace("past_key_values", "present")) }
                    at += count
                    val scores = results("logits").floats()
                    val (piece, sure) = likeliest(scores.copyOfRange(scores.size - pieces.size.coerceAtMost(scores.size), scores.size))
                    sureness += sure
                    if (piece == END) break
                    written += piece
                    given = longArrayOf(piece.toLong())
                }
            }
        } finally {
            before?.close() ?: memory.values.forEach(OnnxTensor::close)
        }
        return Hearing(spelled(written), sureness / (written.size + 1))
    }

    private fun spelled(written: List<Int>): String {
        val bytes = ByteArrayOutputStream()
        for (id in written) {
            val piece = pieces[id]
            when {
                piece.startsWith("<|") -> Unit
                // Letters that have no piece of their own are written byte by byte.
                piece.startsWith("<0x") -> bytes.write(piece.substring(3, 5).toInt(16))
                else -> bytes.write(piece.replace('▁', ' ').toByteArray())
            }
        }
        return bytes.toString(Charsets.UTF_8.name()).trim()
    }

    override fun close() {
        encoder.close()
        decoder.close()
    }

    private companion object {
        /** Start, punctuation, word for word, English. */
        val PROMPT = longArrayOf(13_764, 7, 4, 5, 221, 62)
        const val END = 3
        const val HEADS = 4L
        const val WIDTH = 128L

        /** More than anybody says in the half minute that a turn can last. */
        const val MOST = 220

        fun pieces(files: CheckingFiles): Array<String> {
            val all = JSONObject(files.tokens.readText())
            val words = all.getJSONObject("model").getJSONObject("vocab")
            val added = all.getJSONArray("added_tokens")
            val found = HashMap<Int, String>()
            for (word in words.keys()) found[words.getInt(word)] = word
            for (i in 0 until added.length()) added.getJSONObject(i).let { found[it.getInt("id")] = it.getString("content") }
            return Array(found.keys.max() + 1) { found[it].orEmpty() }
        }
    }
}
