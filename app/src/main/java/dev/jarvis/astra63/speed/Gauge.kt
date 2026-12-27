package dev.jarvis.astra63.speed

import android.os.Build
import android.os.Debug
import android.os.Process
import android.os.SystemClock
import android.view.FrameMetrics
import dev.jarvis.astra63.Chip
import dev.jarvis.astra63.core.Frames
import dev.jarvis.astra63.core.Stretch
import dev.jarvis.astra63.core.delays
import dev.jarvis.astra63.core.lowest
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
    private var thought = 0L
    private var fine = 0.0
    private val delays = ArrayList<Pair<String, Double>>()
    private var cleaned = 0L

    /** How long the picture of him before this one took. */
    private var took = 0.0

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
        delays.clear()
        fine = 0.0
        took = 0.0
        cleaned = cleaned()
        thought = Chip.thoughtMs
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

    @Synchronized fun stop(name: String, words: Double? = null): Stretch {
        close()
        val ms = (SystemClock.elapsedRealtime() - began).coerceAtLeast(1).toDouble()
        val chip = ChipClock.stop()
        // Without the phone's own number, what the app had on the chip is the best guess: him, the page and the language model.
        val works = listOf((chip ?: 0.0) * (ball.gaps.size - onProcessor), pageChip, (Chip.thoughtMs - thought).toDouble())
        val guess = 1 - works.fold(1.0) { left, each -> left * (1 - min(1.0, each / ms)) }
        (cleaned() - cleaned).takeIf { it > CLEANING_MS }?.let { delays += "everything waited for memory to be cleared" to it.toDouble() }
        return Stretch(
            name, Frames.of(ball.gaps, ball.works, ball.late), onProcessor * 2 > ball.gaps.size, chip, Frames.moving(page.gaps, page.works, page.late), (Process.getElapsedCpuTime() - worked) / ms,
            if (busy.isNotEmpty()) busy.average() else guess, words,
            (pageChip / page.gaps.size).takeIf { pageChip > 0 && page.gaps.isNotEmpty() },
            chipGuessed = busy.isEmpty(), lowest = lowest(ball.gaps), fine = if (ball.gaps.isEmpty()) null else fine / ball.gaps.size, delays = delays(delays),
            shared = if (ball.gaps.isEmpty()) null else 1 - onProcessor.toDouble() / ball.gaps.size,
        )
    }

    fun close() {
        Pace.log = null
        FrameCount.log = null
    }

    /** The threads that worked most since [begin], with the share of one core that each had. */
    fun busiest(ms: Long): List<Pair<String, Double>> =
        threads().map { (name, all) -> name to (all - (threads[name] ?: 0)) * 10.0 / ms }.filter { it.second >= 0.01 }.sortedByDescending { it.second }.take(MANY)

    @Synchronized private fun drew(his: Pace.Drawn) {
        val late = his.after - his.gap > 12
        ball.gaps += his.after
        ball.works += his.took
        ball.late += late
        fine += his.fine
        if (his.processor) onProcessor++
        // A picture is late because the one before it took too long, or because nobody let him begin.
        if (late) delays += when {
            took > ORDINARY_MS && his.processor -> "the processor took too long to draw me" to took
            took > ORDINARY_MS -> "the graphics chip took too long to draw me" to took
            his.held > HELD_MS -> "other work kept the processor from me" to his.held
            else -> "the screen gave me no turn" to his.after - his.gap
        }
        took = his.took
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
        if (took > most) delays += PHASES.maxBy { (_, parts) -> parts.sumOf { frame.time(it) } }.let { (what, parts) -> what to parts.sumOf { frame.time(it) } / 1e6 }
    }

    private companion object {
        const val PAUSE_MS = 250
        const val ORDINARY_NS = 16_700_000L
        const val MANY = 5
        const val ORDINARY_MS = 16.7
        const val HELD_MS = 8.0

        /** Clearing memory for less than this in a whole step does nobody any harm. */
        const val CLEANING_MS = 30

        /** What a page goes through until it can be seen. */
        val PHASES = listOf(
            "the page waited for its turn" to listOf(FrameMetrics.UNKNOWN_DELAY_DURATION, FrameMetrics.INPUT_HANDLING_DURATION),
            "putting the page together took too long" to listOf(FrameMetrics.ANIMATION_DURATION, FrameMetrics.LAYOUT_MEASURE_DURATION),
            "drawing the page took too long" to listOf(FrameMetrics.DRAW_DURATION, FrameMetrics.SYNC_DURATION, FrameMetrics.COMMAND_ISSUE_DURATION),
            "the page waited for the graphics chip" to listOf(FrameMetrics.SWAP_BUFFERS_DURATION) + if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listOf(FrameMetrics.GPU_DURATION) else emptyList(),
        )

        fun FrameMetrics.time(part: Int) = getMetric(part).coerceIn(0, 10_000_000_000)

        /** For how many ms in all the app has stood still so far while its memory was cleared. */
        fun cleaned() = Debug.getRuntimeStat("art.gc.blocking-gc-time")?.toLongOrNull() ?: 0

        /** Where Qualcomm, MediaTek and others say how busy the graphics chip is. Not every phone lets apps read it. */
        val LOADS = listOf(
            "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage", "/sys/kernel/ged/hal/gpu_utilization", "/sys/kernel/gpu/gpu_busy",
            "/sys/class/misc/mali0/device/utilization", "/proc/mtk_mali/utilization",
        )

        fun chipLoad() = LOADS.firstNotNullOfOrNull { read(it)?.trim()?.split(' ', '%')?.firstOrNull()?.toDoubleOrNull() }?.div(100)?.coerceIn(0.0, 1.0)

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
