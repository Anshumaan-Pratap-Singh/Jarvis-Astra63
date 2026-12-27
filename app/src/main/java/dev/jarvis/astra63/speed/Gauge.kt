package dev.jarvis.astra63.speed

import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.view.FrameMetrics
import dev.jarvis.astra63.core.Frames
import dev.jarvis.astra63.core.Stretch
import dev.jarvis.astra63.look.FrameCount
import dev.jarvis.astra63.look.Pace
import dev.jarvis.astra63.look.figure.ChipClock
import java.io.File
import java.io.IOException
import kotlin.math.min

/** Watches every picture that the app draws, and what the phone does for it, from [start] to [stop]. */
internal class Gauge {
    private class Tally {
        val gaps = ArrayList<Double>()
        val works = ArrayList<Double>()
        val late = ArrayList<Boolean>()
    }

    private var ball = Tally()
    private var page = Tally()
    private var onProcessor = 0
    private var before = 0L
    private var pageChip = 0.0
    private var began = 0L
    private var worked = 0L
    private val busy = ArrayList<Double>()

    /** Which threads worked how long since [begin], in hundredths of a second. */
    private var threads = emptyMap<String, Long>()

    fun begin() {
        threads = threads()
    }

    @Synchronized fun start() {
        ball = Tally()
        page = Tally()
        onProcessor = 0
        before = 0
        pageChip = 0.0
        busy.clear()
        ChipClock.start()
        worked = Process.getElapsedCpuTime()
        began = SystemClock.elapsedRealtime()
        Pace.log = ::drew
        FrameCount.log = ::showed
    }

    /** Call this a few times a second. */
    @Synchronized fun look() {
        chipLoad()?.let(busy::add)
    }

    /** @param shared The language model may have used the graphics chip too. */
    @Synchronized fun stop(name: String, words: Double? = null, shared: Boolean = words != null): Stretch {
        close()
        val ms = (SystemClock.elapsedRealtime() - began).coerceAtLeast(1).toDouble()
        val chip = ChipClock.stop()
        // Without the phone's own number, what the app's pictures took is the best guess. A language model isn't in it.
        val guess = if (chip == null && pageChip == 0.0) null else min(1.0, ((chip ?: 0.0) * (ball.gaps.size - onProcessor) + pageChip) / ms)
        return Stretch(
            name, Frames.of(ball.gaps, ball.works, ball.late), onProcessor * 2 > ball.gaps.size, chip, Frames.moving(page.gaps, page.works, page.late), (Process.getElapsedCpuTime() - worked) / ms,
            if (busy.isNotEmpty()) busy.average() else guess.takeIf { !shared }, words,
            (pageChip / page.gaps.size).takeIf { pageChip > 0 && page.gaps.isNotEmpty() },
        )
    }

    fun close() {
        Pace.log = null
        FrameCount.log = null
    }

    /** The threads that worked most since [begin], with the share of one core that each had. */
    fun busiest(ms: Long): List<Pair<String, Double>> =
        threads().map { (name, all) -> name to (all - (threads[name] ?: 0)) * 10.0 / ms }.filter { it.second >= 0.01 }.sortedByDescending { it.second }.take(MANY)

    @Synchronized private fun drew(took: Double, after: Double, gap: Double, processor: Boolean) {
        ball.gaps += after
        ball.works += took
        ball.late += after - gap > 12
        if (processor) onProcessor++
    }

    @Synchronized private fun showed(frame: FrameMetrics) {
        val at = frame.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP)
        val took = frame.getMetric(FrameMetrics.TOTAL_DURATION)
        val gap = (at - before) / 1e6
        before = at
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) pageChip += frame.getMetric(FrameMetrics.GPU_DURATION).coerceIn(0, 1_000_000_000) / 1e6
        // Nothing moved in between, so nothing was missed.
        if (gap > PAUSE_MS || gap <= 0) return
        page.gaps += gap
        page.works += took / 1e6
        val most = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) frame.getMetric(FrameMetrics.DEADLINE).takeIf { it > 0 } ?: ORDINARY_NS else ORDINARY_NS
        page.late += took > most
    }

    private companion object {
        const val PAUSE_MS = 250
        const val ORDINARY_NS = 16_700_000L
        const val MANY = 5

        /** How busy the graphics chip is. Only Qualcomm's say so, and not every phone lets apps read it. */
        fun chipLoad() = read("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage")?.substringBefore('%')?.trim()?.toDoubleOrNull()?.div(100)

        fun read(path: String): String? = try {
            File(path).readText()
        } catch (_: IOException) {
            null
        }

        fun threads(): Map<String, Long> {
            val sums = HashMap<String, Long>()
            for (thread in File("/proc/self/task").list().orEmpty()) {
                // The name is in brackets and may have spaces in it.
                val line = read("/proc/self/task/$thread/stat") ?: continue
                val rest = line.substringAfterLast(") ").split(' ')
                val name = if (thread == Process.myPid().toString()) "main" else line.substringAfter('(').substringBeforeLast(')').trimEnd { it.isDigit() || it in "-_# " }.ifEmpty { "other" }
                sums.merge(name, (rest.getOrNull(11)?.toLongOrNull() ?: 0) + (rest.getOrNull(12)?.toLongOrNull() ?: 0), Long::plus)
            }
            return sums
        }
    }
}
