package dev.jarvis.astra63.desktop

import com.sun.jna.platform.win32.Crypt32Util
import com.sun.jna.platform.win32.Win32Exception

internal val onWindows = System.getProperty("os.name").startsWith("Windows")

/** Only the same Windows account on the same PC can read it again. Elsewhere the folder itself is the owner's alone. */
internal fun locked(bytes: ByteArray): ByteArray = if (onWindows) Crypt32Util.cryptProtectData(bytes) else bytes

internal fun unlocked(bytes: ByteArray): ByteArray? = if (!onWindows) bytes else try {
    Crypt32Util.cryptUnprotectData(bytes)
} catch (_: Win32Exception) {
    null
}
