package dev.jarvis.astra63.core.actions

data class InstalledApp(val name: String, val id: String)

enum class MediaKey { Play, Pause, Next, Previous }

/** Settings that Android lets apps open but not change. */
enum class Panel { WiFi, Bluetooth, MobileData, Settings }

/** [percent] is what Android reports, which may differ from what was asked for. */
data class MediaVolume(val percent: Int, val muted: Boolean)

/**
 * The parts of the phone that Jarvis controls. Every call reports what Android says happened and throws
 * [dev.jarvis.astra63.core.PartFailure] with a plain explanation when Android refuses.
 */
interface Phone {
    /** Returns the state that Android reported after the change, not the state that was asked for. */
    suspend fun setTorch(on: Boolean): Boolean

    fun volume(): MediaVolume
    fun setVolume(percent: Int): MediaVolume
    fun setMuted(muted: Boolean): MediaVolume

    /** Whether anything is playing through the media volume. */
    fun isPlaying(): Boolean

    /** Sends a media button. Android does not say what the media app did with it. */
    fun press(key: MediaKey)

    fun open(panel: Panel)
    fun apps(): List<InstalledApp>
    fun launch(app: InstalledApp)
}
