package dev.jarvis.astra63.core.actions

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.UTFDataFormatException
import java.time.DateTimeException
import java.time.LocalDateTime

/**
 * The saved timers, alarms and reminders, in two small private files that are replaced whole.
 *
 * [schedule] holds times only and must be readable before the first unlock after a restart, so that a morning
 * alarm still sounds. The owner's wording is private, so it goes in the file from [labels], which is null
 * until the phone is unlocked.
 */
class AlertFiles(private val schedule: File, private val labels: () -> File?) {
    /** [damaged] stays true until the owner has been told that saved alerts were lost. */
    data class Contents(val alerts: List<Alert> = emptyList(), val nextId: Long = 1, val damaged: Boolean = false)

    fun read(): Contents {
        val contents = try {
            val bytes = readIfPresent(schedule) ?: return Contents()
            decode(bytes)
        } catch (_: Damaged) {
            // Ids restart from the clock so that an old Android alarm can't match a new alert.
            Contents(nextId = System.currentTimeMillis(), damaged = true)
        } catch (failure: IOException) {
            throw dev.jarvis.astra63.core.PartFailure("I couldn’t read your timers, alarms and reminders.", failure)
        }
        val words = readLabels()
        return contents.copy(alerts = contents.alerts.map {
            if (it.labelLocked && words != null) it.copy(label = words[it.id], labelLocked = false) else it
        })
    }

    fun write(contents: Contents) {
        labels()?.let { file ->
            val old = readLabels().orEmpty()
            val words = contents.alerts.mapNotNull { alert -> (alert.label ?: old[alert.id])?.let { alert.id to it } }
            if (words.toMap() != old) replace(file) {
                writeInt(words.size)
                for ((id, text) in words) { writeLong(id); writeUTF(text.take(MAX_LABEL)) }
            }
        }
        replace(schedule) {
            writeInt(VERSION)
            writeLong(contents.nextId)
            writeBoolean(contents.damaged)
            writeInt(contents.alerts.size)
            for (alert in contents.alerts) {
                writeLong(alert.id)
                writeByte(alert.kind.ordinal)
                writeLong(alert.dueMs)
                writeUTF(alert.localTime?.toString().orEmpty())
                writeBoolean(alert.countdown != null)
                alert.countdown?.let { writeLong(it.lengthMs); writeLong(it.endsAtElapsedMs); writeInt(it.boot) }
                writeBoolean(alert.label != null || alert.labelLocked)
                writeBoolean(alert.missed)
            }
        }
    }

    private class Damaged : Exception()

    private fun decode(bytes: ByteArray): Contents = try {
        DataInputStream(ByteArrayInputStream(bytes)).run {
            if (readInt() != VERSION) throw Damaged()
            val nextId = readLong()
            val damaged = readBoolean()
            val alerts = List(readInt().also { if (it !in 0..10_000) throw Damaged() }) {
                Alert(
                    id = readLong(),
                    kind = AlertKind.entries.getOrNull(readByte().toInt()) ?: throw Damaged(),
                    dueMs = readLong(),
                    localTime = readUTF().ifEmpty { null }?.let(LocalDateTime::parse),
                    countdown = if (readBoolean()) Countdown(readLong(), readLong(), readInt()) else null,
                    labelLocked = readBoolean(),
                    missed = readBoolean(),
                )
            }
            Contents(alerts, nextId, damaged)
        }
    } catch (_: EOFException) {
        throw Damaged()
    } catch (_: UTFDataFormatException) {
        throw Damaged()
    } catch (_: DateTimeException) {
        throw Damaged()
    }

    /** Null when the phone is locked. A damaged file only loses wording, never an alarm. */
    private fun readLabels(): Map<Long, String>? {
        val file = labels() ?: return null
        return try {
            val bytes = readIfPresent(file) ?: return emptyMap()
            DataInputStream(ByteArrayInputStream(bytes)).run { List(readInt()) { readLong() to readUTF() }.toMap() }
        } catch (_: IOException) {
            emptyMap()
        } catch (_: IllegalArgumentException) {
            emptyMap()
        }
    }

    private fun readIfPresent(file: File): ByteArray? = if (file.exists()) file.readBytes() else null

    /** Writes beside the file, then swaps it in, so a crash leaves the old or the new version and never half of one. */
    private fun replace(file: File, write: DataOutputStream.() -> Unit) {
        val bytes = ByteArrayOutputStream().also { DataOutputStream(it).write() }.toByteArray()
        file.parentFile?.mkdirs()
        val next = File(file.path + ".new")
        try {
            FileOutputStream(next).use {
                it.write(bytes)
                it.fd.sync()
            }
            if (!next.renameTo(file)) throw IOException("The file could not be replaced")
        } finally {
            next.delete()
        }
    }

    private companion object {
        const val VERSION = 1
        const val MAX_LABEL = 500
    }
}
