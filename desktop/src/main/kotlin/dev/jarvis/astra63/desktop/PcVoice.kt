package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Voice
import dev.jarvis.astra63.core.speaking.Manner
import dev.jarvis.astra63.core.speaking.Mouth
import dev.jarvis.astra63.core.speaking.Narrator
import dev.jarvis.astra63.core.speaking.SaidBefore
import dev.jarvis.astra63.core.speaking.VoiceFiles
import dev.jarvis.astra63.droid.util.Log
import dev.jarvis.astra63.speaking.OwnTalker
import dev.jarvis.astra63.speaking.PcSpeaker
import dev.jarvis.astra63.speaking.TooSlow
import java.awt.Toolkit
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Which files the voices have, who of them speaks, and how fast. */
internal class HowToSpeak(val files: VoiceFiles, val manner: Manner, val speed: Float)

/**
 * Reads replies aloud with the voices of the three, which the processor makes while the language model still writes.
 *
 * @param prepared Where he keeps what he finds out about this PC, and a quicker copy of the voices.
 * @param sayings How the owner wants words to be said.
 */
internal class PcVoice(prepared: File, private val sayings: () -> Map<String, String>, private val how: (who: String?) -> HowToSpeak?) : Voice, AutoCloseable {
    private val quick = File(prepared, "voice-quick.onnx")
    private val before = File(prepared, "voice")
    private val choice = File(prepared, "voice-choice")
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
            var written = false
            try {
                Narrator(talker, ::PcSpeaker, mouth = mouth).speak(text.onEach { if (it.isNotBlank()) written = true }, onSpoken) { loudness.value = it }
            } catch (failure: PartFailure) {
                // Before a debate comes a part without a word, and the others still have something to say.
                if (!written) return@withLock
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
        start(how).also { talker = it }
    }

    private suspend fun start(how: HowToSpeak): OwnTalker = withContext(Dispatchers.IO) {
        val chosen = try { choice.readText().split(' ').takeIf { it[0] == Jarvis.version }?.last() } catch (_: IOException) { null }
        var failure: Exception? = null
        suspend fun tried(files: VoiceFiles) = try {
            val known = SaidBefore(File(before, files.vectorEstimator.name), "${Jarvis.version} ${files.vectorEstimator.length()}")
            OwnTalker.start(files, how.manner, how.speed, OwnTalker.BEST_STEPS, sayings, known)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (problem: Exception) {
            Log.w("Voice", "The voices didn't start", problem)
            failure = problem
            null
        }

        val quicker = if (chosen == PLAIN) null else tried(how.files.quick(quick))
        if (quicker != null && (chosen != null || quicker.pace >= PLENTY)) return@withContext quicker
        // The copy is made for newer processors. An old one may be better off with the files as they were downloaded, so both are timed once.
        val plain = tried(how.files)
        if (quicker != null || plain != null) {
            val best = listOfNotNull(quicker, plain).maxBy { it.pace }
            Log.i("Voice", "The quicker copy: ${quicker?.pace}, the download: ${plain?.pace} times the speed of speech")
            listOfNotNull(quicker, plain).filter { it !== best }.forEach { it.close() }
            try { choice.writeText("${Jarvis.version} ${if (best === plain) PLAIN else QUICK}") } catch (_: IOException) { }
            return@withContext best
        }
        val says = (failure as? TooSlow)?.let { "This PC makes my voice at only ${"%.1f".format(Locale.UK, it.pace)} times the speed of speech, so I would stutter." }
            ?: "My voices couldn’t start on this PC. More about it is in problems.txt."
        problem = says
        throw PartFailure(says, failure)
    }

    /** Removes the quicker copy, once the voices themselves are gone. */
    fun forget() {
        quick.delete()
        before.deleteRecursively()
        choice.delete()
    }

    private companion object {
        const val QUICK = "quick"
        const val PLAIN = "plain"

        /** So many times the speed of speech is enough, whichever files are faster. */
        const val PLENTY = 4f
    }
}
