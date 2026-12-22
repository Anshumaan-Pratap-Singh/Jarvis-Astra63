package dev.jarvis.astra63.core.knowledge

import com.github.luben.zstd.ZstdInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** The committed test pack. See make_tiny_zim.py beside it. */
internal val tinyPack: ByteArray by lazy {
    TinyPack::class.java.getResourceAsStream("/knowledge/tiny.zim")!!.use { it.readBytes() }
}

private object TinyPack

internal val zstd: Unzstd = { ZstdInputStream(it) }

internal fun sha256(bytes: ByteArray) =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

internal fun openTiny(folder: File, bytes: ByteArray = tinyPack): Pair<ZimFile, ArticleFinder> {
    val file = File(folder, "pack.zim").apply { writeBytes(bytes) }
    val zim = ZimFile(file, zstd)
    try {
        val index = File(folder, "pack.titles").apply { delete() }
        TitleIndex.build(zim, index)
        return zim to ArticleFinder(zim, TitleIndex.open(zim, index)!!)
    } catch (error: Throwable) {
        zim.close()
        throw error
    }
}

internal class Reply(val status: Int, val body: ByteArray = ByteArray(0), val headers: Map<String, String> = emptyMap()) {
    constructor(body: String) : this(200, body.toByteArray())
}

/** Stands in for the network and records what was sent. */
internal class FakeWeb(private val answer: (URL, HttpURLConnection) -> Reply) {
    val requests = mutableListOf<HttpURLConnection>()
    val sent = ByteArrayOutputStream()

    fun open(url: URL): HttpURLConnection = object : HttpURLConnection(url) {
        private val reply by lazy { answer(url, this) }
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = reply.status
        override fun getInputStream(): InputStream = ByteArrayInputStream(reply.body)
        override fun getOutputStream() = sent
        override fun getHeaderField(name: String?) = reply.headers[name]
    }.also { requests += it }
}
