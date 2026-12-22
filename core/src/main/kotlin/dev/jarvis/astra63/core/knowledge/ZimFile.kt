package dev.jarvis.astra63.core.knowledge

import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/** The pack is damaged, unsupported or wrong about its own layout. */
internal class BadPack(message: String) : IOException(message)

/** Turns a zstd-compressed stream into a plain one. The app supplies the decoder. */
typealias Unzstd = (InputStream) -> InputStream

internal sealed interface ZimEntry {
    val path: String
    val title: String

    data class Page(
        override val path: String, override val title: String,
        val mimeType: String, val cluster: Int, val blob: Int,
    ) : ZimEntry

    data class Redirect(override val path: String, override val title: String, val target: Int) : ZimEntry
}

/**
 * A read-only view of a ZIM file, the openly documented format that Kiwix publishes. Only version 6 files
 * with the current namespaces are supported, which covers every pack that Jarvis offers.
 *
 * The file is untrusted: every position, count and length is checked before use, and only the parts that
 * an answer needs are read. Safe to use from several threads.
 */
internal class ZimFile(file: File, private val unzstd: Unzstd) : Closeable {
    private val channel = FileInputStream(file).channel
    private val size: Long
    val id: UUID
    val entryCount: Int
    private val clusterCount: Int
    private val entryPointers: Long
    private val clusterPointers: Long
    private val mimeTypes: List<String>

    init {
        try {
            size = channel.size()
            val header = bytes(0, HEADER)
            if (header.getInt(0) != MAGIC) throw BadPack("Not a ZIM file")
            if (header.getShort(4).toInt() != 6 || header.getShort(6) < 1) throw BadPack("Unsupported ZIM version")
            id = UUID(header.getLong(8), header.getLong(16))
            entryCount = count(header.getInt(24))
            clusterCount = count(header.getInt(28))
            entryPointers = table(header.getLong(32), entryCount)
            clusterPointers = table(header.getLong(48), clusterCount)
            mimeTypes = readMimeTypes(header.getLong(56))
        } catch (error: Throwable) {
            channel.close()
            throw error
        }
    }

    override fun close() = channel.close()

    /** Visits every article and article redirect in file order. */
    fun forEachArticle(visit: (index: Int, title: String) -> Unit) {
        val reader = Window()
        for (index in 0 until entryCount) {
            val (namespace, entry) = parseEntry(index, reader::bytes)
            if (namespace == ARTICLES && entry != null && (entry !is ZimEntry.Page || entry.isHtml())) {
                visit(index, entry.title)
            }
        }
    }

    fun entry(index: Int): ZimEntry? = parseEntry(index, ::bytes).second

    /** Follows redirects from [index] to an HTML page, or returns null when there isn't one. */
    fun article(index: Int): ZimEntry.Page? {
        var next = index
        repeat(MAX_REDIRECTS) {
            when (val entry = entry(next)) {
                is ZimEntry.Redirect -> next = entry.target
                is ZimEntry.Page -> return entry.takeIf { it.isHtml() }
                null -> return null
            }
        }
        return null
    }

    fun metadata(name: String): String? {
        var low = 0
        var high = entryCount - 1
        val wanted = "$METADATA/$name"
        while (low <= high) {
            val middle = (low + high) ushr 1
            val (namespace, entry) = parseEntry(middle, ::bytes)
            val order = compareUtf8("$namespace/${entry?.path.orEmpty()}", wanted)
            when {
                order < 0 -> low = middle + 1
                order > 0 -> high = middle - 1
                else -> return (entry as? ZimEntry.Page)?.let { String(read(it, MAX_METADATA), Charsets.UTF_8) }
            }
        }
        return null
    }

