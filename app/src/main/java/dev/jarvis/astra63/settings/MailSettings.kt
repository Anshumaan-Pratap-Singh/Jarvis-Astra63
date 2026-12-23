package dev.jarvis.astra63.settings

import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import dev.jarvis.astra63.actions.opens

/** What the owner can do about emails. */
internal class MailCalls(
    val signIn: () -> Unit = {},
    val signOut: () -> Unit = {},
    val copyName: () -> Unit = {},
    val copyFingerprint: () -> Unit = {},
    /** Google's page where the owner tells it about this app, and the one where they switch Gmail on for it. */
    val openApp: () -> Unit = {},
    val openGmail: () -> Unit = {},
)

private const val APP_PAGE = "https://console.cloud.google.com/auth/overview/personal"
private const val GMAIL_PAGE = "https://console.cloud.google.com/apis/library/gmail.googleapis.com"

/** @param show Opens Google's question to the owner. */
internal fun mailCalls(context: Context, settings: SettingsViewModel, show: (PendingIntent) -> Unit): MailCalls {
    fun copy(label: String, text: String) = context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
    fun open(page: String) {
        context.opens(Intent(Intent.ACTION_VIEW, page.toUri()))
    }
    return MailCalls(
        signIn = { settings.signIn(show) }, signOut = { settings.signOut() },
        copyName = { copy("App name", context.packageName) }, copyFingerprint = { copy("Fingerprint", settings.fingerprint) },
        openApp = { open(APP_PAGE) }, openGmail = { open(GMAIL_PAGE) },
    )
}
