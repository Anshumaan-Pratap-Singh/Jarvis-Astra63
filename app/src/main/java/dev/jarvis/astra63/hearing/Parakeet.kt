package dev.jarvis.astra63.hearing

import ai.onnxruntime.OnnxTensor
import dev.jarvis.astra63.core.hearing.Hearing
import dev.jarvis.astra63.core.hearing.HearingModel
import dev.jarvis.astra63.core.hearing.MelSpectrum
import dev.jarvis.astra63.core.hearing.SecondHearingFiles

/**
 * NVIDIA's Parakeet, a transducer: it goes through the turn in steps of 80 ms and writes as many pieces of words at each as
 * it hears there. Unlike the same model in sherpa-onnx it says how sure it is.
 */
internal class Parakeet(files: SecondHearingFiles, threads: Int) : HearingModel, AutoCloseable {
    private val pieces = files.tokens.readLines().filter { ' ' in it }.associate { it.substringAfterLast(' ').toInt() to it.substringBeforeLast(' ') }
    private val nothing = pieces.keys.max()
    private val encoder = OnnxModel(files.encoder, threads)
    private val decoder = OnnxModel(files.decoder, 1)
    private val joiner = OnnxModel(files.joiner, 1)

    /** What the model makes of the pieces so far. */
    private class Past(val next: FloatArray, val hidden: FloatArray, val cell: FloatArray)

    override fun hear(samples: FloatArray): Hearing {
        val columns = MelSpectrum.columns(samples.size)
        val bands = byBand(MelSpectrum.of(samples), columns)
        val (heard, steps) = tensor(bands, 1, MelSpectrum.BANDS.toLong(), columns.toLong()).use { sound ->
            tensor(longArrayOf(columns.toLong()), 1).use { length ->
                encoder.run(mapOf("audio_signal" to sound, "length" to length)) { it("outputs").floats() to it("encoded_lengths").longBuffer.get().toInt() }
            }
        }
        val stride = heard.size / WIDTH
        val text = StringBuilder()
        var sureness = 0f
        var written = 0
        var past = remember(nothing, Past(FloatArray(0), FloatArray(MEMORY), FloatArray(MEMORY)))
        val moment = FloatArray(WIDTH)
        for (step in 0 until steps) {
            for (i in 0 until WIDTH) moment[i] = heard[i * stride + step]
            for (i in 0 until MOST_AT_ONCE) {
                val (piece, sure) = likeliest(join(moment, past.next))
                if (piece == nothing) break
                text.append(pieces[piece].orEmpty())
                sureness += sure
                written++
                past = remember(piece, past)
            }
        }
        return Hearing(text.toString().replace('▁', ' ').trim(), if (written == 0) UNSURE else sureness / written)
    }

    private fun remember(piece: Int, past: Past): Past {
        val given = decoder.takes.zip(
            listOf<OnnxTensor>(tensor(intArrayOf(piece), 1, 1), tensor(intArrayOf(1), 1), tensor(past.hidden, 2, 1, WIDE), tensor(past.cell, 2, 1, WIDE)),
        ).toMap()
        try {
            return decoder.run(given) { results -> results.toList().let { Past((it[0].value as OnnxTensor).floats(), (it[2].value as OnnxTensor).floats(), (it[3].value as OnnxTensor).floats()) } }
        } finally {
            given.values.forEach(OnnxTensor::close)
        }
    }

    private fun join(moment: FloatArray, next: FloatArray): FloatArray = tensor(moment, 1, WIDTH.toLong(), 1).use { sound ->
        tensor(next, 1, WIDE, 1).use { words -> joiner.run(mapOf("encoder_outputs" to sound, "decoder_outputs" to words)) { it("outputs").floats() } }
    }

    private fun byBand(mel: FloatArray, columns: Int) = FloatArray(mel.size).also {
        for (column in 0 until columns) for (band in 0 until MelSpectrum.BANDS) it[band * columns + column] = mel[column * MelSpectrum.BANDS + band]
    }

    override fun close() {
        encoder.close()
        decoder.close()
        joiner.close()
    }

    private companion object {
        const val WIDTH = 1_024
        const val WIDE = 640L
        const val MEMORY = 2 * 640
        const val MOST_AT_ONCE = 10
        const val UNSURE = -9f
    }
}
