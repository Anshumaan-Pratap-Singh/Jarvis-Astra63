package dev.jarvis.astra63.look

import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import java.util.concurrent.atomic.AtomicInteger

/**
 * Counts how many screen updates came late since the app started, apart from the rest while Jarvis is replying.
 * It keeps four numbers and nothing else, for the speed report in settings.
 */
internal object FrameCount {
    private class Tally {
        val all = AtomicInteger()
        val late = AtomicInteger()

        fun describe() = if (all.get() < ENOUGH) "not measured yet" else "${(late.get() * 100f / all.get()).toInt()}% late"
    }

    /** Sees every update while the speed test runs. */
    @Volatile var log: ((FrameMetrics) -> Unit)? = null

    private val replying = Tally()
    private val otherwise = Tally()

    fun watch(window: Window, isReplying: () -> Boolean) {
        val thread = HandlerThread("frames").apply { start() }
        window.addOnFrameMetricsAvailableListener({ _, frame, _ ->
            if (frame.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) return@addOnFrameMetricsAvailableListener
            log?.invoke(frame)
            val tally = if (isReplying()) replying else otherwise
            tally.all.incrementAndGet()
            if (frame.getMetric(FrameMetrics.TOTAL_DURATION) > LATE_NS) tally.late.incrementAndGet()
        }, Handler(thread.looper))
    }

    fun describe() = "Screen updates while replying: ${replying.describe()}. At other times: ${otherwise.describe()}."

    /** Two updates of an ordinary 60 Hz screen: from here on the eye sees a stutter. */
    private const val LATE_NS = 33_000_000L
    private const val ENOUGH = 60
}
