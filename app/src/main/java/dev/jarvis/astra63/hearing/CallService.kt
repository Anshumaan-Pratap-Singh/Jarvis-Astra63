package dev.jarvis.astra63.hearing

import android.Manifest
import android.app.KeyguardManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.hearing.CallEase
import dev.jarvis.astra63.core.hearing.CallFiles
import dev.jarvis.astra63.core.hearing.CallTimes
import dev.jarvis.astra63.core.hearing.MicrophoneWatch
import dev.jarvis.astra63.core.hearing.SAMPLE_RATE
import dev.jarvis.astra63.core.hearing.WINDOW_SAMPLES
import dev.jarvis.astra63.core.hearing.WhenLocked
import dev.jarvis.astra63.core.hearing.callWords
import dev.jarvis.astra63.core.hearing.knownCalls
import java.io.File
import kotlin.math.ceil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Listens for the owner calling Jarvis by name, and hands over to the chat when that happens. Runs for as long as the owner
 * wants to be able to call, because Android lets no app open the microphone anew while it can't be seen. The microphone is
 * only open while a call could come.
 */
class CallService : Service() {
    private sealed interface Duty {
        /** [words] are the spelled-out calls, as the listener reads them. With [judged] those are only the owner's own ways. */
        data class Listen(val words: String, val ease: CallEase, val judged: Boolean) : Duty

        /** The screen is off and the phone isn't charging, and the owner doesn't want Jarvis to listen then. */
        data object Sleep : Duty

        /** The microphone or Jarvis is needed for something else. */
        data object Pause : Duty
    }

    private data class Phone(val charging: Boolean, val screenOn: Boolean, val locked: Boolean)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as JarvisApp
    private val calls get() = app.parts.calls
    private val notes by lazy { CallNotes(this) }
    private val phone by lazy { MutableStateFlow(look()) }
    private var begun = false
    private var awake: PowerManager.WakeLock? = null

