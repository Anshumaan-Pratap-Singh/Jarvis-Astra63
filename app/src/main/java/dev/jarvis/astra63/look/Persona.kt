package dev.jarvis.astra63.look

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import dev.jarvis.astra63.core.speaking.Manner

/**
 * Who Jarvis looks like. Each brings its own colours to the whole app.
 *
 * @property room What is behind it, and the colours of the app, until the owner asks for others.
 * @property manner How it speaks, unless the owner has chosen one voice for all.
 */
internal enum class Persona(val room: Room, val manner: Manner) {
    /** An eye of amber fibres round a glass lens. */
    Iris(
        Room(
            Color(0xFFF5F3F0), Color(0xFFBCBABF), Color(0xFFFFB02E),
            Field(Color(0xFFE6E4E3), Color(0xFF1D1522), Color(0xFF463E4C), Color(0xFFE89C14), Color(0xFF1D1522), dark = false),
        ),
        Manner.Iris,
    ),

    /** The philosopher's ancient portrait, in dots. */
    Plato(
        Room(
            Color(0xFF3357E2), Color(0xFF0A124B), Color(0xFF6F9DFF),
            Field(Color(0xFF2A46BE), Color(0xFFFFFFFF), Color(0xFFD6DEFF), Color(0xFFFFA36F), Color(0xFF141A4A), dark = true),
        ),
        Manner.Plato,
    ),

    /** An old face under a gold crown, before a halo, in dots. */
    Brahma(
        Room(
            Color(0xFF5A1F2C), Color(0xFF12050C), Color(0xFFFFB02E),
            Field(Color(0xFF3A1420), Color(0xFFFFF3E2), Color(0xFFE3C4B0), Color(0xFFFFC861), Color(0xFF3A0D14), dark = true),
        ),
        Manner.Brahma,
    );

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
