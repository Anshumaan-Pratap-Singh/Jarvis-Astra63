package dev.jarvis.astra63.settings

import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import dev.jarvis.astra63.actions.opens
import dev.jarvis.astra63.look.Block
import dev.jarvis.astra63.look.Pill
import dev.jarvis.astra63.look.Quiet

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MailSettings(signedIn: Boolean, busy: Boolean, calls: MailCalls) {
    if (signedIn) {
        Text("Jarvis can read your Gmail.", style = MaterialTheme.typography.titleMedium)
        Quiet("Google doesn’t let it send, change or delete anything. Ask “any new emails?”, “did Sam reply?” or “read the latest one”. Emails go from Google to this phone and nowhere else. If Google won’t give them out, switch Gmail on for this app on its Gmail page.", Modifier.padding(top = 6.dp, bottom = 20.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Sign out", calls.signOut, filled = false, enabled = !busy)
            Pill("Open the Gmail page", calls.openGmail, filled = false)
        }
        return
    }
    Quiet("Jarvis can read your Gmail when you ask about it. Google won’t let it send, change or delete anything. Because this app isn’t in a shop, you first tell Google about it, once.")
    Step("1. Tell Google about this app", "Open Google’s page, choose Android, paste the app’s name and its fingerprint, and continue.") {
        Pill("Copy the name", calls.copyName, filled = false)
        Pill("Copy the fingerprint", calls.copyFingerprint, filled = false)
        Pill("Open Google’s page", calls.openApp, filled = false)
    }
    Step("2. Switch Gmail on for it", "Choose the same project at the top of the page, then press Enable.") { Pill("Open the Gmail page", calls.openGmail, filled = false) }
    Step("3. Sign in", "Use the same Google account. Google may need a few minutes after step 2.") { Pill("Sign in with Google", calls.signIn, enabled = !busy) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Step(title: String, text: String, buttons: @Composable () -> Unit) = Block {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Quiet(text)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
}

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
