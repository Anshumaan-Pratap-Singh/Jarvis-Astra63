package dev.jarvis.astra63.core.visual

import java.awt.Font
import java.awt.font.FontRenderContext
import java.io.File
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Measures words in the app's own font, or roughly where the font is missing. */
internal object Figtree {
    private val font = sequenceOf("../app/src/main/res/font/figtree.ttf", "app/src/main/res/font/figtree.ttf").map(::File).firstOrNull { it.isFile }
        ?.let { runCatching { Font.createFont(Font.TRUETYPE_FONT, it).deriveFont(100f) }.getOrNull() }
    private val plain = FontRenderContext(null, true, true)

    fun width(text: String, size: Float, bold: Boolean): Float =
        font?.let { (it.getStringBounds(text, plain).width / 100 * size).toFloat() * if (bold) 1.08f else 1.03f } ?: Lettering.rough(text, size, bold)
}

internal fun moment(width: Float = 393f, height: Float = 0f, values: Map<String, Double> = emptyMap(), seconds: Double = 0.0, scale: Float = 1f, deep: Boolean = false) =
    Moment(width, height, values, seconds, scale, deep) { text, size, bold -> Figtree.width(text, size, bold) * scale }

/** Writes a frame as SVG, much as the app draws it, so that people can look at it. */
internal fun svg(picture: Picture, dark: Boolean, width: Float = 393f, seconds: Double = 0.0, values: Map<String, Double> = emptyMap(), scale: Float = 1f, deep: Boolean = false): String {
    val height = picture.height(width, scale)
    val frame = picture.frame(moment(width, height, values, seconds, scale, deep))
    val out = StringBuilder()
    val edge = if (width < 340) 16f else 24f
    val head = 64f * scale + if (frame.readout == null) 0f else 30f
    fun colour(ink: Ink, light: Float = 0f) = "#%06X".format(lit(ink.shade(dark), light) and 0xFFFFFF)
    val inks = IntArray(Ink.entries.size) { Ink.entries[it].shade(dark) or 0xFF000000.toInt() }
    fun n(value: Float) = String.format(Locale.ROOT, "%.2f", value)
    fun words(x: Float, y: Float, text: String, size: Float, ink: Ink, align: Int, bold: Boolean, alpha: Float) {
        val safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        out.append("<text x=\"${n(x)}\" y=\"${n(y + size * scale * 0.35f)}\" font-family=\"Figtree, DejaVu Sans\" font-size=\"${n(size * scale)}\" font-weight=\"${if (bold) 700 else 500}\" ")
            .append("text-anchor=\"${listOf("start", "middle", "end")[align + 1]}\" fill=\"${colour(ink)}\" fill-opacity=\"${n(alpha)}\">$safe</text>\n")
    }
    out.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"${n(width)}\" height=\"${n(height + head + 24f)}\">\n<rect width=\"100%\" height=\"100%\" fill=\"${colour(Ink.Ground)}\"/>\n")
    words(edge, 32f * scale, picture.title, 22f, Ink.Line, -1, true, 1f)
    frame.readout?.let { words(edge, 32f * scale + 28f * scale, it, 15f, Ink.Quiet, -1, false, 1f) }
    out.append("<g transform=\"translate(0 ${n(head)})\" stroke-linecap=\"round\" stroke-linejoin=\"round\">\n")
    for (mark in frame.marks) when (mark) {
        is Stroke -> {
            var points = mark.points
            if (mark.arrow) {
                val tip = head(points, mark.width)
                points = tip.first
                out.append("<path d=\"${path(tip.second, true)}\" fill=\"${colour(mark.ink)}\" fill-opacity=\"${n(mark.alpha)}\" stroke=\"${colour(mark.ink)}\" stroke-opacity=\"${n(mark.alpha)}\" stroke-width=\"1.5\"/>\n")
            }
            val dash = if (mark.dashed) " stroke-dasharray=\"0.1 ${n(mark.width * 2.6f)}\"" else ""
            out.append("<path d=\"${path(points, mark.closed)}\" fill=\"none\" stroke=\"${colour(mark.ink, mark.light)}\" stroke-width=\"${n(mark.width)}\" stroke-opacity=\"${n(mark.alpha)}\"$dash/>\n")
        }
        is Fill -> out.append(
            if (mark.round > 0) "<path d=\"${rounded(mark.points, mark.round)}\" fill=\"${colour(mark.ink, mark.light)}\" fill-opacity=\"${n(mark.alpha)}\"/>\n"
            else "<path d=\"${path(mark.points, true)}\" fill=\"${colour(mark.ink, mark.light)}\" fill-opacity=\"${n(mark.alpha)}\"/>\n",
        )
        is Mesh -> {
            val shades = IntArray(mark.corners).also { mark.colours(inks, it) }
            for (t in 0 until mark.corners / 3) {
                val three = (0..2).map { shades[3 * t + it] }
                val mixed = listOf(16, 8, 0).sumOf { shift -> three.sumOf { it shr shift and 255 } / 3 shl shift }
                val fill = "#%06X".format(mixed)
                out.append("<path d=\"${path(mark.points.copyOfRange(6 * t, 6 * t + 6), true)}\" fill=\"$fill\" stroke=\"$fill\" stroke-width=\"0.4\" opacity=\"${n(mark.alpha)}\"/>\n")
            }
        }
        is Disc -> {
            if (mark.handle) out.append("<circle cx=\"${n(mark.x)}\" cy=\"${n(mark.y)}\" r=\"${n(mark.radius + 4)}\" fill=\"${colour(Ink.Ground)}\"/>\n")
            val paint = if (mark.ring > 0) "fill=\"none\" stroke=\"${colour(mark.ink)}\" stroke-width=\"${n(mark.ring)}\" stroke-opacity=\"${n(mark.alpha)}\"" else "fill=\"${colour(mark.ink)}\" fill-opacity=\"${n(mark.alpha)}\""
            if (mark.ball) {
                val id = "b${out.length}"
                out.append("<radialGradient id=\"$id\" cx=\"0.33\" cy=\"0.28\" r=\"0.82\">")
                for ((at, light) in BALL) out.append("<stop offset=\"$at\" stop-color=\"${colour(mark.ink, light)}\"/>")
                out.append("</radialGradient><circle cx=\"${n(mark.x)}\" cy=\"${n(mark.y)}\" r=\"${n(mark.radius)}\" fill=\"url(#$id)\" fill-opacity=\"${n(mark.alpha)}\"/>\n")
            } else out.append("<circle cx=\"${n(mark.x)}\" cy=\"${n(mark.y)}\" r=\"${n(mark.radius)}\" $paint/>\n")
        }
        is Raster -> { val image = java.awt.image.BufferedImage(mark.columns, mark.rows, java.awt.image.BufferedImage.TYPE_INT_ARGB).apply { setRGB(0, 0, mark.columns, mark.rows, mark.colours, 0, mark.columns) }
            val bytes = java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(image, "png", it) }.toByteArray()
            out.append("<image x=\"${n(mark.left)}\" y=\"${n(mark.top)}\" width=\"${n(mark.width)}\" height=\"${n(mark.height)}\" href=\"data:image/png;base64,${java.util.Base64.getEncoder().encodeToString(bytes)}\"/>\n") }
        is Words -> words(mark.x, mark.y, mark.text, mark.size, mark.ink, mark.align, mark.bold, mark.alpha)
    }
    return out.append("</g>\n</svg>\n").toString()
}

