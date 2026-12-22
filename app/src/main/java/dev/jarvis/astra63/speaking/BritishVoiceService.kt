package dev.jarvis.astra63.speaking

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import com.google.mediapipe.tasks.audio.texttospeech.SynthesisOptions
import com.google.mediapipe.tasks.audio.texttospeech.TextToSpeech
import com.google.mediapipe.tasks.audio.texttospeech.TextToSpeechOptions
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import dev.jarvis.astra63.core.speaking.SpeechWriter
import dev.jarvis.astra63.core.speaking.Utterance
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Jarvis's own voice, in a process of its own. Its engine is native code that can crash on some phones, and there it
 * takes only this process with it. [BritishTalker] is the other side.
 */
class BritishVoiceService : Service() {
    /** What a loaded engine was made for. */
    private data class Setting(val model: String, val speaker: String, val speed: Float, val gpu: Boolean)

    private class Loaded(val setting: Setting, val engine: TextToSpeech, val pace: Float)

    private val work = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val turn = Mutex()
    private var loaded: Loaded? = null

    override fun onBind(intent: Intent) = Messenger(Handler(Looper.getMainLooper()) { answer(it); true }).binder

    /** Loads the voice if it isn't, then says the text, if there is any. */
    private fun answer(message: Message) {
        val asked = message.data
        @Suppress("DEPRECATION") val pipe = asked.getParcelable<ParcelFileDescriptor>(PIPE) ?: return
        val setting = Setting(
            asked.getString(MODEL).orEmpty(), asked.getString(SPEAKER).orEmpty(), asked.getFloat(SPEED), asked.getBoolean(GPU),
        )
        val text = asked.getString(TEXT)
        work.launch {
            try {
                DataOutputStream(ParcelFileDescriptor.AutoCloseOutputStream(pipe).buffered()).use { output ->
                    turn.withLock {
                        val voice = load(setting)
                        val writer = SpeechWriter(output)
                        writer.ready(voice.pace)
                        if (text != null) say(voice, text, writer)
                        writer.done()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                // Jarvis stopped listening, so the rest isn't needed.
            } catch (_: Exception) {
                // The pipe ends without "done", which tells Jarvis that the voice failed.
            } catch (_: LinkageError) {
                // The engine only supports 64-bit ARM phones.
            }
        }
    }

    private fun load(setting: Setting): Loaded {
        loaded?.let { if (it.setting == setting) return it }
        release()
        val engine = TextToSpeech.create(
            TextToSpeechOptions(
                BaseOptions.builder().setModelAssetPath(setting.model).setDelegate(if (setting.gpu) Delegate.GPU else Delegate.CPU).build(),
                setting.speaker, LOCALE, setting.speed, 0, File(cacheDir, "voice").also { it.mkdirs() }.absolutePath,
            )
        )
        try {
            // The first use is slow while the phone prepares its graphics chip, so get it out of the way.
            engine.synthesize("Ready.", SynthesisOptions(setting.speaker, LOCALE))
            val started = System.nanoTime()
            val sound = engine.synthesize("The kettle is on, and the tea will be ready soon.", SynthesisOptions(setting.speaker, LOCALE))
            return Loaded(setting, engine, sound.durationSeconds / ((System.nanoTime() - started) / 1e9f)).also { loaded = it }
        } catch (error: Exception) {
            engine.close()
            throw error
        }
    }

    private suspend fun say(voice: Loaded, text: String, writer: SpeechWriter) {
        var before = 0
        voice.engine.synthesizeStream(text, SynthesisOptions(voice.setting.speaker, LOCALE)).collect { chunk ->
            for (word in chunk.wordTimestamps) {
                val at = (word.startSec * chunk.sampleRateHz).toInt()
                // Times may count from the start of this chunk or of the whole text.
                writer.say(Utterance.Word(word.startChar, if (at < before) before + at else at))
            }
            val samples = ShortArray(chunk.samples.size) { (chunk.samples[it].coerceIn(-1f, 1f) * 32_767).toInt().toShort() }
            writer.say(Utterance.Sound(samples, chunk.sampleRateHz))
            before += samples.size
        }
    }

    private fun release() {
        val old = loaded
        loaded = null
        old?.engine?.close()
    }

    override fun onDestroy() {
        work.cancel()
        // Wait for the engine to finish what it is doing. Closing it frees most of the voice's memory.
        CoroutineScope(Dispatchers.IO).launch { turn.withLock { release() } }
        super.onDestroy()
    }

    internal companion object {
        const val PIPE = "pipe"
        const val MODEL = "model"
        const val SPEAKER = "speaker"
        const val SPEED = "speed"
        const val GPU = "gpu"
        const val TEXT = "text"
        private const val LOCALE = "en-GB"
    }
}
