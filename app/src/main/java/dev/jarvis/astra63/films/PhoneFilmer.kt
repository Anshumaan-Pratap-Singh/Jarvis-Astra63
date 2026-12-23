package dev.jarvis.astra63.films

import android.os.Process
import dev.jarvis.astra63.Processor
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.films.Caption
import dev.jarvis.astra63.core.films.Film
import dev.jarvis.astra63.core.films.Filmer
import dev.jarvis.astra63.core.films.Reel
import dev.jarvis.astra63.core.films.Said
import dev.jarvis.astra63.core.films.Script
import dev.jarvis.astra63.core.films.Studio
import dev.jarvis.astra63.core.visual.Pixels
import dev.jarvis.astra63.images.ImageStore
import dev.jarvis.astra63.images.PhonePainter
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.ForkJoinPool
import java.util.concurrent.ForkJoinWorkerThread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive

/**
 * Makes films on the phone, from images that [painter] makes.
 *
 * @param tell Says a sentence in the voice of the character on screen, or gives null when there is no voice.
 * @param letters Writes the words that lie on a film.
 */
internal class PhoneFilmer(
    private val painter: PhonePainter, private val store: ImageStore, private val tell: suspend (String) -> Said?, private val letters: () -> Letters,
) : Filmer {
    /** The film that was made last and that nobody has seen yet. */
    @Volatile private var unseen: String? = null

    /** Whether nobody has seen the film called [name] yet. Now somebody has. */
    fun premieres(name: String): Boolean = (unseen == name).also { if (it) unseen = null }

    /** How long the last film took and how long it is, in seconds, for the speed report. */
    @Volatile var last: Pair<Long, Float>? = null
        private set

    override fun unable(): String? = painter.unable("films")

    override suspend fun film(name: String, script: Script, show: (place: Int?) -> Unit) {
        val began = System.nanoTime()
        try {
            painter.work { brush, workshop ->
                val letters = letters()
                val reel = Studio(brush, workshop, together(), tell, letters::write).make(script) { place, image ->
                    store.show(name, image)
                    show(place)
                }
                show(null)
                write(name, reel) { ensureActive() }
                last = (System.nanoTime() - began) / 1_000_000_000 to reel.film.seconds
            }
            unseen = name
        } catch (stopped: CancellationException) {
            throw stopped
        } catch (failure: IllegalStateException) {
            throw PartFailure("This phone couldn’t write the film.", failure)
        }
    }

    private fun write(name: String, reel: Reel, goesOn: () -> Unit) {
        // Its frames are drawn on several cores at once, which must not take them from the character.
        val hands = ForkJoinPool(Processor.threads, { pool -> object : ForkJoinWorkerThread(pool) { override fun onStart() = Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND / 2) } }, null, false)
        try {
            hands.submit {
                store.keepFilm(name) { file -> FilmFile(reel, file).write(goesOn) }
                // What stands there until it plays is a part of it.
                val points = IntArray(reel.film.size * reel.film.size)
                reel.film.draw((POSTER * Film.RATE).toInt().coerceAtMost(reel.film.frames / 2), points)
                store.show(name, Pixels(reel.film.size, reel.film.size, points))
                store.keep(name)
            }.get()
        } catch (failure: ExecutionException) {
            // What went wrong there arrives in one or two wrappings.
            throw generateSequence<Throwable>(failure) { it.cause }.first { it !is ExecutionException && (it.javaClass != RuntimeException::class.java || it.cause == null) }
        } finally {
            hands.shutdownNow()
        }
    }

    /** How many images can be worked on at once. Each needs about 60 MB of what Android lets an app have. */
    private fun together(): Int {
        val runtime = Runtime.getRuntime()
        val free = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())
        return ((free - 100_000_000L) / 60_000_000L).toInt().coerceIn(1, 4)
    }

    private companion object {
        /** The film has become bright by then. */
        const val POSTER = 1f
    }
}