private fun path(points: FloatArray, closed: Boolean) = buildString {
    for (i in 0 until points.size / 2) append(if (i == 0) "M" else "L").append(String.format(Locale.ROOT, "%.2f %.2f", points[2 * i], points[2 * i + 1]))
    if (closed) append("Z")
}

/** The line cut short, and the triangle at its tip. */
private fun head(points: FloatArray, width: Float): Pair<FloatArray, FloatArray> {
    val n = points.size
    val x = points[n - 2]
    val y = points[n - 1]
    var i = n - 4
    val long = 6 + 2.4f * width
    while (i > 0 && hypot(x - points[i], y - points[i + 1]) < long) i -= 2
    val angle = atan2(y - points[i + 1], x - points[i])
    val bx = x - long * cos(angle)
    val by = y - long * sin(angle)
    val side = long * 0.52f
    val line = points.copyOf(i + 4)
    line[i + 2] = bx + 1.5f * cos(angle)
    line[i + 3] = by + 1.5f * sin(angle)
    return line to floatArrayOf(x, y, bx - side * sin(angle), by + side * cos(angle), bx + side * sin(angle), by - side * cos(angle))
}

private fun rounded(points: FloatArray, round: Float) = buildString {
    val n = points.size / 2
    for (i in 0 until n) {
        val x = points[2 * i]; val y = points[2 * i + 1]
        fun towards(j: Int): Pair<Float, Float> {
            val dx = points[2 * j] - x; val dy = points[2 * j + 1] - y
            val long = hypot(dx, dy).coerceAtLeast(0.001f)
            val by = minOf(round, long / 2) / long
            return x + dx * by to y + dy * by
        }
        val (ax, ay) = towards((i + n - 1) % n)
        val (bx, by) = towards((i + 1) % n)
        append(String.format(Locale.ROOT, "%s%.2f %.2fQ%.2f %.2f %.2f %.2f", if (i == 0) "M" else "L", ax, ay, x, y, bx, by))
    }
    append("Z")
}
