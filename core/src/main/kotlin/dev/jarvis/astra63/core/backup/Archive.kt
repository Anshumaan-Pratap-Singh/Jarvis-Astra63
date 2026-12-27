package dev.jarvis.astra63.core.backup

import dev.jarvis.astra63.core.PartFailure
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

// Since 0.4.7 a backup is a zip with the words in one file and the PDFs and pictures beside it. With a password, the zip is
// locked piece by piece, so that hundreds of megabytes never have to be in the phone's memory at once. Each piece has a
// number and says whether it is the last, so none can be left out or moved. The owner wants every backup to be a zip, so a
// locked one lies in a zip of its own.

private val LOCKED = "JARVIS-BACKUP-2\n".toByteArray()
private const val PIECE = 1024 * 1024
private const val TAG = 16
private const val SEALED = "saraswati-backup.jarvis"

/** A zip that somebody unpacked and packed again can have a folder around it all. */
private const val AROUND = "(?:[^/.][^/]*/)?"
/** A locked backup lies in a zip, and that can lie in another one. */
private const val DEEPEST = 2
private const val NO_BACKUP = "That isn’t a Saraswati backup, so nothing was restored."
private const val WORDS = "jarvis.json"
private val WORDS_WITHIN = Regex("${AROUND}jarvis\\.json")
private val BACKUP_WITHIN = Regex("$AROUND[^/.][^/]*\\.(?:jarvis|zip)", RegexOption.IGNORE_CASE)

/** Whatever doesn't look like a note's file is left out, so nothing can be written anywhere else. */
private val FILE = Regex("${AROUND}files/([0-9A-Za-z-]{1,64}\\.[0-9A-Za-z]{1,10})")

/** Stops a hostile file from filling the phone. */
private const val LARGEST_FILE = 512L * 1024 * 1024

/** Writes [words] and [files] to [out], locked with [password] unless it is empty. */
fun writeArchive(out: OutputStream, words: String, files: List<File>, password: String) {
    if (password.isEmpty()) return writeZip(out, words, files)
    ZipOutputStream(out).use { zip ->
        // What is locked can't be squeezed any more.
        zip.setLevel(Deflater.NO_COMPRESSION)
        zip.putNextEntry(ZipEntry(SEALED))
        val locked = LockedOutput(object : FilterOutputStream(zip) {
            override fun write(from: ByteArray, at: Int, count: Int) = zip.write(from, at, count)
            override fun close() = Unit
        }, password)
        writeZip(locked, words, files)
    }
}

private fun writeZip(out: OutputStream, words: String, files: List<File>) {
    ZipOutputStream(out).use { zip ->
        zip.putNextEntry(ZipEntry(WORDS))
        zip.write(words.toByteArray())
        for (file in files) if ("files/${file.name}".matches(FILE)) {
            zip.putNextEntry(ZipEntry("files/${file.name}"))
            file.inputStream().use { it.copyTo(zip) }
        }
    }
}

/**
 * Reads a backup of any age, also one that lies in a zip. [words] is called once, before any [file], which gets a file's name and what is in it.
 * Throws [PartFailure] with what to do about it.
 */
suspend fun readArchive(input: InputStream, password: String, words: suspend (String) -> Unit, file: suspend (name: String, content: InputStream) -> Unit) =
    read(input, password, deep = 0, words, file)

private suspend fun read(input: InputStream, password: String, deep: Int, words: suspend (String) -> Unit, file: suspend (name: String, content: InputStream) -> Unit) {
    val start = PushbackInputStream(input.buffered(), LOCKED.size)
    val mark = start.readUpTo(LOCKED.size).also(start::unread)
    val locked = mark.contentEquals(LOCKED)
    if (!locked && !(mark.size > 1 && mark[0] == 'P'.code.toByte() && mark[1] == 'K'.code.toByte())) {
        val all = start.readUpTo(LARGEST_BACKUP + 1)
        if (all.size > LARGEST_BACKUP) throw PartFailure("That file is too large to be a Saraswati backup.")
        return words(unsealed(all, password))
    }
    if (locked && password.isEmpty()) throw PartFailure("This backup has a password. Write it in the box, then choose the file again.")
    // Whoever packs a backup anew can put the files before the words, so those wait.
    val early = ArrayList<Pair<String, File>>()
    var trouble: PartFailure? = null
    try {
        val zip = ZipInputStream(if (locked) LockedInput(start, password) else start)
        var told = false
        while (true) {
            val entry = zip.nextEntry ?: break
            val name = FILE.matchEntire(entry.name)?.groupValues?.get(1)
            if (!told && entry.name.matches(WORDS_WITHIN)) {
                val text = zip.readUpTo(LARGEST_BACKUP + 1)
                if (text.size > LARGEST_BACKUP) throw PartFailure("This backup is too large to restore.")
                told = true
                words(text.decodeToString())
                for ((called, kept) in early) kept.inputStream().use { file(called, it) }
            } else if (name != null) {
                if (told) file(name, Limited(zip, LARGEST_FILE)) else {
                    val kept = File.createTempFile("backup", null)
                    early += name to kept
                    kept.outputStream().use { Limited(zip, LARGEST_FILE).copyTo(it) }
                }
            } else if (!told && deep < DEEPEST && !locked && entry.name.matches(BACKUP_WITHIN)) {
                try {
                    read(zip, password, deep + 1, words, file)
                    told = true
                } catch (failure: PartFailure) {
                    // Another file in there may be the one.
                    if (trouble == null || trouble.message == NO_BACKUP) trouble = failure
                }
            }
        }
        if (!told) throw trouble ?: PartFailure(NO_BACKUP)
    } catch (failure: IOException) {
        throw PartFailure("This backup is damaged, so some of it may be missing.", failure)
    } finally {
        early.forEach { it.second.delete() }
    }
}

