package dev.jarvis.astra63.settings

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import androidx.core.net.toUri
import dev.jarvis.astra63.actions.opens
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.sharing.Asked
import dev.jarvis.astra63.core.sharing.Guest
import dev.jarvis.astra63.core.sharing.SharingStore
import dev.jarvis.astra63.core.sharing.vercelPage

/** A key that was just made. It is shown this once. */
internal data class NewKey(val name: String, val key: String)

/**
 * @property address Where other AIs connect, or null while sharing is off.
 * @property onSite Whether the server holds the main copy, so that this phone only follows it.
 * @property asked What they ask to have forgotten or corrected.
 * @property occupied A server that holds memories which this phone can't open. The owner decides what happens to them.
 */
internal data class SharingState(val address: String? = null, val onSite: Boolean = false, val guests: List<Guest> = emptyList(), val newKey: NewKey? = null, val asked: List<Asked> = emptyList(), val occupied: String? = null)

/** What the owner can do about other AIs using the memory. */
internal class SharingCalls(
    val openVercel: () -> Unit = {},
    val start: (address: String) -> Unit = {},
    val startAfresh: () -> Unit = {},
    val stop: () -> Unit = {},
    val allow: (name: String, mayAdd: Boolean) -> Unit = { _, _ -> },
    val cancel: (Guest) -> Unit = {},
    val answer: (Asked, yes: Boolean) -> Unit = { _, _ -> },
    val answerAll: (List<Asked>, yes: Boolean) -> Unit = { _, _ -> },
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

internal fun sharingCalls(context: Context, settings: SettingsViewModel): SharingCalls {
    fun copy(label: String, text: String, secret: Boolean) {
        val clip = ClipData.newPlainText(label, text)
        // Keeps the key out of the preview that Android shows after copying.
        if (secret) clip.description.extras = PersistableBundle().apply { putBoolean(SENSITIVE, true) }
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }
    return SharingCalls(
        openVercel = { settings.withPhoneCode { context.opens(Intent(Intent.ACTION_VIEW, vercelPage(it).toUri())) } },
        start = settings::startSharing, startAfresh = settings::startAfresh, stop = settings::stopSharing, allow = settings::letIn, cancel = settings::shutOut, answer = settings::answer, answerAll = settings::answer,
        copyAddress = { settings.state.value.sharing.address?.let { copy("Address", it, secret = false) } },
        copyKey = { settings.state.value.sharing.newKey?.let { copy("Key", it.key, secret = true) } },
        hideKey = settings::hideKey,
    )
}

/** [ClipDescription.EXTRA_IS_SENSITIVE], which only has a name since Android 13. */
private const val SENSITIVE = "android.content.extra.IS_SENSITIVE"
