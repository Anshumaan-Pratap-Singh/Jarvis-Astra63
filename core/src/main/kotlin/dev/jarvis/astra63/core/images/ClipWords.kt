package dev.jarvis.astra63.core.images

import com.google.gson.stream.JsonReader
import java.io.File
import java.text.Normalizer

/**
 * Turns a description into the numbers that the image model reads. It learned its words with OpenAI's CLIP, which cuts
 * them into pieces: it starts with single letters and joins the pair that was the most common in its training first.
 *
 * @property numbers The number of each piece. A piece that ends a word ends in `</w>`.
 * @property ranks How early each pair, written with a space between, is joined.
 */
class ClipWords(private val numbers: Map<String, Int>, private val ranks: Map<String, Int>) {
    /** [LENGTH] numbers. What is longer loses its end. */
    fun read(description: String): LongArray {
        val text = Normalizer.normalize(description, Normalizer.Form.NFC).trim().lowercase()
        val out = LongArray(LENGTH)
        out[0] = BEGIN
        var n = 1
        for (word in WORD.findAll(text)) for (piece in pieces(word.value)) {
            if (n == LENGTH - 1) break
            // The model that this one was made from uses the exclamation mark to fill up, and it has the number 0.
            out[n++] = (if (piece == "!</w>" || piece == "!") 0 else numbers[piece] ?: continue).toLong()
        }
        out[n] = END
        return out
    }

    private fun pieces(word: String): List<String> {
        if (word.all { it == '!' }) return word.map { "!" }
        val parts = word.encodeToByteArray().mapTo(ArrayList()) { LETTERS[it.toInt() and 255].toString() }
        parts[parts.size - 1] = parts.last() + "</w>"
        while (parts.size > 1) {
            val first = (0 until parts.size - 1).minBy { ranks["${parts[it]} ${parts[it + 1]}"] ?: Int.MAX_VALUE }
            val (left, right) = parts[first] to parts[first + 1]
            if ("$left $right" !in ranks) break
            var at = first
            while (at < parts.size - 1) {
                if (parts[at] == left && parts[at + 1] == right) {
                    parts[at] = left + right
                    parts.removeAt(at + 1)
                }
                at++
            }
        }
        return parts
    }

    companion object {
        const val LENGTH = 77
        private const val BEGIN = 49_406L
        private const val END = 49_407L
        private val WORD = Regex("""'s|'t|'re|'ve|'m|'ll|'d|\p{L}+|\p{N}|!+|[^\s\p{L}\p{N}!]+""")

        /** A letter for each of the 256 bytes, so that every text can be written with letters that can be seen. */
        private val LETTERS = CharArray(256).also { letters ->
            val seen = (33..126) + (161..172) + (174..255)
            var more = 256
            for (byte in 0..255) letters[byte] = if (byte in seen) byte.toChar() else (more++).toChar()
        }

        /** Reads the list of pieces that comes with the model. */
        fun from(file: File): ClipWords {
            val numbers = HashMap<String, Int>(100_000)
            val ranks = HashMap<String, Int>(100_000)
            JsonReader(file.bufferedReader()).use { json ->
                json.beginObject()
                while (json.hasNext()) when (json.nextName()) {
                    "vocab" -> {
                        json.beginObject()
                        while (json.hasNext()) numbers[json.nextName()] = json.nextInt()
                        json.endObject()
                    }
                    "merges" -> {
                        json.beginArray()
                        while (json.hasNext()) ranks[json.nextString()] = ranks.size
                        json.endArray()
                    }
                    else -> json.skipValue()
                }
                json.endObject()
            }
            return ClipWords(numbers, ranks)
        }
    }
}
