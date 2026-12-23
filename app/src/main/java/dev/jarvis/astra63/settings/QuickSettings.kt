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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import dev.jarvis.astra63.R
import dev.jarvis.astra63.look.Part
import dev.jarvis.astra63.look.Pill
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.WritingLine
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

@Composable
internal fun QuickOpening(calls: QuickCalls) = Part("Opening Jarvis quickly") {
    Quiet("Hold the app’s icon to talk or type at once. Or put Jarvis somewhere closer.")
    calls.addWidget?.let { Pill("Add a widget to the home screen", it, filled = false) }
    if (calls.addTile != null) Pill("Add a tile to the quick settings", calls.addTile, filled = false)
    else Quiet("For a tile, pull down the quick settings, tap Edit, and drag “Talk to Jarvis” in.")
    Quiet("To open Jarvis with the assistant gesture, choose it as the phone’s digital assistant app. It then replaces Gemini or Google there.")
    Pill("Choose the assistant app", calls.chooseAssistant, filled = false)
}

@Composable
internal fun BackupSettings(state: SettingsState, calls: SettingsCalls) = Part("Backup") {
    var password by remember { mutableStateOf("") }
    Quiet("Saves the chat and what Jarvis remembers in one file, where you choose. Models, settings and your Tavily key aren’t in it.")
    WritingLine(
        password, { password = it }, "Password (optional)", singleLine = true, hide = PasswordVisualTransformation(),
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
    )
    Quiet(if (password.isEmpty()) "Without a password, anyone with the file can read it." else "Nobody can open the file without this password, and it can’t be recovered.")
    Pill("Save a backup", { calls.saveBackup(password); password = "" }, filled = false, enabled = !state.busy)
    Pill("Restore a backup", { calls.restoreBackup(password); password = "" }, filled = false, enabled = !state.busy)
    Quiet("Restoring adds to what is here and deletes nothing. It also brings back anything you’ve deleted since the backup.")
}
