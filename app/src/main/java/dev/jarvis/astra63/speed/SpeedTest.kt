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
import com.google.gson.Gson
import com.google.gson.JsonParseException
import dev.jarvis.astra63.BuildConfig
import dev.jarvis.astra63.Parts
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.core.Hindrances
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Step
import dev.jarvis.astra63.core.Stretch
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.look.FaceStage
import dev.jarvis.astra63.look.Pace
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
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

/**
 * What the speed test found. Nothing in it says anything about the owner.
 *
 * @property facts About the phone.
 * @property steps What he did from the end of a question to the first word of his answer.
 */
internal class SpeedResult(val seen: List<Stretch>, val hindrances: Hindrances, val facts: List<String>, val steps: List<Step>? = null)

/** Keeps the last result, also when the app falls over in the middle of the test, which says a lot about where to look. */
internal class SpeedLog(private val file: File) {
    /** What was found so far, before the test goes on to [next]. */
    fun write(result: SpeedResult, next: String?) = try {
        file.writeText(Gson().toJson(Kept(result, next)))
    } catch (_: IOException) {
        // Then it is gone when the app closes.
    }

    fun read(): SpeedResult? = try {
        Gson().fromJson(file.readText(), Kept::class.java)?.run { if (next == null) result else SpeedResult(result.seen, result.hindrances, listOf("Saraswati closed or was stopped while testing $next.") + result.facts, result.steps) }
    } catch (_: IOException) {
        null
    } catch (_: JsonParseException) {
        null
    }

    private class Kept(val result: SpeedResult, val next: String?)
}

/** How far the speed test is. */
internal data class SpeedState(val doing: String? = null, val step: Int = 0, val steps: Int = 1, val result: SpeedResult? = null)

/** Where the test takes the owner. */
internal enum class Stop { Home, Menu, Page, List, Memories }

/**
 * Goes through a whole request and then through the app by itself, and measures in each step and place how long it takes,
 * how evenly everything moves, and how busy the processor and the graphics chip are. What it goes through is the app as it
 * always is, so what it measures counts.
 *
 * @param go Shows a place.
 */
internal class SpeedTest(private val activity: Activity, private val stage: FaceStage, private val parts: Parts, private val log: SpeedLog, private val usual: () -> WorksOn, private val go: (Stop) -> Unit) {
    private val gauge = Gauge()
    private val brain = parts.brain
    private val request = WholeRequest(parts)

    /** How loud the question of the test is just now. */
    val loudness get() = request.loudness

    suspend fun run(show: (SpeedState) -> Unit): SpeedResult {
        val seen = ArrayList<Stretch>()
        val began = SystemClock.elapsedRealtime()
        val scenes = listOf<Pair<String, suspend (String) -> Stretch>>(
            "Home" to { name -> stage.play("idle"); go(Stop.Home); watch(name) },
            "Loading" to { name -> stage.play("load"); step(name, request::load) },
            "Hearing" to { name ->
                stage.play("hear")
                request.prepare()
                step(name, request::hear)
            },
            "Thinking" to ::thinks,
            "Speaking" to { name -> stage.play("think"); step(name) { request.answer { stage.play("speak") } } },
            "Menu" to { name -> stage.play("idle"); go(Stop.Menu); watch(name) },
            "Pages" to { name -> watch(name) { change() } },
            "Scrolling" to { name -> go(Stop.List); watch(name) { scroll() } },
            "Memories" to { name -> go(Stop.Memories); watch(name) },
        )
        gauge.begin()
        try {
            scenes.forEachIndexed { i, (name, look) ->
                show(SpeedState(name, i, scenes.size))
                if (seen.isNotEmpty()) withContext(Dispatchers.IO) { log.write(result(seen.toList(), began), name) }
                seen += look(name)
            }
            return withContext(Dispatchers.IO) { result(seen, began).also { log.write(it, null) } }
        } finally {
            gauge.close()
            stage.play(null)
            stage.drawsOn(usual())
        }
    }

