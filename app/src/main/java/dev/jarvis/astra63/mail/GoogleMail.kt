package dev.jarvis.astra63.mail

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import dev.jarvis.astra63.core.PartFailure
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * The owner's permission to read their Gmail. Google keeps it, on the phone and on its own pages, and gives out a key
 * that works for an hour. Jarvis asks for reading and nothing else, so Google refuses to send, change or delete.
 */
internal class GoogleMail(private val context: Context, private val settings: SharedPreferences) {
    private val client by lazy { Identity.getAuthorizationClient(context) }
    private val request by lazy { AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(READ_ONLY))).build() }
    @Volatile private var last: String? = null

    val signedIn get() = settings.getBoolean(SIGNED_IN, false)

    /** What Google wants to show the owner first, or null when it already agrees. */
    suspend fun begin(): PendingIntent? {
        val result = asked { client.authorize(request).wait() }
        if (result.hasResolution()) return result.pendingIntent
        accept(result)
        return null
    }

    /** The owner has answered Google. */
    fun finish(answer: Intent?) = try {
        accept(client.getAuthorizationResultFromIntent(answer))
    } catch (refused: ApiException) {
        throw PartFailure(reason(refused.statusCode))
    }

    /** The key for the next hour. [fresh] when the last one didn't work any more. */
    suspend fun token(fresh: Boolean): String {
        if (fresh) last?.let { old -> asked { client.clearToken(ClearTokenRequest.builder().setToken(old).build()).wait() } }
        val result = asked { client.authorize(request).wait() }
        return result.accessToken?.takeIf { !result.hasResolution() }?.also { last = it }
            ?: throw PartFailure("Google wants you to sign in again. Open Settings and choose Email.")
    }

    /** Jarvis forgets that it may read. */
    suspend fun leave() {
        settings.edit().putBoolean(SIGNED_IN, false).apply()
        val old = last ?: return
        last = null
        asked { client.clearToken(ClearTokenRequest.builder().setToken(old).build()).wait() }
    }

    /** What Google's page asks for, so that it knows this app: its fingerprint as pairs of digits. */
    fun fingerprint(): String = try {
        @Suppress("DEPRECATION")
        val signature = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
        } else {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }?.firstOrNull()
        signature?.let { MessageDigest.getInstance("SHA-1").digest(it.toByteArray()).joinToString(":") { byte -> "%02X".format(byte) } }.orEmpty()
    } catch (_: PackageManager.NameNotFoundException) {
        ""
    }

    private fun accept(result: AuthorizationResult) {
        // The owner can untick a permission on Google's page.
        if (result.accessToken == null || READ_ONLY !in result.grantedScopes) throw PartFailure("Google didn’t get your permission to read emails, so nothing has changed.")
        last = result.accessToken
        settings.edit().putBoolean(SIGNED_IN, true).apply()
    }

    private inline fun <T> asked(ask: () -> T): T = try {
        ask()
    } catch (refused: ApiException) {
        throw PartFailure(reason(refused.statusCode))
    }

    private fun reason(status: Int) = when (status) {
        CommonStatusCodes.CANCELED -> "You didn’t sign in, so nothing has changed."
        CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT -> "I couldn’t reach Google. Check your connection and try again."
        CommonStatusCodes.DEVELOPER_ERROR -> "Google doesn’t know this app yet. Do steps 1 and 2 first, with the same Google account, and wait a few minutes."
        CommonStatusCodes.API_NOT_CONNECTED -> "This phone’s Google Play services are missing or too old for this."
        else -> "Google didn’t let me sign in (error $status). Check steps 1 and 2, then try again."
    }

    private suspend fun <T> Task<T>.wait(): T = suspendCancellableCoroutine { waiting ->
        addOnSuccessListener { waiting.resume(it) }
        addOnFailureListener { waiting.resumeWithException(it) }
        addOnCanceledListener { waiting.cancel() }
    }

    private companion object {
        const val READ_ONLY = "https://www.googleapis.com/auth/gmail.readonly"
        const val SIGNED_IN = "gmail"
    }
}
