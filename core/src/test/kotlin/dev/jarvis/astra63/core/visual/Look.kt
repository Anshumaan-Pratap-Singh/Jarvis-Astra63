package dev.jarvis.astra63.core.visual

import java.io.File

/** Writes every example as SVG. Usage: FOLDER_OF_PICTURES FOLDER_FOR_SVG [width] [text scale] [seconds] [name=value ...] */
internal fun main(args: Array<String>) {
    val out = File(args[1]).apply { mkdirs() }
    val width = args.getOrNull(2)?.toFloat() ?: 345f
    val scale = args.getOrNull(3)?.toFloat() ?: 1f
    val seconds = args.getOrNull(4)?.toDouble() ?: 0.7
    val values = args.drop(5).associate { it.substringBefore('=') to it.substringAfter('=').toDouble() }
    val from = File(args[0])
    for (file in (if (from.isDirectory) from.listFiles()!!.toList() else listOf(from)).sorted()) {
        val reader = pictureReader()
        reader.add(file.readText())
        reader.finish()
        reader.problems.forEach { println("${file.name}: $it") }
        val picture = reader.picture ?: run { println("${file.name}: nothing to draw"); null } ?: continue
        for (dark in listOf(false, true)) File(out, "${file.nameWithoutExtension}-${if (dark) "dark" else "light"}.svg").writeText(svg(picture, dark, width, seconds, values, scale))
    }
}