    /** The first [limit] bytes of [page]. */
    fun read(page: ZimEntry.Page, limit: Int): ByteArray {
        val start = pointer(clusterPointers, page.cluster, clusterCount)
        val info = bytes(start, 1).get(0).toInt()
        val width = if (info and EXTENDED != 0) 8 else 4
        val raw = Region(start + 1)
        val stream = when (info and 0x0f) {
            0, 1 -> raw
            ZSTD -> unzstd(raw)
            else -> throw BadPack("Unsupported compression")
        }
        return stream.use { input ->
            // A cluster starts with the offset of each blob, then the end of the last one.
            val first = input.offset(width)
            if (first % width != 0L || first > MAX_CLUSTER) throw BadPack("Blob list out of range")
            if (page.blob !in 0 until (first / width - 1).toInt()) throw BadPack("Blob out of range")
            input.skipExactly(page.blob.toLong() * width - if (page.blob > 0) width else 0)
            val from = if (page.blob == 0) first else input.offset(width)
            val to = input.offset(width)
            if (from < first || to < from) throw BadPack("Blob offsets out of order")
            if (stream !== raw && from > MAX_CLUSTER) throw BadPack("Cluster too large")
            input.skipExactly(from - (page.blob + 2L) * width)
            input.exactly(minOf(to - from, limit.toLong()).toInt())
        }
    }

    private fun parseEntry(index: Int, read: (Long, Int) -> ByteBuffer): Pair<Char, ZimEntry?> {
        if (index !in 0 until entryCount) throw BadPack("Entry out of range")
        val at = read(entryPointers + index * 8L, 8).getLong(0)
        if (at < HEADER || at >= size) throw BadPack("Entry pointer out of range")
        var length = minOf(TYPICAL_ENTRY.toLong(), size - at).toInt()
        while (true) {
            parseEntry(read(at, length))?.let { return it }
            if (length == MAX_ENTRY || at + length >= size) throw BadPack("Entry is not terminated")
            length = minOf(MAX_ENTRY.toLong(), size - at).toInt()
        }
    }

    /** Returns null when [data] ends before the entry does. Unknown kinds of entry have no value. */
    private fun parseEntry(data: ByteBuffer): Pair<Char, ZimEntry?>? {
        if (data.remaining() < 16) return null
        val type = data.getShort(0).toInt() and 0xffff
        val namespace = (data.get(3).toInt() and 0xff).toChar()
        val names = if (type == REDIRECT) 12 else 16
        val pathEnd = data.zeroFrom(names) ?: return null
        val titleEnd = data.zeroFrom(pathEnd + 1) ?: return null
        val path = data.text(names, pathEnd)
        val title = data.text(pathEnd + 1, titleEnd).ifEmpty { path }
        return namespace to when {
            type == REDIRECT -> ZimEntry.Redirect(path, title, data.getInt(8))
            type < mimeTypes.size -> ZimEntry.Page(path, title, mimeTypes[type], data.getInt(8), data.getInt(12))
            else -> null
        }
    }

    private fun readMimeTypes(at: Long): List<String> {
        if (at < HEADER || at >= size) throw BadPack("MIME list out of range")
        val data = bytes(at, minOf(MAX_MIME_LIST, size - at).toInt())
        return buildList {
            var start = 0
            while (true) {
                val end = data.zeroFrom(start) ?: throw BadPack("MIME list is not terminated")
                if (end == start) break
                add(data.text(start, end))
                start = end + 1
            }
        }
    }

    private fun count(value: Int) = if (value in 1..MAX_COUNT) value else throw BadPack("Count out of range")

    private fun table(at: Long, count: Int) =
        if (at in HEADER..size - count * 8L) at else throw BadPack("Pointer list out of range")

    private fun pointer(table: Long, index: Int, count: Int): Long {
        if (index !in 0 until count) throw BadPack("Index out of range")
        val at = bytes(table + index * 8L, 8).getLong(0)
        return if (at in HEADER until size) at else throw BadPack("Pointer out of range")
    }

