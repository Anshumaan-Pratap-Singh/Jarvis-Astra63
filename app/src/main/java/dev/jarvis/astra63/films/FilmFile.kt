package dev.jarvis.astra63.films

import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import dev.jarvis.astra63.core.films.Film
import dev.jarvis.astra63.core.films.Reel
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.stream.IntStream

/** Writes a film into an MP4 file with the phone's own encoders. */
internal class FilmFile(private val reel: Reel, private val file: File) {
    /** One piece of finished sound or picture. */
    private class Piece(val bytes: ByteBuffer, val info: MediaCodec.BufferInfo)

    private val film = reel.film

    /** Returns once the film is written. [goesOn] is asked before every frame and stops the work by throwing. */
    @Throws(IOException::class)
    fun write(goesOn: () -> Unit) {
        val sound = ArrayList<Piece>()
        // The sound is small, so it waits in memory. The file can't be begun before both of them have said what they are.
        val soundFormat = encode(
            MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, Reel.RATE, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 160_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, SOUND_PIECE * 2)
            },
            give = { encoder, buffer, turn -> samples(encoder, buffer, turn) }, begins = {}, take = { sound += it },
        )
        val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            var pictures = -1
            var sounds = -1
            var next = 0
            fun soundUntil(timeUs: Long) {
                while (next < sound.size && sound[next].info.presentationTimeUs <= timeUs) sound[next++].let { muxer.writeSampleData(sounds, it.bytes, it.info) }
            }
            encode(
                MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, film.size, film.size).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                    setInteger(MediaFormat.KEY_BIT_RATE, 5_000_000)
                    setInteger(MediaFormat.KEY_FRAME_RATE, Film.RATE)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                    setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
                    setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
                    setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
                },
                give = { encoder, buffer, turn -> goesOn(); frame(encoder, buffer, turn) },
                begins = { format ->
                    pictures = muxer.addTrack(format)
                    sounds = muxer.addTrack(soundFormat)
                    muxer.start()
                },
                take = { piece ->
                    soundUntil(piece.info.presentationTimeUs)
                    muxer.writeSampleData(pictures, piece.bytes, piece.info)
                },
            )
            soundUntil(Long.MAX_VALUE)
            muxer.stop()
        } finally {
            muxer.release()
        }
    }

    /**
     * Runs one encoder to its end and returns what it made.
     *
     * @param give Fills the next buffer, or returns false when there is nothing more.
     * @param begins Hears what is being made, before the first piece.
     */
    private fun encode(format: MediaFormat, give: (MediaCodec, Int, Int) -> Boolean, begins: (MediaFormat) -> Unit, take: (Piece) -> Unit): MediaFormat {
        val encoder = MediaCodec.createEncoderByType(checkNotNull(format.getString(MediaFormat.KEY_MIME)))
        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            var made: MediaFormat? = null
            var turn = 0
            var given = false
            val info = MediaCodec.BufferInfo()
            while (true) {
                if (!given) encoder.dequeueInputBuffer(if (turn == 0) WAIT_US else 0).takeIf { it >= 0 }?.let { buffer ->
                    if (!give(encoder, buffer, turn++)) {
                        given = true
                        encoder.queueInputBuffer(buffer, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    }
                }
                val at = encoder.dequeueOutputBuffer(info, WAIT_US)
                if (at == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) made = encoder.outputFormat.also(begins)
                if (at < 0) continue
                // What the encoder is set to is in its format already.
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    val bytes = checkNotNull(encoder.getOutputBuffer(at)).apply { position(info.offset); limit(info.offset + info.size) }
                    val own = ByteBuffer.allocateDirect(info.size).apply { put(bytes); flip() }
                    take(Piece(own, MediaCodec.BufferInfo().apply { set(0, info.size, info.presentationTimeUs, info.flags) }))
                }
                encoder.releaseOutputBuffer(at, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return checkNotNull(made)
            }
        } finally {
            encoder.release()
        }
    }

    private fun samples(encoder: MediaCodec, buffer: Int, turn: Int): Boolean {
        val from = turn * SOUND_PIECE / 2
        if (from >= reel.sound.size) return false
        val count = minOf(SOUND_PIECE / 2, reel.sound.size - from)
        checkNotNull(encoder.getInputBuffer(buffer)).apply { clear() }.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer().put(reel.sound, from, count)
        encoder.queueInputBuffer(buffer, 0, count * 2, from / 2 * 1_000_000L / Reel.RATE, 0)
        return true
    }

    private val points = IntArray(film.size * film.size)

    private fun frame(encoder: MediaCodec, buffer: Int, turn: Int): Boolean {
        if (turn >= film.frames) return false
        film.draw(turn, points)
        fill(checkNotNull(encoder.getInputImage(buffer)))
        encoder.queueInputBuffer(buffer, 0, film.size * film.size * 3 / 2, turn * 1_000_000L / Film.RATE, 0)
        return true
    }

    /** Brightness for every point and colour for every four, as BT.709 has them. */
    private fun fill(image: Image) {
        val size = film.size
        val (bright, blue, red) = image.planes
        fun rows(count: Int, act: (Int) -> Unit) = IntStream.range(0, count).parallel().forEach(act)
        rows(size) { y ->
            val row = ByteArray(size) { x ->
                val colour = points[y * size + x]
                (16.5f + 0.1826f * (colour shr 16 and 255) + 0.6142f * (colour shr 8 and 255) + 0.0620f * (colour and 255)).toInt().toByte()
            }
            val into = bright.buffer.duplicate()
            if (bright.pixelStride == 1) into.apply { position(y * bright.rowStride) }.put(row) else for (x in row.indices) into.put(y * bright.rowStride + x * bright.pixelStride, row[x])
        }
        rows(size / 2) { y ->
            val blues = blue.buffer.duplicate()
            val reds = red.buffer.duplicate()
            for (x in 0 until size / 2) {
                var r = 0
                var g = 0
                var b = 0
                for (at in intArrayOf(0, 1, size, size + 1)) points[2 * y * size + 2 * x + at].let { r += it shr 16 and 255; g += it shr 8 and 255; b += it and 255 }
                blues.put(y * blue.rowStride + x * blue.pixelStride, (128.5f + (-0.1006f * r - 0.3386f * g + 0.4392f * b) / 4).toInt().toByte())
                reds.put(y * red.rowStride + x * red.pixelStride, (128.5f + (0.4392f * r - 0.3989f * g - 0.0403f * b) / 4).toInt().toByte())
            }
        }
    }

    private companion object {
        const val WAIT_US = 10_000L

        /** So many bytes of sound go into the encoder at once. */
        const val SOUND_PIECE = 8_192
    }
}