    private fun result(seen: List<Stretch>, began: Long) = SpeedResult(seen, hindrances(), facts(SystemClock.elapsedRealtime() - began), request.steps)

    /** Measures for as long as [work] takes, which says what it found, or a little longer when that was too short to say anything. */
    private suspend fun step(name: String, work: suspend () -> String): Stretch = coroutineScope {
        val began = SystemClock.elapsedRealtime()
        gauge.start()
        val looking = launch(Dispatchers.IO) {
            while (isActive) {
                delay(WATCHED_MS / LOOKS)
                gauge.look()
            }
        }
        val found = try {
            work()
        } catch (failure: PartFailure) {
            failure.message.orEmpty()
        }
        delay(began + LEAST_MS - SystemClock.elapsedRealtime())
        looking.cancelAndJoin()
        gauge.stop(name).copy(found = found)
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
        stage.play("think")
        if (brain.state.value !is BrainState.Ready) {
            stage.drawsOn(WorksOn.Processor)
            return@coroutineScope watch(name).also { stage.drawsOn(usual()) }
        }
        val words = AtomicInteger()
        val began = SystemClock.elapsedRealtime()
        val first = AtomicLong()
        val writing = launch {
            try {
                // Beside the chat, so that nothing of it stays there.
                while (isActive) brain.reply(Prompt(System.nanoTime(), "You tell calm stories.", emptyList(), TASK, aside = true)).collect { piece ->
                    first.compareAndSet(0, SystemClock.elapsedRealtime() - began)
                    words.addAndGet(piece.count { it == ' ' })
                }
            } catch (_: PartFailure) {
                // Then there are no words, which the result shows.
            }
        }
        withTimeoutOrNull(FIRST_WORDS_MS) { while (words.get() < 3 && writing.isActive) delay(50) }
        try {
            watch(name, words).run { copy(found = first.get().takeIf { it > 0 }?.let { "first word after ${said(it / 1000.0)} s" }) }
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
        val left = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)?.takeIf { it >= 0 }?.let { "$it% full" }
        val power = activity.getSystemService(Context.POWER_SERVICE) as PowerManager
        val room = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) power.getThermalHeadroom(0).takeIf { !it.isNaN() }?.let { "heat ${(it * 100).roundToInt()}% of the limit" } else null
        val current = activity.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        // Some phones count in thousandths of what the others do.
        val drawn = abs(current.toDouble()).takeIf { current != Int.MIN_VALUE && it > 0 }?.let { "${(if (it > 20_000) it / 1000 else it).roundToInt()} mA" }
        val plugged = "charging".takeIf { (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0 }
        val memory = Debug.MemoryInfo().also(Debug::getMemoryInfo).totalPss / 1024
        return listOf(
            "Saraswati ${BuildConfig.VERSION_NAME}. ${Build.MANUFACTURER} ${Build.MODEL}, $chip, Android ${Build.VERSION.RELEASE}.",
            "Screen ${display?.mode?.physicalWidth} by ${display?.mode?.physicalHeight} at ${display?.refreshRate?.roundToInt()} Hz, can do ${rates.joinToString()}. Ball ${Pace.size}, on ${usual().name.lowercase()}${Pace.why.ifEmpty { null }?.let { ", chip: $it" }.orEmpty()}.",
            listOfNotNull(warmth, left, room, drawn, plugged, "$memory MB of memory", speeds()).joinToString(", ").replaceFirstChar(Char::uppercase) + ".",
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
        const val LEAST_MS = 2_500L
        const val CHANGES_MS = 900L
        const val GLIDES_MS = 380L
        const val PUSH_STEPS = 16
        const val FIRST_WORDS_MS = 15_000L
        const val TASK = "Tell a long, calm story about a lighthouse keeper, in at least six hundred words."
    }
}
