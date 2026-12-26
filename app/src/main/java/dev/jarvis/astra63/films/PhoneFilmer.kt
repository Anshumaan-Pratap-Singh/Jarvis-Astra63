package dev.jarvis.astra63.films

import android.app.Application
import android.os.Process
import dev.jarvis.astra63.Processor
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Speech
import dev.jarvis.astra63.core.films.Course
import dev.jarvis.astra63.core.films.Drawn
import dev.jarvis.astra63.core.films.Film
import dev.jarvis.astra63.core.films.Filmer
import dev.jarvis.astra63.core.films.Footage
import dev.jarvis.astra63.core.films.Reel
import dev.jarvis.astra63.core.films.Script
import dev.jarvis.astra63.core.films.Studio
import dev.jarvis.astra63.core.films.reelOf
import dev.jarvis.astra63.core.films.secondsToRead
import dev.jarvis.astra63.core.looks.Looks
import dev.jarvis.astra63.core.visual.Pixels
import dev.jarvis.astra63.images.ImageStore
import dev.jarvis.astra63.images.PhonePainter
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.figures
import dev.jarvis.astra63.look.room
import dev.jarvis.astra63.speaking.JarvisVoice
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.ForkJoinPool
import java.util.concurrent.ForkJoinWorkerThread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Makes films on the phone: from images that [painter] makes, of drawings, and of the characters.
 *
 * @param voice Tells what there is to tell.
 * @param looks How each of the characters looks.
 * @param who The one on the screen, whose colours a film of a drawing has.
 */
internal class PhoneFilmer(
    private val app: Application, private val painter: PhonePainter, private val store: ImageStore, private val voice: JarvisVoice, private val looks: Looks, private val who: () -> Persona,
) : Filmer {
    /** The film that was made last and that nobody has seen yet. */
    @Volatile private var unseen: String? = null

    /** Whether nobody has seen the film called [name] yet. Now somebody has. */
    fun premieres(name: String): Boolean = (unseen == name).also { if (it) unseen = null }

    /** How long the last film took and how long it is, in seconds, for the speed report. */
    @Volatile var last: Pair<Long, Float>? = null
        private set

    override fun unable(): String? = painter.unable("films")

    override suspend fun film(name: String, script: Script, show: (place: Int?) -> Unit) = making(name) {
        lateinit var made: Footage
        painter.work { brush, workshop ->
            val letters = Letterer(app)
            val reel = Studio(brush, workshop, together(), voice::record, letters::write).make(script) { place, image ->
                store.show(name, image)
                show(place)
            }
            show(null)
            write(name, reel, poster = 1f) {}
            made = reel.film
        }
        made
    }

    override suspend fun film(name: String, drawing: Drawn, show: (percent: Int) -> Unit) {
        making(name) {
            val said = drawing.told?.let { voice.record(it) }
            val footage = DrawnFootage(app, drawing, said?.seconds ?: drawing.told?.let(::secondsToRead) ?: 0f, who().let { it.room(looks.of(it.name)) })
            val heard = if (footage.tells && said != null) listOf(Course.BEFORE to said) else emptyList()
            write(name, reelOf(footage, heard, seed = name.hashCode().toLong(), music = true), poster = 4f, show = show)
            footage
        }
    }

    override suspend fun film(name: String, speeches: List<Speech>, show: (percent: Int) -> Unit): Boolean {
        val parts = speeches.map { speech ->
            val who = Persona.valueOf(speech.who)
            Part(who, looks.of(speech.who), speech.text, voice.recite(speech.who, speech.text) ?: return false)
        }
        making(name) {
            val portraits = Portraits(figures(app), parts, Processor.threads, write = Letterer(app, Portraits.SIZE)::write)
            write(name, reelOf(portraits, portraits.said, seed = 0, music = false), poster = 1.2f, portraits::close, show)
            portraits
        }
        return true
    }

    /** Does the [work] that makes the film called [name]. */
    private suspend fun making(name: String, work: suspend CoroutineScope.() -> Footage) = withContext(Dispatchers.Default) {
        val began = System.nanoTime()
        try {
            val film = work()
            last = (System.nanoTime() - began) / 1_000_000_000 to film.seconds
            unseen = name
        } catch (stopped: CancellationException) {
            throw stopped
        } catch (failure: IOException) {
            throw PartFailure("I couldn’t save it. Free some storage and try again.", failure)
        } catch (failure: IllegalStateException) {
            throw PartFailure(FAILED, failure)
        } catch (failure: LinkageError) {
            throw PartFailure(FAILED, failure)
        } catch (failure: OutOfMemoryError) {
            throw PartFailure("There isn’t enough free memory for the film. Close other apps and try again.", failure)
        }
    }

    /**
     * Writes the film called [name], and keeps it.
     *
     * @param poster The second that stands for the whole film until it plays.
     * @param close Is called at the end by the thread that has drawn the film.
     * @param show Is called with how much of it is done, in percent, each time there is more of it to see.
     */
    private fun CoroutineScope.write(name: String, reel: Reel, poster: Float, close: () -> Unit = {}, show: (percent: Int) -> Unit) {
        // Its frames are drawn on several cores at once, which must not take them from the character.
        val hands = ForkJoinPool(Processor.threads, { pool -> object : ForkJoinWorkerThread(pool) { override fun onStart() = Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND / 2) } }, null, false)
        try {
            hands.submit {
                try {
                    val watched = Watched(name, reel.film, (poster * Film.RATE).toInt(), show)
                    store.keepFilm(name) { file -> FilmFile(Reel(watched, reel.sound), file).write { ensureActive() } }
                    store.show(name, checkNotNull(watched.poster))
                    store.keep(name)
                } finally {
                    close()
                }
            }.get()
        } catch (failure: ExecutionException) {
            // What went wrong there arrives in one or two wrappings.
            throw generateSequence<Throwable>(failure) { it.cause }.first { it !is ExecutionException && (it.javaClass != RuntimeException::class.java || it.cause == null) }
        } finally {
            hands.shutdownNow()
        }
    }

    /** Shows now and then how far the film called [name] has come while it is written. */
    private inner class Watched(private val name: String, private val film: Footage, best: Int, private val show: (percent: Int) -> Unit) : Footage by film {
        private val best = best.coerceAtMost(film.frames / 2)
        private var told = 0

        var poster: Pixels? = null
            private set

        override fun draw(frame: Int, into: IntArray) {
            film.draw(frame, into)
            val percent = frame * 100 / film.frames
            if (frame != best && percent < told + STEP) return
            val image = Pixels(film.size, film.size, into.copyOf())
            if (frame == best) poster = image
            if (percent < told + STEP) return
            told = percent
            store.show(name, image)
            show(percent)
        }
    }

    /** How many images can be worked on at once. Each needs about 60 MB of what Android lets an app have. */
    private fun together(): Int {
        val runtime = Runtime.getRuntime()
        val free = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())
        return ((free - 100_000_000L) / 60_000_000L).toInt().coerceIn(1, 4)
    }

    private companion object {
        /** So many percent have to be done before there is something new to show. */
        const val STEP = 5
        const val FAILED = "This phone couldn’t write the film."
    }
}
