package dev.jarvis.astra63.core.actions

import dev.jarvis.astra63.core.PartFailure
import java.io.File
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

internal class FakeClock(start: String = "2026-12-22T14:00", var zone: ZoneId = ZoneId.of("Europe/London")) : PhoneClock {
    var wallMs = LocalDateTime.parse(start).atZone(zone).toInstant().toEpochMilli()
    var elapsedMs = 50_000L
    var boot = 7
    override fun now() = Moment(wallMs, elapsedMs, boot, zone)

    fun pass(time: Duration) {
        wallMs += time.toMillis()
        elapsedMs += time.toMillis()
    }

    fun restart(offFor: Duration) {
        wallMs += offFor.toMillis()
        elapsedMs = 20_000
        boot++
    }
}

internal class FakeScheduler : AlertScheduler {
    val set = sortedMapOf<Long, Long>()
    var blocked: String? = null
    var warning: String? = null
    var refuses = false
    override fun blocked() = blocked
    override fun warning() = warning
    override fun schedule(id: Long, atMs: Long) {
        if (refuses) throw PartFailure("Android wouldn’t set that.")
        set[id] = atMs
    }
    override fun cancel(id: Long) { set.remove(id) }
}

internal class FakePhone(var installed: List<InstalledApp> = emptyList()) : Phone {
    /** Every call that changes something, in order. */
    val did = mutableListOf<String>()
    var fails: Exception? = null
    var torchWorks = true
    var torch = false
    var volume = MediaVolume(50, false)
    var volumeWorks = true
    var playing = false
    var obeysMedia = true

    private fun act(what: String) {
        fails?.let { throw it }
        did += what
    }

    override suspend fun setTorch(on: Boolean): Boolean {
        act("torch $on")
        if (torchWorks) torch = on
        return torch
    }
    override fun volume() = volume
    override fun setVolume(percent: Int): MediaVolume {
        act("volume $percent")
        if (volumeWorks) volume = MediaVolume(percent, false)
        return volume
    }
    override fun setMuted(muted: Boolean): MediaVolume {
        act("mute $muted")
        if (volumeWorks) volume = volume.copy(muted = muted)
        return volume
    }
    override fun isPlaying() = playing
    override fun press(key: MediaKey) {
        act("press $key")
        if (obeysMedia) playing = key != MediaKey.Pause
    }
    override fun open(panel: Panel) = act("open $panel")
    override fun apps(): List<InstalledApp> {
        fails?.let { throw it }
        return installed
    }
    override fun launch(app: InstalledApp) = act("launch ${app.id}")
}

/** The two files on a phone that can be locked. */
internal class FakeStorage(private val folder: File) {
    var unlocked = true
    val schedule = File(folder, "schedule")
    val labels = File(folder, "labels")
    fun files() = AlertFiles(schedule) { labels.takeIf { unlocked } }
}
