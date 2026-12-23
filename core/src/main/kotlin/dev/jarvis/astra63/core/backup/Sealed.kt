package dev.jarvis.astra63.core.backup

import dev.jarvis.astra63.core.PartFailure
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

// A backup leaves the phone's private storage, so it can be locked with a password: AES-256-GCM, with the key made by
// PBKDF2. The file is the mark, the salt, the nonce and the locked text.

private val MARK = "JARVIS-BACKUP-1\n".toByteArray()
internal const val SALT = 16
private const val NONCE = 12
private const val ROUNDS = 600_000

/** Far more than 500 exchanges and every memory. Stops a hostile file from filling the phone's memory. */
const val LARGEST_BACKUP = 64 * 1024 * 1024

internal fun keyFrom(password: String, salt: ByteArray): SecretKeySpec {
    val spec = PBEKeySpec(password.toCharArray(), salt, ROUNDS, 256)
    return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
}

private fun cipher(mode: Int, password: String, salt: ByteArray, nonce: ByteArray): Cipher {
    return Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, keyFrom(password, salt), GCMParameterSpec(128, nonce))
        updateAAD(MARK)
    }
}

/** How backups were written before [writeArchive]. Only the tests still do, to show that old ones open. With an empty [password], plain text that anyone can read. */
fun sealed(text: String, password: String): ByteArray {
    if (password.isEmpty()) return text.toByteArray()
    val random = SecureRandom()
    val salt = ByteArray(SALT).also(random::nextBytes)
    val nonce = ByteArray(NONCE).also(random::nextBytes)
    val packed = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.toByteArray()) } }.toByteArray()
    return MARK + salt + nonce + cipher(Cipher.ENCRYPT_MODE, password, salt, nonce).doFinal(packed)
}

/** The text of a file from [sealed]. Throws [PartFailure] with what to do about it. */
fun unsealed(file: ByteArray, password: String): String {
    if (file.size < MARK.size || !file.copyOf(MARK.size).contentEquals(MARK)) return file.decodeToString()
    if (password.isEmpty()) throw PartFailure("This backup has a password. Write it in the box, then choose the file again.")
    val body = MARK.size + SALT + NONCE
    if (file.size <= body) throw PartFailure("This backup is damaged, so nothing was restored.")
    val salt = file.copyOfRange(MARK.size, MARK.size + SALT)
    val nonce = file.copyOfRange(MARK.size + SALT, body)
    try {
        val packed = cipher(Cipher.DECRYPT_MODE, password, salt, nonce).doFinal(file, body, file.size - body)
        return GZIPInputStream(ByteArrayInputStream(packed)).use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
                if (out.size() > LARGEST_BACKUP) throw PartFailure("This backup is too large to restore.")
            }
            out.toByteArray().decodeToString()
        }
    } catch (_: AEADBadTagException) {
        throw PartFailure("That password doesn’t open this backup. Check it, then try again.")
    } catch (failure: GeneralSecurityException) {
        throw PartFailure("This phone couldn’t open the backup.", failure)
    } catch (failure: IOException) {
        throw PartFailure("This backup is damaged, so nothing was restored.", failure)
    }
}
