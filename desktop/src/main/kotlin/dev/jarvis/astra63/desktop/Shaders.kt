package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.droid.content.Assets
import java.io.File
import java.io.FileNotFoundException

/**
 * Microsoft's newer compiler for the graphics card, which the language models run faster with. Windows only finds it when it
 * is loaded already. Without it they use the older one that comes with Windows. Returns whether it is there.
 */
internal fun loadShaderCompiler(): Boolean {
    if (!onWindows) return false
    return try {
        val folder = File(System.getProperty("java.io.tmpdir"), "jarvis-shaders-$SHADERS").apply { mkdirs() }
        for (name in listOf("dxil.dll", "dxcompiler.dll")) {
            val bytes = Assets().open("shaders/$name").use { it.readBytes() }
            val file = File(folder, name)
            if (file.length() != bytes.size.toLong()) file.writeBytes(bytes)
            System.load(file.absolutePath)
        }
        true
    } catch (_: FileNotFoundException) {
        false
    } catch (_: LinkageError) {
        false
    }
}

/** Goes up with every new version of the two files. */
private const val SHADERS = 1
