package dev.jarvis.astra63.actions

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/** Something Android can tell Jarvis is missing. Alerts can't be relied on without the [essential] ones. */
enum class SetupNeed(val title: String, val explanation: String, val essential: Boolean) {
    Notifications(
        "Allow notifications",
        "I can’t ring until you allow notifications. Open Settings, Apps, Saraswati, Notifications, and turn them on.", true,
    ),
    RingingCategory(
        "Turn on “Timers and alarms”",
        "I can’t ring because the “Timers and alarms” notifications are off. Open Settings, Apps, Saraswati, Notifications, and turn them on.", true,
    ),
    ExactAlarms(
        "Allow alarms and reminders",
        "Android won’t let me set exact times. Open Settings, Apps, Special app access, Alarms & reminders, and allow Saraswati.", true,
    ),
    FullScreen(
        "Allow full-screen alerts",
        "Without this, an alarm on a locked phone shows as a notification instead of filling the screen.", false,
    ),
}

/**
 * A HyperOS setting that Android can't report, so the setup screen should always list it on a Xiaomi, Redmi or
 * POCO phone. Menu names differ slightly between HyperOS versions.
 */
enum class XiaomiStep(val title: String, val instruction: String) {
    Autostart("Turn on Autostart", "Turn on Autostart for Saraswati. Without it, alarms may not come back after the phone restarts."),
    Battery("Turn off battery limits", "Tap Battery saver, then No restrictions."),
    LockScreen(
        "Let alarms fill the lock screen",
        "Tap Other permissions, then allow “Show on Lock screen” and “Display pop-up windows while running in the background”.",
    ),
    Unused("Keep Saraswati active", "Turn off “Pause app activity if unused”."),
}

/** For the setup screen. Read [missing] again whenever the screen returns to the front. */
class ActionSetup(private val context: Context) {
    fun missing(): List<SetupNeed> {
        val notifications = AlertNotifications(context)
        return SetupNeed.entries.filter {
            when (it) {
                SetupNeed.Notifications -> notifications.blocked()
                SetupNeed.RingingCategory -> !notifications.blocked() && notifications.ringingIsOff()
                SetupNeed.ExactAlarms -> !AndroidScheduler(context).canBeExact()
                SetupNeed.FullScreen -> !notifications.canFillTheScreen()
            }
        }
    }

    /** Empty on phones from other makers. */
    val xiaomiSteps: List<XiaomiStep> =
        if (Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")) XiaomiStep.entries else emptyList()

    /** Opens the page for [need]. On Android 13 and later, ask for POST_NOTIFICATIONS before using this for notifications. */
    fun open(need: SetupNeed) = openFirst(
        when (need) {
            SetupNeed.Notifications -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            SetupNeed.RingingCategory -> Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).putExtra(Settings.EXTRA_CHANNEL_ID, AlertNotifications.RINGING)
            SetupNeed.ExactAlarms ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, self) else null
            SetupNeed.FullScreen ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, self) else null
        }
    )

    /** Xiaomi doesn't document these pages, so each one falls back to Jarvis's own page in Settings. */
    fun open(step: XiaomiStep) = openFirst(
        when (step) {
            XiaomiStep.Autostart -> Intent().setComponent(
                ComponentName(SECURITY_APP, "com.miui.permcenter.autostart.AutoStartManagementActivity")
            )
            XiaomiStep.LockScreen -> Intent("miui.intent.action.APP_PERM_EDITOR").setPackage(SECURITY_APP)
                .putExtra("extra_pkgname", context.packageName)
            XiaomiStep.Battery, XiaomiStep.Unused -> null
        }
    )

    private val self get() = Uri.fromParts("package", context.packageName, null)

    /** Returns false only when not even the app's settings page could be opened. */
    private fun openFirst(page: Intent?): Boolean =
        page != null && context.opens(page) || context.opens(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self))

    private companion object {
        const val SECURITY_APP = "com.miui.securitycenter"
    }
}
