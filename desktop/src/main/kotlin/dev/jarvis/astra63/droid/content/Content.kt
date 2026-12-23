package dev.jarvis.astra63.droid.content

import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Where Jarvis keeps things on this PC. */
internal class Context(folder: File) {
    val applicationContext get() = this
    val noBackupFilesDir = folder
    val cacheDir = File(folder, "cache")
    val assets = Assets()
    val contentResolver = Any()
    private val opened = HashMap<String, SharedPreferences>()

    @Suppress("UNUSED_PARAMETER") fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        synchronized(opened) { opened.getOrPut(name) { SharedPreferences(File(noBackupFilesDir, "$name.json")) } }

    companion object {
        const val MODE_PRIVATE = 0
    }
}

/** What comes with the app. */
internal class Assets {
    fun open(name: String): InputStream = Assets::class.java.classLoader.getResourceAsStream(name) ?: throw FileNotFoundException(name)
}

/** Small settings in a file of their own. A damaged file only loses the settings. */
internal class SharedPreferences(private val file: File) {
    private val all = try {
        if (file.isFile) JsonParser.parseString(file.readText()).asJsonObject else JsonObject()
    } catch (_: JsonParseException) {
        JsonObject()
    } catch (_: IllegalStateException) {
        JsonObject()
    } catch (_: IOException) {
        JsonObject()
    }

    @Synchronized private fun find(key: String): JsonPrimitive? = all.get(key) as? JsonPrimitive
    fun getString(key: String, other: String?): String? = find(key)?.takeIf { it.isString }?.asString ?: other
    fun getInt(key: String, other: Int): Int = find(key)?.takeIf { it.isNumber }?.asInt ?: other
    fun getFloat(key: String, other: Float): Float = find(key)?.takeIf { it.isNumber }?.asFloat ?: other
    fun getLong(key: String, other: Long): Long = find(key)?.takeIf { it.isNumber }?.asLong ?: other
    fun getBoolean(key: String, other: Boolean): Boolean = find(key)?.takeIf { it.isBoolean }?.asBoolean ?: other
    operator fun contains(key: String) = find(key) != null
    fun edit() = Editor()

    @Synchronized private fun save(changes: Map<String, JsonPrimitive?>) {
        for ((key, value) in changes) if (value == null) all.remove(key) else all.add(key, value)
        try {
            file.absoluteFile.parentFile?.mkdirs()
            val next = File("$file.next")
            next.writeText(all.toString())
            Files.move(next.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: IOException) {
            // It still holds until Jarvis is closed.
        }
    }

    inner class Editor {
        private val changes = LinkedHashMap<String, JsonPrimitive?>()
        fun putString(key: String, value: String?) = apply { changes[key] = value?.let(::JsonPrimitive) }
        fun putInt(key: String, value: Int) = apply { changes[key] = JsonPrimitive(value) }
        fun putFloat(key: String, value: Float) = apply { changes[key] = JsonPrimitive(value) }
        fun putLong(key: String, value: Long) = apply { changes[key] = JsonPrimitive(value) }
        fun putBoolean(key: String, value: Boolean) = apply { changes[key] = JsonPrimitive(value) }
        fun remove(key: String) = apply { changes[key] = null }
        fun apply() = save(changes)
    }
}
