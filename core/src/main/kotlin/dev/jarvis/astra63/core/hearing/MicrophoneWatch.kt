package dev.jarvis.astra63.core.hearing

import dev.jarvis.astra63.core.PartFailure

/** Notices when an open microphone gives nothing usable, so Jarvis never looks as if it is listening when it is not. */
class MicrophoneWatch(openedAtMs: Long) {
    private var lastReadMs = openedAtMs
    private var silentSinceMs = openedAtMs
    private var heardAnything = false
    private var blockedSinceMs: Long? = null

    /** [count] is what the read returned: samples, zero, or a negative error. [hasSound] is false when they were all zero. */
    fun onRead(count: Int, hasSound: Boolean, nowMs: Long) {
        if (count < 0) throw PartFailure(STOPPED)
        if (count == 0) {
            if (nowMs - lastReadMs >= STALL_MS) throw PartFailure(STOPPED)
            return
        }
        lastReadMs = nowMs
        heardAnything = heardAnything || hasSound
        // Android sends pure zeros when the owner has switched off microphone access for the whole phone.
        if (!heardAnything && nowMs - silentSinceMs >= SILENT_MS) throw PartFailure(NOTHING)
    }

    /** [blocked] is true while Android gives the microphone to another app and sends Jarvis silence. */
    fun onBlocked(blocked: Boolean, nowMs: Long) {
        if (!blocked) {
            blockedSinceMs = null
            return
        }
        val since = blockedSinceMs ?: nowMs.also { blockedSinceMs = it }
        if (nowMs - since >= BLOCKED_MS) throw PartFailure(BUSY)
    }

    companion object {
        const val NO_PERMISSION = "Saraswati needs permission to use the microphone. You can allow it in the app’s settings."
        const val BUSY = "Another app is using the microphone. Close it and try again."
        const val STOPPED = "The microphone stopped working. Try again."
        const val NOTHING = "Saraswati can’t hear anything. Check that microphone access is on in Quick Settings."
        private const val STALL_MS = 2_000L
        private const val SILENT_MS = 3_000L
        private const val BLOCKED_MS = 1_000L
    }
}
