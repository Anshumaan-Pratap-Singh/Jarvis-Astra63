package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Voice
import dev.jarvis.astra63.core.speaking.Manner
import dev.jarvis.astra63.core.speaking.Mouth
import dev.jarvis.astra63.core.speaking.Narrator
import dev.jarvis.astra63.core.speaking.VoiceFiles
import dev.jarvis.astra63.droid.util.Log
import dev.jarvis.astra63.speaking.OwnTalker
import dev.jarvis.astra63.speaking.PcSpeaker
import dev.jarvis.astra63.speaking.TooSlow
import java.awt.Toolkit
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Which files the voices have, who of them speaks, and how fast. */
internal class HowToSpeak(val files: VoiceFiles, val manner: Manner, val speed: Float)

/** Reads replies aloud with the voices of the three, which the processor makes while the language model still writes. */
internal class PcVoice(private val how: (who: String?) -> HowToSpeak?) : Voice, AutoCloseable {
    private val turn = Mutex()

    /** Only one of them is loaded at a time. */
    private val door = Mutex()
    private val loudness = MutableStateFlow(0f)

    /** From 0 to 1 while he speaks, and otherwise 0. */
    val level = loudness.asStateFlow()

    /** The shape of his mouth, and the look on his face, while he speaks. */
    val mouth = Mouth()

    @Volatile private var talker: OwnTalker? = null

    /** Why he can't speak on this PC, for the owner to read, or null. The next start tries again. */
    @Volatile var problem: String? = null
        private set

    fun forgive() {
        problem = null
    }

    /** Loads the voice ahead of the first reply, because that takes a few seconds. */
    suspend fun prepare() {
        connect(null)
    }

    // Away from the thread that draws the window, or every busy moment there would be a pause in the speech.
    override suspend fun speak(text: Flow<String>, onSpoken: (Int) -> Unit, who: String?) = withContext(Dispatchers.Default) {
        turn.withLock {
            val talker = connect(who)
            talker.begin()
            try {
                Narrator(talker, ::PcSpeaker, mouth = mouth).speak(text, onSpoken) { loudness.value = it }
            } catch (failure: PartFailure) {
                // These failures never contain what was said.
                Log.w("Voice", "He stopped speaking", failure)
                close()
                throw failure
            }
            Unit
        }
    }

    override suspend fun tone() = Toolkit.getDefaultToolkit().beep()

    /** Frees the memory. The next reply loads the voice again. */
    override fun close() {
        talker?.close()
        talker = null
    }

    private suspend fun connect(who: String?): OwnTalker = door.withLock {
        problem?.let { throw PartFailure(it) }
        val how = how(who) ?: throw PartFailure("My voices aren’t on this PC yet.")
        talker?.let { if (it.use(how.manner, how.speed)) return@withLock it }
        close()
        try {
            OwnTalker.start(how.files, how.manner, how.speed, OwnTalker.BEST_STEPS, own = { emptyMap() }).also { talker = it }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w("Voice", "The voices didn't start", failure)
            val says = if (failure is TooSlow) "This PC makes my voice at only ${"%.1f".format(Locale.UK, failure.pace)} times the speed of speech, so I would stutter."
            else "My voices couldn’t start on this PC. More about it is in problems.txt."
            problem = says
            throw PartFailure(says, failure)
        }
    }
}
