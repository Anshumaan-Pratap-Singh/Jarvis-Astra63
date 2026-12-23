package dev.jarvis.astra63.opening

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.res.ColorStateList
import android.os.Build
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import dev.jarvis.astra63.R
import dev.jarvis.astra63.look.Persona

/** A strip for the home screen: write to Jarvis on the left, or talk to him on the right. */
class JarvisWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = manager.updateAppWidget(ids, strip(context))

    internal companion object {
        /** Puts the colours of whoever is on into every strip. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, JarvisWidget::class.java))
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, strip(context))
        }

        fun strip(context: Context): RemoteViews {
            val who = Persona.saved(context)
            return RemoteViews(context.packageName, R.layout.widget).apply {
                setTextViewText(R.id.widget_ask, "Ask ${who.name}")
                setOnClickPendingIntent(R.id.widget_ask, Opening.Type.pending(context))
                setOnClickPendingIntent(R.id.widget_talk, Opening.Talk.pending(context))
                // Older phones can't tint a rounded shape from here, so there it keeps the colours of Iris.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setColorStateList(R.id.widget_ask, "setBackgroundTintList", ColorStateList.valueOf(who.field.ground.toArgb()))
                    setColorStateList(R.id.widget_talk, "setBackgroundTintList", ColorStateList.valueOf(who.field.main.toArgb()))
                    setTextColor(R.id.widget_ask, who.field.line.toArgb())
                    setTextColor(R.id.widget_talk, who.field.on.toArgb())
                }
            }
        }
    }
}
