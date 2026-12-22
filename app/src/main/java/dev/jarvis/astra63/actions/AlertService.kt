package dev.jarvis.astra63.actions

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.actions.AlertBook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Rings, vibrates and shows the alert until the owner responds or ten minutes pass. */
class AlertService : Service() {
    private val scope = MainScope()
    private val book by lazy { JarvisAlerts.book(this) }
    private val notifications by lazy { AlertNotifications(this) }
    private var ringer: Ringer? = null
    private var watching: Job? = null
    private var lastStart = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        if (intent == null) {
            // Android killed the app mid-alert and brought it back. Setting the alarm again makes it ring at once.
            JarvisAlerts.restore(this)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        // Android demands this for every start, even when the owner has already pressed Stop.
        if (!show(book.ringing.value)) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (book.ringing.value.isEmpty()) finish()
        else if (watching == null) watching = scope.launch { book.ringing.collectLatest { ring(it) } }
        return START_STICKY
    }

    private suspend fun ring(alerts: List<Alert>) {
        if (alerts.isEmpty()) return finish()
        show(alerts)
        if (ringer == null) ringer = Ringer(this, scope).also { it.start() }
        delay(RING_FOR_MS)
        try {
            book.giveUp()
        } catch (_: PartFailure) {
        }
        book.missedReport()?.let { notifications.showMissed(it) }
        finish()
    }

    private fun show(alerts: List<Alert>): Boolean = try {
        val notification = notifications.ringing(alerts)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(AlertNotifications.RINGING_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        } else {
            startForeground(AlertNotifications.RINGING_ID, notification)
        }
        true
    } catch (_: RuntimeException) {
        if (alerts.isNotEmpty()) notifications.ringWithoutService(alerts)
        false
    }

    private fun finish() {
        silence()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(lastStart)
    }

    private fun silence() {
        ringer?.stop()
        ringer = null
        watching?.cancel()
        watching = null
    }

    override fun onDestroy() {
        silence()
        scope.cancel()
        super.onDestroy()
    }

    internal companion object {
        private const val RING_FOR_MS = 10 * 60_000L

        fun start(context: Context) {
            // Keeps the phone awake between the end of the broadcast and the first sound.
            context.getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:alert-start").acquire(10_000)
            try {
                context.startForegroundService(Intent(context, AlertService::class.java))
            } catch (_: RuntimeException) {
                AlertNotifications(context).ringWithoutService(JarvisAlerts.book(context).ringing.value)
            }
        }
    }
}

/** The sound and vibration. If the owner's alarm sound can't be played, it beeps instead of staying silent. */
private class Ringer(private val context: Context, private val scope: CoroutineScope) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val alarmUse = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(alarmUse).build()
    private val awake = context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:alert")
    private val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java).defaultVibrator
    } else {
        context.getSystemService(Vibrator::class.java)
    }
    private var player: MediaPlayer? = null
    private var beeping: Job? = null

    fun start() {
        awake.acquire(11 * 60_000L)
        audio.requestAudioFocus(focus)
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 600), 0), alarmUse)
        val sound = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM) ?: return beep()
        val next = MediaPlayer()
        player = next
        try {
            next.setAudioAttributes(alarmUse)
            next.setDataSource(context, sound)
            next.isLooping = true
            // Quiet during a call, because the phone may be against the owner's ear.
            if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION) next.setVolume(0.1f, 0.1f)
            next.setOnPreparedListener { it.start() }
            next.setOnErrorListener { _, _, _ -> beep(); true }
            next.prepareAsync()
        } catch (_: Exception) {
            beep()
        }
    }

    private fun beep() {
        player?.release()
        player = null
        if (beeping != null) return
        beeping = scope.launch {
            val tone = try {
                ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME)
            } catch (_: RuntimeException) {
                return@launch
            }
            try {
                while (isActive) {
                    tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 600)
                    delay(1_200)
                }
            } finally {
                tone.release()
            }
        }
    }

    fun stop() {
        beeping?.cancel()
        player?.release()
        player = null
        vibrator.cancel()
        audio.abandonAudioFocusRequest(focus)
        if (awake.isHeld) awake.release()
    }
}
