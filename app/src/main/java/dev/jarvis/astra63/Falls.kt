package dev.jarvis.astra63

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.text.DateFormat
import java.util.Date

/**
 * Remembers where in the program the app broke down, for the speed report in settings. It keeps the kinds of error and
 * places in the code, never the message of an error, because that can hold the owner's words.
 */
internal object Falls {
    fun watch(context: Context) {
        val file = file(context)
        val usual = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                file.writeText(trace(error))
            } catch (_: Throwable) {
                // Nothing may keep Android from closing the app.
            }
            usual?.uncaughtException(thread, error)
        }
    }

    internal fun trace(error: Throwable) = generateSequence(error) { it.cause }.take(4).joinToString(", because of ") { each ->
        val places = each.stackTrace.filter { it.className.startsWith("dev.jarvis") }.ifEmpty { each.stackTrace.toList() }.take(3)
        each.javaClass.simpleName + places.joinToString("") { " at ${it.className.substringAfterLast('.')}:${it.lineNumber}" }
    }

    /** The last time that the app closed by accident, or null. */
    fun describe(context: Context): String? {
        val trace = file(context).takeIf { it.isFile }?.readText()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return trace?.let { "Last crash: $it." }
        val fall = context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 16).firstOrNull { it.reason in KINDS } ?: return null
        val at = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(fall.timestamp))
        val where = trace?.takeIf { fall.reason == ApplicationExitInfo.REASON_CRASH }?.let { " $it." }.orEmpty()
        return "Last closed by accident: $at, ${KINDS[fall.reason]}, using ${fall.pss / 1024} MB.$where"
    }

    private val KINDS = mapOf(
        ApplicationExitInfo.REASON_CRASH to "an error in the app", ApplicationExitInfo.REASON_CRASH_NATIVE to "an error in the model or voice engine",
        ApplicationExitInfo.REASON_ANR to "it stopped answering", ApplicationExitInfo.REASON_LOW_MEMORY to "the phone ran out of memory",
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE to "it couldn’t start",
    )

    private fun file(context: Context) = File(context.noBackupFilesDir, "last-crash.txt")
}