    private val changes = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // The phone may not know yet that it charges.
            phone.value = when (intent.action) {
                Intent.ACTION_POWER_CONNECTED -> look().copy(charging = true)
                Intent.ACTION_POWER_DISCONNECTED -> look().copy(charging = false)
                else -> look()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == OFF) {
            calls.change(calls.now.value.copy(on = false))
            stopSelf()
            return START_NOT_STICKY
        }
        if (!begun) {
            val may = calls.now.value.on && allowed(this) && try {
                val note = note(Duty.Pause)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) startForeground(CallNotes.WAITS_ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(CallNotes.WAITS_ID, note)
                true
            } catch (error: RuntimeException) {
                // Android ended Jarvis and brought him back unseen, which isn't enough for the microphone.
                Log.w(TAG, "Not allowed to listen from here", error)
                false
            }
            if (!may) {
                CallNotes.askToOpen(this)
                stopSelf()
                return START_NOT_STICKY
            }
            begun = true
            begin()
        }
        return START_STICKY
    }

    private fun begin() {
        notes.clearAsking()
        val filter = IntentFilter().apply {
            for (action in listOf(Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF, Intent.ACTION_USER_PRESENT, Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED)) addAction(action)
        }
        registerReceiver(changes, filter)
        app.chat.look()
        scope.launch {
            calls.now.first { !it.on }
            stopSelf()
        }
        scope.launch {
            combine(calls.now, calls.teaches, phone, app.chat.state.map { it.mayBeCalled }.distinctUntilChanged(), app.persona) { choices, teaches, phone, free, who ->
                who to when {
                    !CallTimes(choices.onlyWhenHandy, phone.charging, phone.screenOn).allow || phone.locked && choices.whenLocked == WhenLocked.Nothing -> Duty.Sleep
                    teaches || !free -> Duty.Pause
                    else -> Duty.Listen(callWords(choices.ease, choices.own, usual = !choices.judged), choices.ease, choices.judged)
                }
            }.distinctUntilChanged().collectLatest { (_, duty) ->
                notes.show(note(duty))
                if (duty is Duty.Listen) try {
                    app.chat.awaitsCall(true)
                    listen(duty)
                } finally {
                    app.chat.awaitsCall(false)
                }
            }
        }
        scope.launch {
            // The screen may be off, and the phone would fall asleep in the middle of an answer.
            app.chat.state.map { it.called || it.busy }.distinctUntilChanged().collect { if (it) stayAwake() else rest() }
        }
        scope.launch {
            // What Jarvis says aloud while he can't be seen can also be read.
            val from = System.currentTimeMillis()
            app.chat.state.map { state -> state.entries.lastOrNull()?.takeIf { it.id >= from && state.called && !state.visible } }.distinctUntilChanged().collect { if (it != null) notes.answer(it) }
        }
    }

    private fun look() = Phone(
        charging = getSystemService(BatteryManager::class.java).isCharging,
        screenOn = getSystemService(PowerManager::class.java).isInteractive,
        locked = getSystemService(KeyguardManager::class.java).isDeviceLocked,
    )

    /** Listens until somebody calls, and goes on after anything that gets in the way. */
    private suspend fun listen(duty: Duty.Listen) {
        val files = app.parts.callModels.installed() ?: return stopSelf()
        var wait = SHORTEST_WAIT_MS
        var effects = false
        while (true) {
            val began = SystemClock.elapsedRealtime()
            try {
                await(files, duty, effects)
                // Whoever called is being answered, and this ends with that. If not, it goes on.
                delay(SHORTEST_WAIT_MS)
                continue
            } catch (failure: PartFailure) {
                if (failure.message == MicrophoneWatch.NO_PERMISSION) return stopSelf()
                // A phone may give only silence one way and not the other.
                if (failure.message == MicrophoneWatch.NOTHING) effects = !effects
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "The listener stopped", error)
            }
            if (SystemClock.elapsedRealtime() - began > LONGEST_WAIT_MS) wait = SHORTEST_WAIT_MS
            app.chat.awaitsCall(false)
            notes.show(notes.waiting("I can’t hear you just now", "Another app or a call is using the microphone. I listen again by myself."))
            delay(wait)
            wait = (wait * 2).coerceAtMost(LONGEST_WAIT_MS)
            notes.show(note(duty))
            app.chat.awaitsCall(true)
        }
    }

    private suspend fun await(files: CallFiles, duty: Duty.Listen, effects: Boolean) = withContext(Dispatchers.Default) {
        val words = files.tokens.useLines { knownCalls(duty.words, it) }
        val list = if (words.isEmpty()) null else File(cacheDir, "calls.txt").apply { writeText(words) }
        val judge = if (duty.judged) assets.open(CallEars.JUDGE).use { it.readBytes() } else null
        CallSpotter(files, judge, duty.ease, list).use { spotter ->
            var microphone: Microphone? = Microphone.open(this@CallService, effects)
            val began = SystemClock.elapsedRealtime()
            var worked = 0L
            try {
                val recent = ArrayDeque<ShortArray>()
                // Several windows at once, so that the processor can rest in between.
                val block = ShortArray(WINDOWS * WINDOW_SAMPLES)
                while (true) {
                    val open = microphone ?: break
                    open.read(block)
                    val start = Debug.threadCpuTimeNanos()
                    var call: CallSpotter.Call? = null
                    var after = 0
                    for (i in 0 until WINDOWS) {
                        val window = block.copyOfRange(i * WINDOW_SAMPLES, (i + 1) * WINDOW_SAMPLES)
                        recent.addLast(window)
                        if (recent.size > KEPT) recent.removeFirst()
                        if (call == null) call = spotter.accept(FloatArray(WINDOW_SAMPLES) { window[it] / 32_768f }) else after++
                    }
                    worked += Debug.threadCpuTimeNanos() - start
                    if (call == null) continue
                    val length = ceil(call.seconds * SAMPLE_RATE / WINDOW_SAMPLES).toInt() + after
                    // From here on the microphone belongs to the ears.
                    val sound = CalledSound(open, recent.takeLast(length))
                    microphone = null
                    withContext(NonCancellable + Dispatchers.Main) {
                        if (look().locked && calls.now.value.whenLocked == WhenLocked.Nothing) sound.end() else app.chat.called(call.callee, sound)
                    }
                }
            } finally {
                microphone?.close()
                calls.took(SystemClock.elapsedRealtime() - began, worked / 1_000_000)
            }
        }
    }

    private fun note(duty: Duty) = when (duty) {
        is Duty.Listen -> notes.waiting("Say “Hey ${app.persona.value.name}”", "I listen for my name, on this phone only.")
        Duty.Pause -> notes.waiting("${app.persona.value.name} is busy", "I listen for my name again when we have finished.")
        Duty.Sleep -> notes.waiting("I’m not listening", if (calls.now.value.onlyWhenHandy) "I listen for my name while the screen is on or the phone charges." else "I listen for my name again when the phone is unlocked.")
    }

    private fun stayAwake() {
        val lock = awake ?: getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:called").apply { setReferenceCounted(false) }.also { awake = it }
        lock.acquire(LONGEST_ANSWER_MS)
    }

    private fun rest() {
        awake?.takeIf { it.isHeld }?.release()
    }

    override fun onDestroy() {
        scope.cancel()
        rest()
        if (begun) {
            unregisterReceiver(changes)
            app.chat.awaitsCall(false)
        }
        super.onDestroy()
    }

    internal companion object {
        private const val TAG = "JarvisCalls"
        private const val OFF = "dev.jarvis.astra63.hearing.OFF"

        /** About 100 ms. */
        private const val WINDOWS = 3

        /** Nearly four seconds, more than the longest call. */
        private const val KEPT = 120
        private const val SHORTEST_WAIT_MS = 2_000L
        private const val LONGEST_WAIT_MS = 60_000L
        private const val LONGEST_ANSWER_MS = 65 * 60_000L

        fun off(context: Context): Intent = Intent(context, CallService::class.java).setAction(OFF)

        fun allowed(context: Context) = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        /** Begins to listen, if the owner wants that. Only works while Jarvis is on the screen. */
        fun start(context: Context) {
            val parts = (context.applicationContext as JarvisApp).parts
            if (!parts.calls.now.value.on || !allowed(context) || parts.callModels.installed() == null) return
            try {
                context.startForegroundService(Intent(context, CallService::class.java))
            } catch (error: RuntimeException) {
                Log.w(TAG, "Couldn’t begin to listen", error)
            }
        }
    }
}
