package dev.jarvis.astra63.knowledge

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.knowledge.looksLikeTavilyKey
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The web search switch, off by default, and the owner's own Tavily key, which is optional. The key is stored
 * encrypted, and the key that encrypts it stays in the Android Keystore. Never log or display a saved key.
 */
class WebSearchSettings(context: Context) {
    private val saved = context.getSharedPreferences("web_search", Context.MODE_PRIVATE)

    init {
        // Up to version 0.3 web search used Brave, whose keys are no use to Tavily.
        if (saved.contains("brave_key")) saved.edit().clear().apply()
    }

    var enabled: Boolean
        get() = saved.getBoolean(ENABLED, false)
        set(value) = saved.edit().putBoolean(ENABLED, value).apply()

    val hasKey: Boolean get() = saved.contains(KEY)

    /** Throws [PartFailure] when [key] can't be a Tavily key or can't be saved safely. */
    suspend fun saveKey(key: String) = withContext(Dispatchers.IO) {
        val trimmed = key.trim()
        if (!looksLikeTavilyKey(trimmed)) throw PartFailure("That doesn’t look like a Tavily key. They start with “tvly-”.")
        val stored = attempt {
            val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, secret() ?: newSecret()) }
            val encrypted = cipher.doFinal(trimmed.toByteArray())
            saved.edit().putString(KEY, encode(cipher.iv) + ":" + encode(encrypted)).commit()
        }
        if (stored != true) throw PartFailure("Jarvis couldn’t save your key safely, so it wasn’t kept.")
    }

    suspend fun removeKey() = withContext(Dispatchers.IO) {
        saved.edit().remove(KEY).commit()
        // If this fails, the encrypted copy is already gone, so what remains protects nothing.
        attempt { keystore().deleteEntry(ALIAS) }
        Unit
    }

    /**
     * For [dev.jarvis.astra63.core.knowledge.TavilySearch]: the owner's key, or null to search without one. Throws
     * [PartFailure] when it may not search.
     */
    suspend fun key(): String? = withContext(Dispatchers.IO) {
        if (!enabled) throw PartFailure("Web search is switched off. You can turn it on in settings.")
        val stored = saved.getString(KEY, null) ?: return@withContext null
        attempt {
            val (iv, encrypted) = stored.split(':').map { Base64.decode(it, Base64.NO_WRAP) }
            val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, iv)) }
            String(cipher.doFinal(encrypted))
        } ?: throw PartFailure("Jarvis couldn’t read your Tavily key. Remove it in settings, or add it again.")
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
    private fun secret() = keystore().getKey(ALIAS, null) as SecretKey?

    private fun newSecret(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply {
        init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
    }.generateKey()

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private companion object {
        const val ENABLED = "enabled"
        const val KEY = "tavily_key"
        const val ALIAS = "tavily_key"
        const val PROVIDER = "AndroidKeyStore"
        const val CIPHER = "AES/GCM/NoPadding"
    }
}
