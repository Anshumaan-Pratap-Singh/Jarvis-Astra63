package dev.jarvis.astra63.core.visual

import java.io.File

/** Writes every example as SVG. Usage: FOLDER_OF_PICTURES FOLDER_FOR_SVG [width] [text scale] [seconds] [name=value ...], and deep=1 for the pictures that can be turned. */
internal fun main(args: Array<String>) {
    val out = File(args[1]).apply { mkdirs() }
    val width = args.getOrNull(2)?.toFloat() ?: 393f
    val scale = args.getOrNull(3)?.toFloat() ?: 1f
    val seconds = args.getOrNull(4)?.toDouble() ?: 0.7
    val values = args.drop(5).associate { it.substringBefore('=') to it.substringAfter('=').toDouble() }
    val from = File(args[0])
    for (file in (if (from.isDirectory) from.listFiles()!!.toList() else listOf(from)).sorted()) {
        val reader = pictureReader()
        // A file that ends in .ask holds a request instead of a picture.
        reader.add(if (file.extension == "ask") file.readText().trim().let { exactPicture(it) ?: readyPicture(it) } ?: "" else file.readText())
        reader.finish()
        reader.problems.forEach { println("${file.name}: $it") }
        val picture = reader.picture ?: run { println("${file.name}: nothing to draw"); null } ?: continue
        for (dark in listOf(false, true)) File(out, "${file.nameWithoutExtension}-${if (dark) "dark" else "light"}.svg").writeText(svg(picture, dark, width, seconds, values - "deep", scale, "deep" in values))
    }
}
