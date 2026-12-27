package dev.jarvis.astra63.look

import android.content.Context
import android.content.SharedPreferences
import dev.jarvis.astra63.core.speaking.Manner

/**
 * Who Jarvis is right now: a ball of dots with its own colours, its own way of moving and its own voice.
 *
 * @property room What is behind it, and the colours of the app, until the owner asks for others.
 * @property manner How it speaks, unless the owner has chosen one voice for all.
 */
internal enum class Persona(val room: Room, val manner: Manner) {
    Iris(nerves(0xFF5C9F, 0xFFA3C9, 0x33BDFF), Manner.Iris),
    Plato(nerves(0x3CC0FF, 0x9FE4FF, 0xFFA233), Manner.Plato),
    Brahma(nerves(0xFFA233, 0xFFCE85, 0xFF4F98), Manner.Brahma);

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
