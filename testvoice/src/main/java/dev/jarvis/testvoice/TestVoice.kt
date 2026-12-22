package dev.jarvis.testvoice

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.speech.tts.Voice
import android.util.Log
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

private const val RATE = 22_050
private const val LETTER_MS = 60
private const val EDGE_MS = 200

/**
 * Hums each letter for a fixed time, with silence before and after, as real voices have.
 * It logs what it is asked to say, so that a test can see when Jarvis started to speak.
 */
class TestVoice : TextToSpeechService() {
    @Volatile private var stopped = false

    override fun onIsLanguageAvailable(lang: String?, country: String?, variant: String?) =
        if (lang == "eng" || lang == "en") TextToSpeech.LANG_COUNTRY_AVAILABLE else TextToSpeech.LANG_NOT_SUPPORTED

    override fun onGetLanguage() = arrayOf("eng", "GBR", "")
    override fun onLoadLanguage(lang: String?, country: String?, variant: String?) = onIsLanguageAvailable(lang, country, variant)
    override fun onGetVoices() = listOf(Voice(NAME, Locale.UK, Voice.QUALITY_HIGH, Voice.LATENCY_LOW, false, emptySet()))
    override fun onIsValidVoiceName(name: String?) = if (name == NAME) TextToSpeech.SUCCESS else TextToSpeech.ERROR
    override fun onLoadVoice(name: String?) = onIsValidVoiceName(name)
    override fun onGetDefaultVoiceNameFor(lang: String?, country: String?, variant: String?) = NAME

    override fun onStop() {
        stopped = true
        Log.i(TAG, "stop")
    }

    override fun onSynthesizeText(request: SynthesisRequest, callback: SynthesisCallback) {
        stopped = false
        val text = request.charSequenceText.toString()
        Log.i(TAG, "say $text")
        if (callback.start(RATE, AudioFormat.ENCODING_PCM_16BIT, 1) != TextToSpeech.SUCCESS) return
        val edge = ByteArray(RATE * EDGE_MS / 1000 * 2)
        val letter = RATE * LETTER_MS / 1000
        val hum = ByteArray(letter * 2).also {
            for (i in 0 until letter) {
                val sample = (9_000 * sin(2 * PI * 180 * i / RATE)).toInt()
                it[i * 2] = sample.toByte()
                it[i * 2 + 1] = (sample shr 8).toByte()
            }
        }
        send(callback, edge)
        text.forEachIndexed { index, _ ->
            if (stopped) return
            if (index == 0 || text[index - 1] == ' ') {
                val end = text.indexOf(' ', index).let { if (it < 0) text.length else it }
                callback.rangeStart(edge.size / 2 + index * letter, index, end)
            }
            send(callback, hum)
        }
        send(callback, edge)
        callback.done()
    }

    private fun send(callback: SynthesisCallback, sound: ByteArray) {
        for (from in sound.indices step callback.maxBufferSize) {
            callback.audioAvailable(sound, from, minOf(callback.maxBufferSize, sound.size - from))
        }
    }

    private companion object {
        const val NAME = "en-gb-test-male"
        const val TAG = "TestVoice"
    }
}
