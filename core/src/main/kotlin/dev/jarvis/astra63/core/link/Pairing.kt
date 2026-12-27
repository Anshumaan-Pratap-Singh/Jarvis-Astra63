package dev.jarvis.astra63.core.link

import dev.jarvis.astra63.core.PartFailure
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** A phone that the owner has let in. [id] is the key that the way itself has proved to be its. */
data class PairedPhone(val id: String, val name: String, val sinceMs: Long)

/** What a phone keeps of its computer. [place] says how to find it, and holds the key that only that computer can prove. */
data class PairedComputer(val place: String, val name: String)

/** What the computer shows for the phone to read: where it is, and a secret that works once. */
data class PairingCode(val place: String, val secret: String) {
    override fun toString() = "$MARK$place.$secret"

    companion object {
        private const val MARK = "JARVIS-PC:"

        /** Throws [PartFailure] when [text] isn't the code from Jarvis on a computer. */
        fun read(text: String): PairingCode {
            val parts = text.filterNot { it.isWhitespace() }.takeIf { it.startsWith(MARK, ignoreCase = true) }?.drop(MARK.length)?.split('.')
            if (parts?.size != 2 || parts.any { it.isEmpty() }) throw PartFailure("That isn’t the code from Saraswati on your PC. There it’s under “Your phone”.")
            return PairingCode(parts[0], parts[1])
        }
    }
}

/**
 * Lets one new phone in while the owner has the code on the screen.
 *
 * The code is good for ten minutes, one phone and five tries.
 */
class PairingDesk(private val now: () -> Long = System::currentTimeMillis) {
    private class Offer(val secret: String, val until: Long, var tries: Int = MOST_TRIES)

    private var offer: Offer? = null

    @Synchronized fun open(place: String): PairingCode {
        val secret = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(20).also(SecureRandom()::nextBytes))
        offer = Offer(secret, now() + GOOD_MS)
        return PairingCode(place, secret)
    }

    @Synchronized fun close() {
        offer = null
    }

    /** Whether the phone knows the secret. When it does, nobody else can use it any more. */
    @Synchronized fun admits(secret: String?): Boolean {
        val open = offer ?: return false
        val fine = now() < open.until && secret != null && MessageDigest.isEqual(secret.toByteArray(), open.secret.toByteArray())
        if (fine || now() >= open.until || --open.tries == 0) offer = null
        return fine
    }

    companion object {
        const val GOOD_MS = 10 * 60_000L
        private const val MOST_TRIES = 5
    }
}
