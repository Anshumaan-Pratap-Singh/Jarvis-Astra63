package dev.jarvis.astra63.look

import android.content.Context
import android.content.SharedPreferences
import dev.jarvis.astra63.core.speaking.Manner

/**
 * Who Jarvis looks like. Each brings its own colours to the whole app.
 *
 * @property room What is behind it, and the colours of the app, until the owner asks for others.
 * @property manner How it speaks, unless the owner has chosen one voice for all.
 */
internal enum class Persona(val room: Room, val manner: Manner) {
    /** An eye of amber fibres round a glass lens. */
    Iris(Room(palette(0xFFF6EE, 0xFF5416, 0xFFC67A, 0x1FE0CF, 0x070309, 0x3D0A38)), Manner.Iris),

    /** The philosopher's ancient portrait, in dots. */
    Plato(Room(palette(0xF2F6FF, 0x2458FF, 0x8FD3FF, 0xFF4A2B, 0x03050B, 0x071A66)), Manner.Plato),

    /** An old face under a gold crown, before a halo, in dots. */
    Brahma(Room(palette(0xFFF2E2, 0xD8142A, 0xFFB648, 0xFF7A1C, 0x080203, 0x4D0312)), Manner.Brahma);

    val field get() = room.field

    fun save(settings: SharedPreferences) = settings.edit().putString(KEY, name).apply()

    companion object {
        private const val KEY = "character"

        fun saved(settings: SharedPreferences) = settings.getString(KEY, null)?.let { name -> entries.find { it.name == name } } ?: Iris

        /** For a screen that can open before the phone is first unlocked, when no settings can be read yet. */
        fun saved(context: Context) = try {
            saved(context.getSharedPreferences("settings", Context.MODE_PRIVATE))
        } catch (_: IllegalStateException) {
            Iris
        }
    }
}
