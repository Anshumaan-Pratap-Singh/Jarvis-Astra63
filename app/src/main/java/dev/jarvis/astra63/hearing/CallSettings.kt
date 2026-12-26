package dev.jarvis.astra63.hearing

import android.content.SharedPreferences
import dev.jarvis.astra63.core.hearing.CallEase
import dev.jarvis.astra63.core.hearing.Callee
import dev.jarvis.astra63.core.hearing.WhenLocked
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How the owner wants Jarvis to be called.
 *
 * @property on Off until the owner switches it on.
 * @property onlyWhenHandy Only while the phone charges or its screen is on, when listening costs next to nothing.
 * @property goesOn After an answer Jarvis listens a few seconds longer, so that the owner needn't call again.
 * @property judged This app's own judge decides, which misses fewer calls. Otherwise only spelled-out words do, as before.
 * @property own How the owner says the calls, in the pieces of words that the listener knows.
 */
internal data class CallChoices(
    val on: Boolean = false, val onlyWhenHandy: Boolean = true, val ease: CallEase = CallEase.Normal, val whenLocked: WhenLocked = WhenLocked.Careful,
    val goesOn: Boolean = true, val judged: Boolean = true, val own: Map<Callee, List<String>> = emptyMap(),
)

/** Keeps [CallChoices], and how long the listening took. */
internal class CallSettings(private val saved: SharedPreferences) {
    private val current = MutableStateFlow(
        CallChoices(
            saved.getBoolean(ON, false), saved.getBoolean(HANDY, true), named(saved.getString(EASE, null), CallEase.Normal), named(saved.getString(LOCKED, null), WhenLocked.Careful),
            saved.getBoolean(GOES_ON, true), saved.getBoolean(JUDGED, true), Callee.entries.associateWith { saved.getString("$OWN${it.name}", null).orEmpty().lines().filter(String::isNotBlank) }.filterValues { it.isNotEmpty() },
        ),
    )
    val now = current.asStateFlow()

    /** The settings use the microphone themselves, so that the owner can teach a call. */
    val teaches = MutableStateFlow(false)

    fun change(to: CallChoices) {
        saved.edit().apply {
            putBoolean(ON, to.on)
            putBoolean(HANDY, to.onlyWhenHandy)
            putString(EASE, to.ease.name)
            putString(LOCKED, to.whenLocked.name)
            putBoolean(GOES_ON, to.goesOn)
            putBoolean(JUDGED, to.judged)
            for (callee in Callee.entries) putString("$OWN${callee.name}", to.own[callee]?.joinToString("\n"))
        }.apply()
        current.value = to
    }

    /** Since the owner switched it on: how long the microphone was open, and how long the processor worked on it. */
    val effort get() = saved.getLong(OPEN_MS, 0) to saved.getLong(WORK_MS, 0)

    fun took(openMs: Long, workMs: Long) = saved.edit().putLong(OPEN_MS, effort.first + openMs).putLong(WORK_MS, effort.second + workMs).apply()

    fun forgetEffort() = saved.edit().remove(OPEN_MS).remove(WORK_MS).apply()

    private companion object {
        const val ON = "calls_on"
        const val HANDY = "calls_only_when_handy"
        const val EASE = "calls_ease"
        const val LOCKED = "calls_when_locked"
        const val GOES_ON = "calls_go_on"
        const val JUDGED = "calls_judged"
        const val OWN = "calls_own_"
        const val OPEN_MS = "calls_open_ms"
        const val WORK_MS = "calls_work_ms"

        inline fun <reified T : Enum<T>> named(name: String?, usual: T): T = enumValues<T>().find { it.name == name } ?: usual
    }
}
