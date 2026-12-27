package dev.jarvis.astra63.look.figure

import android.hardware.HardwareBuffer
import android.media.Image
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceControl
import androidx.annotation.RequiresApi
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Pictures of him that the graphics chip has drawn before their time, where the phone can do that. See [Ahead]. */
internal interface Early : AutoCloseable {
    /** What the chip draws on. */
    val surface: Surface

    /** Hears of every picture that is shown, with the ms since the one before it. */
    var told: (Double) -> Unit

    /** Something is to be seen at once, as under a finger, so only a few pictures wait. */
    var quick: Boolean

    /** So many pictures were shown since [begin]. */
    val shown: Int

    /** So many pictures came later than they should have. */
    val late: AtomicInteger

    /** How many ms it takes until the next picture that is drawn can be seen. */
    val lead: Double

    /** How many more pictures may be drawn now. */
    val room: Int

    /** A picture was handed over to [surface]. */
    fun show()

    /** Somebody else has drawn him until now, or does from now on, so what is left here is old. */
    fun begin()

    companion object {
        /** From one picture to the next. */
        const val STEP_MS = 1000 / 60.0
    }
}

/**
 * Pictures of him that the graphics chip has drawn before their time. A language model on the same chip can hold it for a
 * fifth of a second, in which nothing else is drawn at all, and meanwhile these go on the screen one by one.
 *
 * Whoever draws calls [show] after each picture and asks [room] before the next one. A thread of its own puts them on
 * [layer], so that it goes on while the one that draws waits for the chip.
 *
 * @param most How many pictures may wait here.
 * @param format The one of the pictures that the chip draws.
 * @param broken Called when this phone can't do it after all, or not in this format.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class Ahead(private val layer: SurfaceControl, wide: Int, high: Int, format: Int, private val most: Int, private val broken: (Exception) -> Unit) : Early {
    private val thread = HandlerThread("Face shows", Process.THREAD_PRIORITY_URGENT_DISPLAY).apply { start() }
    private val hand = Handler(thread.looper)

    // One more is on the screen, and others leave it.
    private val reader = ImageReader.newInstance(wide, high, format, most + SPARE, HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_COMPOSER_OVERLAY)
    private val line = AheadLine<Image>(most)

    /** What was drawn and isn't seen yet, whether the chip is ready with it or not. */
    private val waits = AtomicInteger()

    /** The pictures that aren't given back to the chip yet. */
    private var held = 0
    private var due = false
    private var closed = false
    private var last = 0.0
    private val turn = Choreographer.FrameCallback(::next)

    override val surface: Surface get() = reader.surface
    @Volatile override var told: (Double) -> Unit = {}
    @Volatile override var quick = false
    @Volatile override var shown = 0
        private set
    override val late = AtomicInteger()
    override val lead get() = waits.get() * STEP_MS
    override val room get() = (if (quick) FEW else most) - waits.get()

    init {
        reader.setOnImageAvailableListener({ arrived() }, hand)
        SurfaceControl.Transaction().use { it.setFrameRate(layer, 60f, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE).apply() }
    }

    override fun show() {
        waits.incrementAndGet()
    }

    override fun begin() {
        shown = 0
        hand.post {
            trying {
                while (true) drop(line.next() ?: break)
                shown = 0
                last = 0.0
            }
        }
    }

    private fun arrived() = trying {
        while (held < most + SPARE) {
            line.add(reader.acquireNextImage() ?: break)
            held++
        }
        // The first one is all that there is to see.
        if (shown == 0) line.next()?.let(::put)
        ask()
    }

    private fun ask() {
        if (due || closed || line.size == 0) return
        due = true
        Choreographer.getInstance().postFrameCallback(turn)
    }

    private fun next(nanos: Long) {
        due = false
        trying {
            val ms = nanos / 1e6
            // A fast screen asks more often than he moves.
            if (!closed && ms - last >= STEP_MS - EARLY_MS) {
                // The chip may still be at work on it.
                val image = line.next(quick, FEW, ::drop) { it.ready }
                if (image != null) {
                    put(image)
                    val after = ms - last
                    if (last > 0) {
                        if (after - STEP_MS > LATE_MS && after < PAUSE_MS) late.incrementAndGet()
                        told(after)
                    }
                    last = ms
                }
            }
            ask()
        }
    }

    private val Image.ready get() = fence.use { !it.isValid || it.signalTime != android.hardware.SyncFence.SIGNAL_TIME_PENDING }

    private fun drop(image: Image) {
        waits.decrementAndGet()
        held--
        image.close()
    }

    private fun put(image: Image) {
        waits.decrementAndGet()
        shown++
        val buffer = checkNotNull(image.hardwareBuffer) { "A picture without a buffer" }
        image.fence.use { fence ->
            SurfaceControl.Transaction().use {
                it.setBuffer(layer, buffer, fence) { left ->
                    // The screen has the next one now, so this one can be drawn on again.
                    val posted = hand.post {
                        try {
                            if (!closed) image.setFence(left)
                        } catch (_: Exception) {
                            // Closed already.
                        }
                        image.close()
                        held--
                        if (!closed) arrived()
                    }
                    if (!posted) left.close()
                }.apply()
            }
        }
        buffer.close()
    }

    /** On this thread nobody else would catch it, and he can be shown without this. */
    private inline fun trying(work: () -> Unit) {
        if (closed) return
        try {
            work()
        } catch (error: Exception) {
            Log.w("Face", "He can't be drawn ahead", error)
            closed = true
            broken(error)
        }
    }

    override fun close() {
        val gone = CountDownLatch(1)
        hand.post {
            closed = true
            Choreographer.getInstance().removeFrameCallback(turn)
            while (true) (line.next() ?: break).close()
            reader.close()
            gone.countDown()
        }
        gone.await(1, TimeUnit.SECONDS)
        thread.quitSafely()
    }

    private companion object {
        const val STEP_MS = Early.STEP_MS
        const val FEW = 2
        const val SPARE = 4
        const val EARLY_MS = 3
        const val LATE_MS = 12
        const val PAUSE_MS = 1_000
    }
}

/** Pictures that wait for their turn. Nothing here belongs to Android, so that it can be tested. */
internal class AheadLine<T>(private val most: Int) {
    private val all = ArrayDeque<T>()
    val size get() = all.size

    fun add(one: T) {
        all += one
    }

    /**
     * The next one if it is [ready]. When it has to be [quick] and more than [few] wait, some are left out on the way, one or two
     * at a time, so that he only moves a little faster until he has caught up.
     */
    fun next(quick: Boolean = false, few: Int = most, drop: (T) -> Unit = {}, ready: (T) -> Boolean = { true }): T? {
        if (quick) repeat(if (all.size > few + 4) 2 else if (all.size > few) 1 else 0) {
            if (ready(all[1])) drop(all.removeFirst())
        }
        return all.firstOrNull()?.takeIf(ready)?.also { all.removeFirst() }
    }
}
