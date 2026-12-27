package dev.jarvis.astra63.actions

import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.view.KeyEvent
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.actions.InstalledApp
import dev.jarvis.astra63.core.actions.MediaKey
import dev.jarvis.astra63.core.actions.MediaVolume
import dev.jarvis.astra63.core.actions.Panel
import dev.jarvis.astra63.core.actions.Phone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

internal class AndroidPhone(private val context: Context) : Phone {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val cameras = context.getSystemService(CameraManager::class.java)
    private val launcher = context.getSystemService(LauncherApps::class.java)

    override suspend fun setTorch(on: Boolean): Boolean {
        val state = MutableStateFlow<Boolean?>(null)
        val callback = object : CameraManager.TorchCallback() {
            var camera: String? = null
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == camera) state.value = enabled
            }
        }
        try {
            val camera = cameras.cameraIdList.firstOrNull {
                cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: throw PartFailure("I can’t find a torch on this phone.")
            callback.camera = camera
            cameras.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
            cameras.setTorchMode(camera, on)
            // Android reports the real state through the callback. Silence means that it did not change.
            withTimeoutOrNull(TORCH_WAIT_MS) { state.first { it == on } }
            return state.value ?: !on
        } catch (_: CameraAccessException) {
            throw PartFailure("I couldn’t reach the torch. Another app may be using the camera.")
        } finally {
            cameras.unregisterTorchCallback(callback)
        }
    }

    override fun volume(): MediaVolume {
        val lowest = audio.getStreamMinVolume(STREAM)
        val steps = (audio.getStreamMaxVolume(STREAM) - lowest).coerceAtLeast(1)
        return MediaVolume(((audio.getStreamVolume(STREAM) - lowest) * 100f / steps).roundToInt(), audio.isStreamMute(STREAM))
    }

    override fun setVolume(percent: Int): MediaVolume {
        val lowest = audio.getStreamMinVolume(STREAM)
        val steps = audio.getStreamMaxVolume(STREAM) - lowest
        val step = (steps * percent / 100f).roundToInt().coerceAtLeast(if (percent > 0) 1 else 0)
        if (percent > 0 && audio.isStreamMute(STREAM)) setMuted(false)
        audio.setStreamVolume(STREAM, lowest + step, AudioManager.FLAG_SHOW_UI)
        return volume()
    }

    override fun setMuted(muted: Boolean): MediaVolume {
        audio.adjustStreamVolume(
            STREAM, if (muted) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI,
        )
        return volume()
    }

    override fun isPlaying() = audio.isMusicActive

    override fun press(key: MediaKey) {
        val code = when (key) {
            MediaKey.Play -> KeyEvent.KEYCODE_MEDIA_PLAY
            MediaKey.Pause -> KeyEvent.KEYCODE_MEDIA_PAUSE
            MediaKey.Next -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaKey.Previous -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) audio.dispatchMediaKeyEvent(KeyEvent(action, code))
    }

    /** Android ignores an app that opens something while it is out of sight, and says nothing about it. */
    private fun mustBeSeen() {
        if ((context.applicationContext as? JarvisApp)?.visible != false) return
        if (context.getSystemService(KeyguardManager::class.java).isKeyguardLocked) throw PartFailure("Unlock your phone first, then ask me again.")
        if (!Settings.canDrawOverlays(context)) throw PartFailure("From here I can’t open anything yet. Allow it in my settings, under “Being called”.")
    }

    override fun open(panel: Panel) {
        mustBeSeen()
        val pages = when (panel) {
            Panel.WiFi -> listOf(Settings.Panel.ACTION_WIFI, Settings.ACTION_WIFI_SETTINGS)
            Panel.Bluetooth -> listOf(Settings.ACTION_BLUETOOTH_SETTINGS)
            Panel.MobileData -> listOf(Settings.Panel.ACTION_INTERNET_CONNECTIVITY, Settings.ACTION_WIRELESS_SETTINGS)
            Panel.Settings -> listOf(Settings.ACTION_SETTINGS)
        }
        if (pages.none { context.opens(Intent(it)) }) throw PartFailure("I couldn’t open that settings page.")
    }

    override fun apps(): List<InstalledApp> = launcher.getActivityList(null, Process.myUserHandle())
        .filter { it.componentName.packageName != context.packageName }
        .map { InstalledApp(it.label.toString(), it.componentName.flattenToString()) }

    override fun launch(app: InstalledApp) {
        mustBeSeen()
        try {
            launcher.startMainActivity(ComponentName.unflattenFromString(app.id), Process.myUserHandle(), null, null)
        } catch (_: ActivityNotFoundException) {
            throw PartFailure("I couldn’t open ${app.name}.")
        } catch (_: SecurityException) {
            throw PartFailure("Android didn’t let me open ${app.name}.")
        }
    }

    private companion object {
        const val STREAM = AudioManager.STREAM_MUSIC
        const val TORCH_WAIT_MS = 1_500L
    }
}

/** Opens a page, or returns false when this phone doesn't have it. */
internal fun Context.opens(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
