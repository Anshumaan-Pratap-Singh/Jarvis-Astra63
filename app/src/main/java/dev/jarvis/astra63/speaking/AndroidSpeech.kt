package dev.jarvis.astra63.speaking

import android.media.AudioFormat
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.speaking.Pronounced
import dev.jarvis.astra63.core.speaking.SpeechEngine
import dev.jarvis.astra63.core.speaking.Utterance
import dev.jarvis.astra63.core.speaking.pronounced
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow

/**
 * Takes the raw sound from the phone's own speech engine, so that Jarvis can join the pieces itself.
 * Android insists on writing the sound to a file as well. [scratch] is that file, and it is deleted each time.
 */
internal class AndroidSpeech(private val tts: TextToSpeech, private val scratch: File, private val own: () -> Map<String, String>) : SpeechEngine {
    private class Request(val out: SendChannel<Utterance>, val words: Pronounced) {
        fun close(cause: Throwable?) = out.close(cause)

        var rate = 0
        var encoding = AudioFormat.ENCODING_PCM_16BIT
        var channels = 1
        @Volatile var done = false
    }

    private val requests = ConcurrentHashMap<String, Request>()

    val listening = tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
        override fun onBeginSynthesis(id: String, sampleRate: Int, format: Int, channelCount: Int) {
            requests[id]?.run {
                rate = sampleRate
                encoding = format
                channels = channelCount.coerceAtLeast(1)
            }
        }

        override fun onAudioAvailable(id: String, sound: ByteArray) {
            requests[id]?.run { if (rate > 0) out.trySend(Utterance.Sound(samples(sound, encoding, channels), rate)) }
        }

        override fun onRangeStart(id: String, start: Int, end: Int, frame: Int) {
            requests[id]?.run { out.trySend(Utterance.Word(words.placeOf(start), frame)) }
        }

        override fun onStart(id: String) = Unit

        override fun onDone(id: String) {
            requests[id]?.run {
                done = true
                close(null)
            }
        }

        override fun onStop(id: String, interrupted: Boolean) = failed(id)
        override fun onError(id: String, code: Int) = failed(id)

        @Deprecated("Required by Android")
        override fun onError(id: String) = failed(id)

        private fun failed(id: String) {
            requests[id]?.close(PartFailure(STOPPED))
        }
    }) == TextToSpeech.SUCCESS

    override fun make(text: String): Flow<Utterance> = callbackFlow {
        val id = "jarvis-${nextId.incrementAndGet()}"
        val words = pronounced(text, scripts = false, own = own())
        requests[id] = Request(channel, words)
        scratch.parentFile?.mkdirs()
        if (tts.synthesizeToFile(words.text, null, scratch, id) != TextToSpeech.SUCCESS) close(PartFailure(STOPPED))
        awaitClose {
            if (requests.remove(id)?.done == false) tts.stop()
            scratch.delete()
        }
    }.buffer(Channel.UNLIMITED)

    private companion object {
        val nextId = AtomicLong()
        const val STOPPED = "Jarvis’s voice stopped working. The reply is on your screen."
    }
}

/** Turns an engine's sound into 16-bit samples on one channel. */
internal fun samples(sound: ByteArray, encoding: Int, channels: Int): ShortArray {
    val bytes = ByteBuffer.wrap(sound).order(ByteOrder.LITTLE_ENDIAN)
    val all = when (encoding) {
        AudioFormat.ENCODING_PCM_8BIT -> ShortArray(sound.size) { (((sound[it].toInt() and 0xff) - 128) shl 8).toShort() }
        AudioFormat.ENCODING_PCM_FLOAT -> ShortArray(sound.size / 4) { (bytes.getFloat(it * 4).coerceIn(-1f, 1f) * 32_767).toInt().toShort() }
        else -> ShortArray(sound.size / 2) { bytes.getShort(it * 2) }
    }
    if (channels == 1) return all
    return ShortArray(all.size / channels) { frame -> ((0 until channels).sumOf { all[frame * channels + it].toInt() } / channels).toShort() }
}
