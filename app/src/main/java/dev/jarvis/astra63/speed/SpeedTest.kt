package dev.jarvis.astra63.speed

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import android.os.SystemClock
import android.view.MotionEvent
import dev.jarvis.astra63.BuildConfig
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.chat.LiteRtBrain
import dev.jarvis.astra63.core.Hindrances
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Stretch
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.look.FaceStage
import dev.jarvis.astra63.look.Pace
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What the speed test found. [facts] are about the phone. Nothing in it says anything about the owner. */
internal class SpeedResult(val seen: List<Stretch>, val hindrances: Hindrances, val facts: List<String>)

/** How far the speed test is. */
internal data class SpeedState(val doing: String? = null, val step: Int = 0, val steps: Int = 1, val result: SpeedResult? = null)

/** Where the test takes the owner. */
internal enum class Stop { Home, Menu, Page, List, Memories }

/**
 * Goes through the app by itself for a minute and measures in each place how evenly everything moves, and how busy the
 * processor and the graphics chip are. What it goes through is the app as it always is, so what it measures counts.
 *
 * @param go Shows a place.
 */
internal class SpeedTest(private val activity: Activity, private val stage: FaceStage, private val brain: LiteRtBrain, private val usual: () -> WorksOn, private val go: (Stop) -> Unit) {
    private val gauge = Gauge()

    suspend fun run(show: (SpeedState) -> Unit): SpeedResult {
        val seen = ArrayList<Stretch>()
        val began = SystemClock.elapsedRealtime()
        val scenes = listOf<Pair<String, suspend (String) -> Stretch>>(
            "Home" to { name -> go(Stop.Home); watch(name) },
            "Speaking" to { name -> stage.pose("speak"); watch(name) },
            "Thinking" to ::thinks,
            "Menu" to { name -> stage.pose("idle"); go(Stop.Menu); watch(name) },
            "Pages" to { name -> watch(name) { change() } },
            "Scrolling" to { name -> go(Stop.List); watch(name) { scroll() } },
            "Memories" to { name -> go(Stop.Memories); watch(name) },
        )
        gauge.begin()
        try {
            scenes.forEachIndexed { i, (name, look) ->
                show(SpeedState(name, i, scenes.size))
                seen += look(name)
            }
            val ms = SystemClock.elapsedRealtime() - began
            return withContext(Dispatchers.IO) { SpeedResult(seen, hindrances(), facts(ms)) }
        } finally {
            gauge.close()
            stage.pose("idle")
            stage.drawsOn(usual())
        }
    }

    /** Measures for a few seconds, while [work] goes on if there is any. */
    private suspend fun watch(name: String, words: AtomicInteger? = null, work: (suspend () -> Unit)? = null): Stretch = coroutineScope {
        // What has just opened isn't what is measured.
        delay(SETTLES_MS)
        val moving = work?.let { launch { while (isActive) it() } }
        val before = words?.get() ?: 0
        gauge.start()
        repeat(LOOKS) {
            delay(WATCHED_MS / LOOKS)
            withContext(Dispatchers.IO) { gauge.look() }
        }
        val seen = gauge.stop(name, words?.let { (it.get() - before) * 1000.0 / WATCHED_MS })
        moving?.cancelAndJoin()
        seen
    }

    /** With the language model at work, if one is loaded. Otherwise he is only drawn as he is meanwhile. */
    private suspend fun thinks(name: String): Stretch = coroutineScope {
        stage.pose("think")
        if (brain.state.value !is BrainState.Ready) {
            stage.drawsOn(WorksOn.Processor)
            return@coroutineScope watch(name).also { stage.drawsOn(usual()) }
        }
        val words = AtomicInteger()
        val writing = launch {
            try {
                // Beside the chat, so that nothing of it stays there.
                while (isActive) brain.reply(Prompt(System.nanoTime(), "You tell calm stories.", emptyList(), TASK, aside = true)).collect { piece -> words.addAndGet(piece.count { it == ' ' }) }
            } catch (_: PartFailure) {
                // Then there are no words, which the result shows.
            }
        }
        withTimeoutOrNull(FIRST_WORDS_MS) { while (words.get() < 3 && writing.isActive) delay(50) }
        try {
            watch(name, words)
        } finally {
            writing.cancelAndJoin()
        }
    }

    private suspend fun change() {
        for (stop in listOf(Stop.Page, Stop.Menu)) {
            go(stop)
            delay(CHANGES_MS)
        }
    }

