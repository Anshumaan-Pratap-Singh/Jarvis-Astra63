package dev.jarvis.astra63.opening

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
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
        fun strip(context: Context): RemoteViews {
            return RemoteViews(context.packageName, R.layout.widget).apply {
                setTextViewText(R.id.widget_ask, "Ask ${Persona.NAME}")
                setOnClickPendingIntent(R.id.widget_ask, Opening.Type.pending(context))
                setOnClickPendingIntent(R.id.widget_talk, Opening.Talk.pending(context))
                // Older phones can't tint a rounded shape from here, so there it keeps its own colours.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setColorStateList(R.id.widget_ask, "setBackgroundTintList", ColorStateList.valueOf(Persona.field.ground.toArgb()))
                    setColorStateList(R.id.widget_talk, "setBackgroundTintList", ColorStateList.valueOf(Persona.field.main.toArgb()))
                    setTextColor(R.id.widget_ask, Persona.field.line.toArgb())
                    setTextColor(R.id.widget_talk, Persona.field.on.toArgb())
                }
            }
        }
    }
}
