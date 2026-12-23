package dev.jarvis.astra63.settings

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * One secret that is stored encrypted. The key that encrypts it stays in the Android Keystore under the name [alias].
 * Call it off the main thread.
 */
internal class LockedText(private val saved: SharedPreferences, private val name: String, private val alias: String) {
    val exists: Boolean get() = saved.contains(name)

    /** Whether [text] could be stored safely. If not, nothing changes. */
    fun write(text: String): Boolean = attempt {
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, secret() ?: newSecret()) }
        val encrypted = cipher.doFinal(text.toByteArray())
        saved.edit().putString(name, encode(cipher.iv) + ":" + encode(encrypted)).commit()
    } == true

    /** Null when there is nothing or it can't be read. */
    fun read(): String? {
        val stored = saved.getString(name, null) ?: return null
        return attempt {
            val (iv, encrypted) = stored.split(':').map { Base64.decode(it, Base64.NO_WRAP) }
            val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, iv)) }
            String(cipher.doFinal(encrypted))
        }
    }

    fun remove() {
        saved.edit().remove(name).commit()
        // If this fails, the encrypted copy is already gone, so what remains protects nothing.
        attempt { keystore().deleteEntry(alias) }
    }

    /** Null when the keystore or the saved copy is unusable. Android reports some keystore faults as unchecked. */
    private inline fun <T> attempt(use: () -> T): T? = try {
        use()
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    }

    private fun keystore() = KeyStore.getInstance(PROVIDER).apply { load(null) }
    private fun secret() = keystore().getKey(alias, null) as SecretKey?

    private fun newSecret(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply {
        init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
    }.generateKey()

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val CIPHER = "AES/GCM/NoPadding"
    }
}
