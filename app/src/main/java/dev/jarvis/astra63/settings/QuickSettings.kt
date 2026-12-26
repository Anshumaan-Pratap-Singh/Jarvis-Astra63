package dev.jarvis.astra63.settings

import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import dev.jarvis.astra63.R
import dev.jarvis.astra63.opening.JarvisTile
import dev.jarvis.astra63.opening.JarvisWidget

/** Ways to put Jarvis closer to hand. Null when this phone can't do it from inside the app. */
internal class QuickCalls(val addWidget: (() -> Unit)? = {}, val addTile: (() -> Unit)? = {}, val chooseAssistant: () -> Unit = {})

internal fun quickCalls(context: Context): QuickCalls {
    val widgets = AppWidgetManager.getInstance(context)
    return QuickCalls(
        addWidget = if (widgets?.isRequestPinAppWidgetSupported == true) {
            { widgets.requestPinAppWidget(ComponentName(context, JarvisWidget::class.java), null, null) }
        } else null,
        addTile = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            {
                context.getSystemService(StatusBarManager::class.java)?.requestAddTileService(
                    ComponentName(context, JarvisTile::class.java), context.getString(R.string.tile), Icon.createWithResource(context, R.drawable.tile_talk), context.mainExecutor,
                ) {}
            }
        } else null,
        chooseAssistant = {
            // Some phones leave the first page out.
            for (page in listOf(Settings.ACTION_VOICE_INPUT_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, Settings.ACTION_SETTINGS)) {
                try {
                    context.startActivity(Intent(page))
                    break
                } catch (_: ActivityNotFoundException) {
                    continue
                } catch (_: SecurityException) {
                    continue
                }
            }
        },
    )
}
