package dev.jarvis.astra63.core.knowledge

import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.LongBuffer
import java.nio.channels.FileChannel

/**
 * Finds articles by spoken name. A ZIM file sorts its titles by exact spelling, which misses about one title in
 * five once capitals and punctuation are lost, so this keeps one number per title: a hash of the normalised title
 * joined to its position in the pack. It takes eight bytes a title and is read from disk, not loaded.
 */
internal class TitleIndex private constructor(private val slots: LongBuffer) {
    /** Entries whose title probably matches [name]. The caller must confirm, because hashes can collide. */
    fun find(name: String): List<Int> {
        val wanted = slot(name, 0)
        var low = 0
        var high = slots.limit()
        while (low < high) {
            val middle = (low + high) ushr 1
            if (slots.get(middle) < wanted) low = middle + 1 else high = middle
        }
        return buildList {
            while (low < slots.limit() && size < MAX_MATCHES) {
                val found = slots.get(low++)
                if (found and ENTRY_MASK.inv() != wanted) break
                add((found and ENTRY_MASK).toInt())
            }
        }
    }

    companion object {
        /** Writes the index for [zim] to [file]. Takes one pass over the titles. [check] can cancel it. */
        fun build(zim: ZimFile, file: File, check: () -> Unit = {}) {
            var slots = LongArray(minOf(zim.entryCount, 1 shl 16))
            var count = 0
            fun add(name: String, entry: Int) {
                if (name.isEmpty()) return
                if (count == slots.size) slots = slots.copyOf(count * 2)
                slots[count++] = slot(name, entry)
            }
            zim.forEachArticle { entry, title ->
                if (entry % 1024 == 0) check()
                add(normalise(title), entry)
                // "Mercury (planet)" can also be asked for as "Mercury".
                title.withoutQualifier()?.let { add(normalise(it), entry) }
            }
            slots.sort(0, count)
            val bytes = ByteBuffer.allocate(64 * 1024)
            val partial = File(file.path + ".part")
            try {
                RandomAccessFile(partial, "rw").use { output ->
                    output.setLength(0)
                    fun flush() {
                        bytes.flip()
                        output.write(bytes.array(), 0, bytes.limit())
                        bytes.clear()
                    }
                    header(zim).forEach { bytes.putLong(it) }
                    for (index in 0 until count) {
                        if (!bytes.hasRemaining()) flush()
                        bytes.putLong(slots[index])
                    }
                    flush()
                    output.fd.sync()
                }
                if (!partial.renameTo(file)) throw BadPack("Couldn't save the title index")
            } finally {
                partial.delete()
            }
        }

        /** Returns null when [file] is missing or was made for a different pack. */
        fun open(zim: ZimFile, file: File): TitleIndex? {
            val expected = header(zim)
            if (file.length() < expected.size * 8L || file.length() % 8 != 0L || file.length() > MAX_BYTES) return null
            val slots = FileInputStream(file).channel.use {
                it.map(FileChannel.MapMode.READ_ONLY, 0, it.size()).asLongBuffer()
            }
            if (expected.indices.any { slots.get(it) != expected[it] }) return null
            slots.position(expected.size)
            return TitleIndex(slots.slice())
        }

        private fun header(zim: ZimFile) =
            longArrayOf(VERSION, zim.id.mostSignificantBits, zim.id.leastSignificantBits, zim.entryCount.toLong())

        /** FNV-1a, with the low bits replaced by the entry number. Shifted so that all slots sort as positive. */
        private fun slot(name: String, entry: Int): Long {
            var hash = -0x340d631b7bdddcdbL
            for (char in name) hash = (hash xor char.code.toLong()) * 0x100000001b3L
            hash = (hash xor (hash ushr 32)) * -0x61c8864680b583ebL
            return (hash and ENTRY_MASK.inv() and Long.MAX_VALUE) or entry.toLong()
        }

        private const val VERSION = 0x4a5449_0001L
        private const val ENTRY_MASK = (1L shl 28) - 1
        private const val MAX_MATCHES = 16
        private const val MAX_BYTES = 1L shl 30
    }
}

/** "Mercury" for "Mercury (planet)". Null when the title has no qualifier. */
internal fun String.withoutQualifier(): String? =
    if (endsWith(')')) substringBeforeLast(" (", "").ifEmpty { null } else null
