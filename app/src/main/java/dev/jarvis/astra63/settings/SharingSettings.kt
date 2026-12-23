package dev.jarvis.astra63.settings

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import dev.jarvis.astra63.actions.opens
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.sharing.Guest
import dev.jarvis.astra63.core.sharing.SharingStore
import dev.jarvis.astra63.core.sharing.vercelPage
import dev.jarvis.astra63.look.Part
import dev.jarvis.astra63.look.Pill
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.SwitchRow
import dev.jarvis.astra63.look.WordButton
import dev.jarvis.astra63.look.WritingLine

/** A key that was just made. It is shown this once. */
internal data class NewKey(val name: String, val key: String)

/** @property address Where other AIs connect, or null while sharing is off. */
internal data class SharingState(val address: String? = null, val guests: List<Guest> = emptyList(), val newKey: NewKey? = null)

/** What the owner can do about other AIs using the memory. */
internal class SharingCalls(
    val openVercel: () -> Unit = {},
    val start: (address: String) -> Unit = {},
    val stop: () -> Unit = {},
    val allow: (name: String, mayAdd: Boolean) -> Unit = { _, _ -> },
    val cancel: (Guest) -> Unit = {},
    val copyAddress: () -> Unit = {},
    val copyKey: () -> Unit = {},
    val hideKey: () -> Unit = {},
)

/** Holds the phone's key for the server, so it is stored encrypted. */
internal class LockedSharing(context: Context) : SharingStore {
    private val locked = LockedText(context.getSharedPreferences("sharing", Context.MODE_PRIVATE), "state", "sharing_state")

    override fun read(): String? = locked.read()
    override fun write(state: String) {
        if (!locked.write(state)) throw PartFailure("This phone couldn’t store the key for sharing safely, so nothing was changed.")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SharingSettings(state: SharingState, busy: Boolean, calls: SharingCalls, stop: () -> Unit) = Part("Other AIs") {
    if (state.address == null) {
        var address by remember { mutableStateOf("") }
        Quiet(
            "Off. Claude and other AIs could search your memories and notes, and add to them, from anywhere. For that, a copy of all of them goes to a server of your own at Vercel. " +
                "Vercel, and every AI that you let in, can read it.",
        )
        SharingStep("1. Make the server", "Vercel opens with everything filled in. Add the free Turso database, choose a place in Europe, and press Deploy.") {
            Pill("Open Vercel", calls.openVercel, filled = false, enabled = !busy)
        }
        SharingStep("2. Start sharing", "Paste the server’s address. It ends in “vercel.app”.") {
            WritingLine(address, { address = it }, "Address", singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false))
            Pill("Start sharing", { calls.start(address) }, enabled = address.isNotBlank() && !busy)
        }
        return@Part
    }
    Quiet("On. The server’s copy follows this phone each time you open or leave Jarvis, so what you forget here goes there too.")
    val made = state.newKey
    if (made != null) {
        SharingStep("The key for ${made.name}", "Copy it now, because Jarvis won’t show it again. In ${made.name}, add a custom connector with the address, and choose an API key sent as Bearer.") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Copy the key", calls.copyKey)
                Pill("Copy the address", calls.copyAddress, filled = false)
                Pill("Done", calls.hideKey, filled = false)
            }
        }
        return@Part
    }
    for (guest in state.guests) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(guest.name, style = MaterialTheme.typography.titleMedium)
            val used = guest.usedAtMs?.let { "Last used: ${DateUtils.getRelativeTimeSpanString(it)}" } ?: "Not used yet"
            Quiet("${if (guest.mayAdd) "Can read and add" else "Can only read"}. $used.")
            WordButton("Cancel ${guest.name}’s key", { calls.cancel(guest) }, enabled = !busy)
        }
    }
    var name by remember(state.guests) { mutableStateOf("") }
    var mayAdd by remember { mutableStateOf(true) }
    SharingStep("Let another AI in", null) {
        WritingLine(name, { name = it }, "Its name", singleLine = true, hint = "Claude")
        SwitchRow("It may add notes too", mayAdd, { mayAdd = it })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Make a key", { calls.allow(name, mayAdd) }, enabled = name.isNotBlank() && !busy)
            Pill("Copy the address", calls.copyAddress, filled = false)
        }
    }
    WordButton("Stop sharing", stop, enabled = !busy)
}

@Composable
private fun SharingStep(title: String, text: String?, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    if (text != null) Quiet(text)
    content()
}

internal fun sharingCalls(context: Context, settings: SettingsViewModel): SharingCalls {
    fun copy(label: String, text: String, secret: Boolean) {
        val clip = ClipData.newPlainText(label, text)
        // Keeps the key out of the preview that Android shows after copying.
        if (secret) clip.description.extras = PersistableBundle().apply { putBoolean(SENSITIVE, true) }
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }
    return SharingCalls(
        openVercel = { settings.withPhoneCode { context.opens(Intent(Intent.ACTION_VIEW, vercelPage(it).toUri())) } },
        start = settings::startSharing, stop = settings::stopSharing, allow = settings::letIn, cancel = settings::shutOut,
        copyAddress = { settings.state.value.sharing.address?.let { copy("Address", it, secret = false) } },
        copyKey = { settings.state.value.sharing.newKey?.let { copy("Key", it.key, secret = true) } },
        hideKey = settings::hideKey,
    )
}

/** [ClipDescription.EXTRA_IS_SENSITIVE], which only has a name since Android 13. */
private const val SENSITIVE = "android.content.extra.IS_SENSITIVE"
