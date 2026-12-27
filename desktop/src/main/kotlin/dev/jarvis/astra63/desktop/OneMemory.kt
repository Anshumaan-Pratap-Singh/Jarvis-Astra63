package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.link.MemoryDesk
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.notes.LinkedNotes
import dev.jarvis.astra63.core.sharing.OnPc
import dev.jarvis.astra63.core.sharing.SharingStore
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** @property lastAtMs When this PC and the server were last the same. */
internal data class OneMemoryState(val on: Boolean = false, val lastAtMs: Long? = null, val problem: String? = null)

/**
 * One memory for this PC and the owner's phone, through the owner's own server. It only ever touches what Jarvis himself
 * remembers. Until the phone has given this PC a key, it does nothing at all.
 */
internal class OneMemory(
    folder: File, private val memory: LongTermMemory, private val notes: LinkedNotes, scope: CoroutineScope, open: (URL) -> HttpURLConnection, private val changed: () -> Unit,
) : MemoryDesk {
    private val kept = File(folder, "state")
    private val giver = File(folder, "phone")

    /** Holds this PC's key, so only the owner's Windows account can read it. */
    private val shared = OnPc(memory, notes, object : SharingStore {
        private var known: String? = null
        private var asked = false

        @Synchronized override fun read(): String? {
            if (!asked) {
                known = kept.takeIf { it.isFile }?.readBytes()?.let(::unlocked)?.toString(Charsets.UTF_8)
                asked = true
            }
            return known
        }

        @Synchronized override fun write(state: String) {
            save(kept, locked(state.toByteArray()))
            known = state
            asked = true
        }
    }, open)
    private val current = MutableStateFlow(OneMemoryState(shared.isOn, shared.lastAtMs))
    val state = current.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            var known = -1L
            var asked = 0L
            while (true) {
                if (shared.isOn) try {
                    val now = memory.changes() + notes.changes()
                    if (now != known || System.nanoTime() - asked > NEWS_NS) {
                        asked = System.nanoTime()
                        sync()
                        known = memory.changes() + notes.changes()
                    }
                } catch (_: PartFailure) {
                    // The memory can't be opened just now.
                }
                delay(LOOK_MS)
            }
        }
    }

    private suspend fun sync() {
        val problem = try {
            if (shared.sync()) changed()
            null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: PartFailure) {
            failure.message
        }
        current.value = OneMemoryState(shared.isOn, shared.lastAtMs, problem)
    }

    // Two phones have two memories, and those must never be mixed.
    override fun keyId(phone: String): String? = shared.keyId.takeIf { it.isEmpty() || from() == phone }

    override suspend fun join(phone: String, address: String, key: String): Unit = withContext(Dispatchers.IO) {
        if (!Regex("[\\w-]{43}").matches(key)) throw PartFailure("That isn’t a key.")
        save(giver, phone.toByteArray())
        shared.join(address, key)
        current.value = OneMemoryState(true)
    }

    /** The owner removed [phone] from this PC. What is remembered stays. */
    suspend fun left(phone: String) = withContext(Dispatchers.IO) {
        if (from() != phone) return@withContext
        shared.leave()
        current.value = OneMemoryState()
    }

    private fun from() = giver.takeIf { it.isFile }?.readText()

    /** All of it or none, also when the PC goes off meanwhile. */
    private fun save(file: File, bytes: ByteArray) {
        file.parentFile.mkdirs()
        val part = File(file.path + ".part")
        part.writeBytes(bytes)
        Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private companion object {
        const val LOOK_MS = 3_000L
        const val NEWS_NS = 15_000_000_000L
    }
}

internal fun OneMemoryState.says(): String = when {
    !on -> problem ?: "They stay on this PC. To share them with your phone, connect it, and switch on “Other AIs” there."
    lastAtMs == null -> problem ?: "Your phone and this PC are bringing their memories together."
    problem != null -> "Shared with your phone. I can’t reach the server just now, and catch up later."
    else -> "Shared with your phone, and last checked at ${DateFormat.getTimeInstance(DateFormat.SHORT, Locale.UK).format(Date(lastAtMs))}."
}