    private fun bytes(at: Long, length: Int): ByteBuffer {
        if (at < 0 || at > size - length) throw BadPack("Read past the end")
        val buffer = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN)
        while (buffer.hasRemaining()) {
            if (channel.read(buffer, at + buffer.position()) < 0) throw BadPack("File is shorter than expected")
        }
        buffer.flip()
        return buffer
    }

    private fun InputStream.offset(width: Int): Long {
        val buffer = ByteBuffer.wrap(exactly(width)).order(ByteOrder.LITTLE_ENDIAN)
        val value = if (width == 8) buffer.getLong(0) else buffer.getInt(0).toLong() and 0xffffffffL
        return if (value > 0) value else throw BadPack("Offset out of range")
    }

    private fun InputStream.exactly(length: Int): ByteArray {
        val result = ByteArray(length)
        var done = 0
        while (done < length) {
            val count = read(result, done, length - done)
            if (count < 0) throw BadPack("Cluster ends early")
            done += count
        }
        return result
    }

    private fun InputStream.skipExactly(length: Long) {
        if (length < 0) throw BadPack("Blob overlaps the offset list")
        if (this is Region) return advance(length)
        val scratch = ByteArray(minOf(length, 64 * 1024L).toInt())
        var left = length
        while (left > 0) {
            val count = read(scratch, 0, minOf(left, scratch.size.toLong()).toInt())
            if (count < 0) throw BadPack("Cluster ends early")
            left -= count
        }
    }

    /** The file from [position] onwards. A cluster doesn't record its own compressed length. */
    private inner class Region(private var position: Long) : InputStream() {
        fun advance(length: Long) {
            if (length > size - position) throw BadPack("Cluster ends early")
            position += length
        }

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xff
        }

        override fun read(target: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            val count = channel.read(ByteBuffer.wrap(target, offset, length), position)
            if (count > 0) position += count
            return count
        }
    }

    /** Reads ahead in two places, because the scan alternates between pointers and entries in file order. */
    private inner class Window {
        private val blocks = arrayOfNulls<Pair<Long, ByteBuffer>>(2)

        fun bytes(at: Long, length: Int): ByteBuffer {
            val slot = if (length == 8) 0 else 1
            var (start, block) = blocks[slot] ?: (0L to EMPTY)
            if (at < start || at + length > start + block.limit()) {
                if (at < 0 || at > size - length) throw BadPack("Read past the end")
                start = at
                block = this@ZimFile.bytes(at, minOf(READ_AHEAD.toLong(), size - at).toInt())
                blocks[slot] = start to block
            }
            val from = (at - start).toInt()
            return block.duplicate().apply { position(from); limit(from + length) }
                .slice().order(ByteOrder.LITTLE_ENDIAN)
        }
    }

    private companion object {
        const val MAGIC = 72_173_914
        const val HEADER = 80
        const val REDIRECT = 0xffff
        const val ZSTD = 5
        const val EXTENDED = 0x10
        const val ARTICLES = 'C'
        const val METADATA = 'M'
        const val MAX_REDIRECTS = 5
        const val MAX_COUNT = 1 shl 26
        const val MAX_MIME_LIST = 64 * 1024L
        const val MAX_METADATA = 1024
        const val MAX_CLUSTER = 64L * 1024 * 1024
        const val TYPICAL_ENTRY = 256
        const val MAX_ENTRY = 4096
        const val READ_AHEAD = 256 * 1024
        val EMPTY: ByteBuffer = ByteBuffer.allocate(0)
    }
}

private fun ZimEntry.Page.isHtml() = mimeType == "text/html" || mimeType.startsWith("text/html;")

private fun ByteBuffer.zeroFrom(start: Int): Int? = (start until limit()).firstOrNull { get(it) == 0.toByte() }

private fun ByteBuffer.text(start: Int, end: Int): String {
    val copy = duplicate()
    copy.position(start)
    return String(ByteArray(end - start).also { copy.get(it) }, Charsets.UTF_8)
}

/** ZIM files sort by raw UTF-8 bytes, which differs from comparing Kotlin strings. */
private fun compareUtf8(left: String, right: String): Int {
    val a = left.toByteArray()
    val b = right.toByteArray()
    for (index in 0 until minOf(a.size, b.size)) {
        val order = (a[index].toInt() and 0xff) - (b[index].toInt() and 0xff)
        if (order != 0) return order
    }
    return a.size - b.size
}
