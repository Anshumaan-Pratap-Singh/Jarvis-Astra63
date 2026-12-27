package dev.jarvis.astra63.core.visual

/** The exact shade, as 0xRRGGBB, on the light ground #F7C4BE or the dark ground #2A0810. */
fun Ink.shade(dark: Boolean): Int = if (dark) DARK[ordinal] else LIGHT[ordinal]

private val LIGHT = shades(
    Ink.Line to 0x560D1C, Ink.Quiet to 0x7A2B38, Ink.Red to 0xC4122B, Ink.Orange to 0xB84A00, Ink.Yellow to 0xFFC933, Ink.Green to 0x1C6B3A,
    Ink.Teal to 0x00686C, Ink.Blue to 0x1F4FB8, Ink.Purple to 0x6A2FA8, Ink.Pink to 0xBC2673, Ink.Brown to 0x7A4A1E, Ink.Grey to 0x6E5A5C,
    Ink.White to 0xFFF8F4, Ink.Black to 0x1C0408, Ink.Ground to 0xF7C4BE,
)

private val DARK = shades(
    Ink.Line to 0xFFA99E, Ink.Quiet to 0xD98A83, Ink.Red to 0xFF5C5C, Ink.Orange to 0xFF9640, Ink.Yellow to 0xFFD75E, Ink.Green to 0x6FD08C,
    Ink.Teal to 0x4FCFC4, Ink.Blue to 0x7CAEFF, Ink.Purple to 0xC49AFF, Ink.Pink to 0xFF85C2, Ink.Brown to 0xC79A70, Ink.Grey to 0xB9A5A5,
    Ink.White to 0xFFF8F4, Ink.Black to 0x120206, Ink.Ground to 0x2A0810,
)

private fun shades(vararg all: Pair<Ink, Int>) = IntArray(Ink.entries.size).also { for ((ink, shade) in all) it[ink.ordinal] = shade }

/** [shade] with light on it: 0 leaves it as it is, 1 is as bright as it gets and -1 as dark. */
fun lit(shade: Int, light: Float): Int {
    val by = light.coerceIn(-1f, 1f)
    fun part(shift: Int): Int {
        val value = shade shr shift and 255
        return (if (by < 0) value * (1 + 0.78f * by) else value + (255 - value) * 0.72f * by).toInt() shl shift
    }
    return shade and 0xFF000000.toInt() or part(16) or part(8) or part(0)
}

internal fun blend(a: Int, b: Int, share: Float): Int {
    if (share <= 0f || a == b) return a
    fun part(shift: Int) = ((a shr shift and 255) + ((b shr shift and 255) - (a shr shift and 255)) * minOf(share, 1f)).toInt() shl shift
    return a and 0xFF000000.toInt() or part(16) or part(8) or part(0)
}

/** How far apart two shades are in brightness, from 1 to 21, as WCAG measures it. */
internal fun contrast(a: Int, b: Int): Double {
    val (low, high) = listOf(brightness(a), brightness(b)).sorted()
    return (high + 0.05) / (low + 0.05)
}

private fun brightness(shade: Int): Double {
    fun part(value: Int) = (value / 255.0).let { if (it <= 0.04045) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
    return 0.2126 * part(shade shr 16) + 0.7152 * part(shade shr 8 and 255) + 0.0722 * part(shade and 255)
}

/** The least contrast of [ink] against [behind] in either theme. */
private fun least(ink: Ink, behind: Ink) = minOf(contrast(ink.shade(false), behind.shade(false)), contrast(ink.shade(true), behind.shade(true)))

/** Colours too close to the ground to be seen on it alone, so that they get an outline. */
internal val PALE = Ink.entries.filterTo(HashSet()) { it != Ink.Ground && least(it, Ink.Ground) < 2.8 }

private val READABLE = Array(Ink.entries.size) { behind ->
    Array(Ink.entries.size) { asked ->
        val fill = Ink.entries[behind]
        val ink = Ink.entries[asked]
        when {
            least(ink, fill) >= 3 -> ink
            // The words may be on either side of the outline of a pale shape, so prefer what suits both.
            else -> listOf(Ink.Ground, Ink.Line, Ink.Black, Ink.White).maxBy { least(it, fill) }
        }
    }
}

/** The colour for words in [asked] that lie on [fill], so that they can always be read. */
internal fun readable(asked: Ink, fill: Ink = Ink.Ground): Ink = READABLE[fill.ordinal][asked.ordinal]

/** How the light falls on a [Disc.ball]: how far from its brightest place, as a share of the way, and the light there. */
val BALL = listOf(0f to 0.62f, 0.22f to 0.28f, 0.55f to -0.08f, 0.85f to -0.42f, 1f to -0.55f)
