package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.droid.util.Log
import java.io.File

/**
 * Where the parts of Jarvis that aren't Java lie, next to the rest of the installed app. Null when he runs without them, as in
 * some tests.
 */
private val libraries: File? = System.getProperty("compose.application.resources.dir")?.let(::File)?.takeIf { it.isDirectory }

/** One of these parts, by its name without the ending. */
internal fun library(name: String): File? = libraries?.resolve(System.mapLibraryName(name))?.takeIf { it.isFile }

/** The program that makes images. It has a folder of its own, with everything that it needs beside it. */
internal fun imageProgram(): File? = libraries?.resolve(if (onWindows) "paint/sd-cli.exe" else "paint/sd-cli")?.takeIf { it.isFile }

/**
 * Tells the libraries that others made where their parts are. Otherwise each of them unpacks its own into the temporary folder
 * at every start, which is slower and looks to virus scanners like something that hides. Call it before any of them is used.
 */
internal fun useOwnLibraries() {
    val folder = libraries?.path ?: return
    System.setProperty("jna.boot.library.path", folder)
    System.setProperty("jna.library.path", folder)
    System.setProperty("androidx.sqlite.driver.bundled.path", folder)
    System.setProperty("sherpa_onnx.native.path", folder)
    val runtime = library("litertlm_jni") ?: return
    try {
        System.load(runtime.path)
    } catch (failure: LinkageError) {
        // It then unpacks its own.
        Log.w("Libraries", "The runtime of the language models didn't load from the app's folder", failure)
    }
}