    /** Pushes the list up and down as a finger would. */
    private suspend fun scroll() {
        repeat(3) { push(up = true) }
        repeat(3) { push(up = false) }
    }

    private suspend fun push(up: Boolean) {
        val view = activity.window.decorView
        // At the edge there is nothing that a sideways slip could change.
        val x = view.width * 0.06f
        val (from, to) = (view.height * 0.68f to view.height * 0.38f).let { if (up) it else it.second to it.first }
        val down = SystemClock.uptimeMillis()
        fun touch(action: Int, y: Float) = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0).let {
            view.dispatchTouchEvent(it)
            it.recycle()
        }
        var y = from
        touch(MotionEvent.ACTION_DOWN, y)
        try {
            for (i in 1..PUSH_STEPS) {
                delay(8)
                y = from + (to - from) * i / PUSH_STEPS
                touch(MotionEvent.ACTION_MOVE, y)
            }
            touch(MotionEvent.ACTION_UP, y)
        } catch (stopped: kotlinx.coroutines.CancellationException) {
            touch(MotionEvent.ACTION_CANCEL, y)
            throw stopped
        }
        delay(GLIDES_MS)
    }

    private fun hindrances(): Hindrances {
        val power = activity.getSystemService(PowerManager::class.java)
        return Hindrances(
            developer = activity.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
            saving = power.isPowerSaveMode,
            hot = power.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE,
        )
    }

    private fun facts(ms: Long): List<String> {
        val display = activity.window.decorView.display
        val rates = display?.supportedModes.orEmpty().map { it.refreshRate.roundToInt() }.distinct().sorted()
        val chip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else Build.HARDWARE
        val battery = activity.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val warmth = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)?.takeIf { it > 0 }?.let { "battery ${said(it / 10.0)} °C" }
        val power = activity.getSystemService(Context.POWER_SERVICE) as PowerManager
        val room = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) power.getThermalHeadroom(0).takeIf { !it.isNaN() }?.let { "heat ${(it * 100).roundToInt()}% of the limit" } else null
        val current = activity.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        // Some phones count in thousandths of what the others do.
        val drawn = abs(current.toDouble()).takeIf { current != Int.MIN_VALUE && it > 0 }?.let { "${(if (it > 20_000) it / 1000 else it).roundToInt()} mA" }
        val plugged = "charging".takeIf { (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0 }
        val memory = Debug.MemoryInfo().also(Debug::getMemoryInfo).totalPss / 1024
        return listOf(
            "Jarvis ${BuildConfig.VERSION_NAME}. ${Build.MANUFACTURER} ${Build.MODEL}, $chip, Android ${Build.VERSION.RELEASE}.",
            "Screen ${display?.mode?.physicalWidth} by ${display?.mode?.physicalHeight} at ${display?.refreshRate?.roundToInt()} Hz, can do ${rates.joinToString()}. Ball ${Pace.size}.",
            listOfNotNull(warmth, room, drawn, plugged, "$memory MB of memory", speeds()).joinToString(", ").replaceFirstChar(Char::uppercase) + ".",
            "Busiest: ${gauge.busiest(ms).joinToString { (name, share) -> "$name ${(share * 100).roundToInt()}%" }}.",
        )
    }

    /** How fast the cores run just now, and how fast they could. */
    private fun speeds(): String? {
        val cores = generateSequence(0) { it + 1 }.map { File("/sys/devices/system/cpu/cpu$it") }.takeWhile { it.exists() }.toList()
        fun ghz(name: String) = cores.mapNotNull { core ->
            try {
                File(core, "cpufreq/$name").readText().trim().toDoubleOrNull()?.div(1e6)
            } catch (_: IOException) {
                null
            }
        }
        val most = ghz("cpuinfo_max_freq").distinct().ifEmpty { return null }
        val now = ghz("scaling_cur_freq").distinct()
        return "cores at ${now.joinToString("/", transform = ::said).ifEmpty { "?" }} of ${most.joinToString("/", transform = ::said)} GHz"
    }

    private fun said(value: Double) = String.format(Locale.UK, "%.1f", value)

    private companion object {
        const val SETTLES_MS = 1_500L
        const val WATCHED_MS = 5_000L
        const val LOOKS = 20
        const val CHANGES_MS = 900L
        const val GLIDES_MS = 380L
        const val PUSH_STEPS = 16
        const val FIRST_WORDS_MS = 15_000L
        const val TASK = "Tell a long, calm story about a lighthouse keeper, in at least six hundred words."
    }
}
