package dev.jarvis.astra63.chat

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Attached
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Hands out files from a folder, as the file picker does. */
class FilesProvider : ContentProvider() {
    override fun onCreate() = true
    override fun getType(uri: Uri) = when (uri.lastPathSegment?.substringAfterLast('.')) {
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        "txt" -> "text/plain"
        else -> "application/octet-stream"
    }
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, arguments: Array<String>?, order: String?): Cursor =
        MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf(uri.lastPathSegment)) }
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(File(folder, uri.lastPathSegment!!), ParcelFileDescriptor.MODE_READ_ONLY)
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, arguments: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, arguments: Array<String>?) = 0

    companion object { lateinit var folder: File }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class)
class AttachTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val folder = File(context.cacheDir, "picked").also { it.mkdirs() }

    @Before fun setUp() {
        FilesProvider.folder = folder
        Robolectric.setupContentProvider(FilesProvider::class.java, "files.test")
        PDFBoxResourceLoader.init(context)
    }

    private fun read(name: String) = readAttached(context, Uri.parse("content://files.test/$name"))
    private fun why(name: String) = assertThrows(PartFailure::class.java) { read(name) }.message.orEmpty()

    private fun pdf(name: String, vararg pages: String, password: String? = null) = PDDocument().use { document ->
        for (words in pages) {
            val page = PDPage().also(document::addPage)
            PDPageContentStream(document, page).use {
                if (words.isEmpty()) return@use
                it.beginText()
                it.setFont(PDType1Font.HELVETICA, 12f)
                it.newLineAtOffset(72f, 700f)
                it.showText(words)
                it.endText()
            }
        }
        if (password != null) document.protect(StandardProtectionPolicy(password, password, AccessPermission()).also { it.encryptionKeyLength = 128 })
        document.save(File(folder, name))
    }

    @Test fun readsTheWordsOfAPdfPageByPage() {
        pdf("lease.pdf", "The rent is 900 pounds a month.", "The deposit is 1,100 pounds.")
        val paper = read("lease.pdf") as Attached.Paper
        assertEquals("lease.pdf", paper.name)
        assertEquals(listOf("The rent is 900 pounds a month.", "The deposit is 1,100 pounds."), paper.text.split('\u000C').map { it.trim() })
        assertTrue("Copies must not stay behind", context.cacheDir.listFiles().orEmpty().none { it.extension == "pdf" })
    }

    @Test fun saysWhyAPdfCannotBeRead() {
        pdf("scan.pdf", "")
        assertTrue("no text in it" in why("scan.pdf"))
        pdf("locked.pdf", "Secret words that nobody can read", password = "x")
        assertTrue("password" in why("locked.pdf"))
        File(folder, "broken.pdf").writeText("%PDF-1.4 nothing here")
        assertTrue("couldn’t open" in why("broken.pdf"))
    }

    @Test fun readsTextInAnyCommonForm() {
        File(folder, "notes.md").writeText("# Café\n\nOpen till five.")
        assertEquals("# Café\n\nOpen till five.", (read("notes.md") as Attached.Paper).text)
        assertEquals("Café", words("Café".toByteArray(charset("windows-1252"))))
        assertEquals("Café", words(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "Café".toByteArray(Charsets.UTF_16LE)))
        File(folder, "empty.txt").writeText("  \n")
        assertTrue("empty" in why("empty.txt"))
        File(folder, "app.apk").writeBytes(ByteArray(10))
        assertTrue(".apk" in why("app.apk"))
    }

    @Test fun makesPhotosSmall() {
        File(folder, "big.png").outputStream().use { Bitmap.createBitmap(3000, 1500, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val photo = read("big.png") as Attached.Photo
        val seen = BitmapFactory.decodeByteArray(photo.bytes, 0, photo.bytes.size)
        assertEquals(896 to 448, seen.width to seen.height)
    }

    @Test fun neverOpensAPath() {
        val own = File(context.filesDir, "private.txt").also { it.writeText("private") }
        assertThrows(PartFailure::class.java) { readAttached(context, Uri.fromFile(own)) }
    }
}
