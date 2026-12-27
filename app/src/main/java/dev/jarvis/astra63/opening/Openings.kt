package dev.jarvis.astra63.opening

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import dev.jarvis.astra63.BuildConfig
import dev.jarvis.astra63.MainActivity
import dev.jarvis.astra63.R
import dev.jarvis.astra63.look.Opening

/** What the owner wants at once when Jarvis opens. */
internal enum class Opening(val action: String) {
    /** Listen, as after pressing Talk. */
    Talk("dev.jarvis.astra63.TALK"),

    /** Open the place to write. */
    Type("dev.jarvis.astra63.TYPE");

    fun intent(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun pending(context: Context): PendingIntent =
        PendingIntent.getActivity(context, ordinal, intent(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    companion object {
        /** Null when Jarvis was simply opened. */
        fun from(intent: Intent?): Opening? = when (val action = intent?.action) {
            // The assistant gesture, and the button on a headset.
            Intent.ACTION_ASSIST, Intent.ACTION_VOICE_COMMAND -> Talk
            else -> entries.find { it.action == action }
        }
    }
}

/**
 * What shows after holding the app's icon. Set by the app, because a fixed list would need the app's own name in it,
 * and a side-by-side build has another one.
 */
internal fun offerShortcuts(context: Context) {
    val manager = context.getSystemService(ShortcutManager::class.java) ?: return
    try {
        manager.dynamicShortcuts = listOf(Opening.Talk to "Talk", Opening.Type to "Type").map { (opening, label) ->
            ShortcutInfo.Builder(context, opening.name)
                .setShortLabel(label)
                .setLongLabel("$label to ${BuildConfig.APP_LABEL}")
                .setIcon(Icon.createWithResource(context, if (opening == Opening.Talk) R.drawable.shortcut_talk else R.drawable.shortcut_type))
                .setIntent(opening.intent(context))
                .setRank(opening.ordinal)
                .build()
        }
    } catch (_: IllegalStateException) {
        // The phone is locked or has had enough changes for now. The old ones stay.
    }
}