private fun InputStream.readUpTo(most: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(minOf(64 * 1024, most))
    while (out.size() < most) {
        val read = read(buffer, 0, minOf(buffer.size, most - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

private class Limited(private val from: InputStream, private var left: Long) : InputStream() {
    override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) < 0) -1 else it[0].toInt() and 255 }
    override fun read(into: ByteArray, at: Int, most: Int): Int {
        val read = from.read(into, at, most)
        if (read > 0) left -= read
        if (left < 0) throw IOException("Too large")
        return read
    }
}

/** The key is new for each file, because the salt is, so counting the pieces is enough to never use a nonce twice. */
private class Pieces(private val key: SecretKeySpec) {
    private var number = 0L

    fun cipher(mode: Int, last: Boolean): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        val nonce = ByteBuffer.allocate(12).put(if (last) 1 else 0).position(4).putLong(number++).array()
        init(mode, key, GCMParameterSpec(8 * TAG, nonce))
        updateAAD(LOCKED)
    }
}

private class LockedOutput(out: OutputStream, password: String) : OutputStream() {
    private val out = DataOutputStream(out.buffered())
    private val pieces: Pieces
    private val piece = ByteArray(PIECE)
    private var filled = 0
    private var closed = false

    init {
        val salt = ByteArray(SALT).also(SecureRandom()::nextBytes)
        pieces = Pieces(keyFrom(password, salt))
        this.out.write(LOCKED)
        this.out.write(salt)
    }

    override fun write(byte: Int) = write(byteArrayOf(byte.toByte()), 0, 1)
    override fun write(from: ByteArray, at: Int, count: Int) {
        var done = 0
        while (done < count) {
            if (filled == PIECE) give(last = false)
            val some = minOf(PIECE - filled, count - done)
            from.copyInto(piece, filled, at + done, at + done + some)
            filled += some
            done += some
        }
    }

    private fun give(last: Boolean) {
        val shut = pieces.cipher(Cipher.ENCRYPT_MODE, last).doFinal(piece, 0, filled)
        out.writeInt(if (last) -shut.size else shut.size)
        out.write(shut)
        filled = 0
    }

    override fun close() {
        if (closed) return
        closed = true
        give(last = true)
        out.close()
    }
}

private class LockedInput(from: InputStream, password: String) : InputStream() {
    private val from = DataInputStream(from)
    private val pieces: Pieces
    private var piece = ByteArray(0)
    private var at = 0
    private var ended = false
    private var first = true

    init {
        try {
            this.from.readFully(ByteArray(LOCKED.size))
            pieces = Pieces(keyFrom(password, ByteArray(SALT).also(this.from::readFully)))
        } catch (_: EOFException) {
            throw PartFailure("This backup is damaged, so nothing was restored.")
        }
    }

    override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) < 0) -1 else it[0].toInt() and 255 }
    override fun read(into: ByteArray, offset: Int, most: Int): Int {
        if (most == 0) return 0
        while (at == piece.size) {
            if (ended) return -1
            next()
        }
        val some = minOf(most, piece.size - at)
        piece.copyInto(into, offset, at, at + some)
        at += some
        return some
    }

    private fun next() {
        val told = from.readInt()
        ended = told < 0
        val size = if (ended) -told else told
        if (size !in TAG..PIECE + TAG) throw IOException("Damaged")
        val shut = ByteArray(size).also(from::readFully)
        piece = try {
            pieces.cipher(Cipher.DECRYPT_MODE, ended).doFinal(shut)
        } catch (failure: GeneralSecurityException) {
            throw if (first) PartFailure("That password doesn’t open this backup. Check it, then try again.") else IOException("Damaged", failure)
        }
        first = false
        at = 0
    }
}
