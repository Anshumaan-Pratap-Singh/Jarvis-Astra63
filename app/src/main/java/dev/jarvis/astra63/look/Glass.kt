package dev.jarvis.astra63.look

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import dev.jarvis.astra63.look.figure.contrast
import dev.jarvis.astra63.look.figure.light
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Everything in the app is made of cells. What matters most is a whole one: its light inside, a dark gap, and its skin round
// both. What is chosen has a skin of its own, and what is to be read lies on a quiet card. The cells are worked out once for each palette
// and are only pictures afterwards, which cost the phone nothing while the nerves and the character move behind them.

/** What everything to press and to read lies on, in one palette. The cells can be made as wide as anything needs. */
internal class Glass(palette: Palette, private val density: Float) {
    private val large = LARGE * density
    private val drops = Pieces(drop(palette, large), drop(palette, SMALL * density))
    private val hot = Pieces(drop(palette.heated(), large), drop(palette.heated(), SMALL * density))
    private val main = palette.main
    private val heat = palette.hot
    private val on = Pair(main.words(), heat.words())

    /** In a cell there is more light than colour behind the words. */
    private val lit = Pair(lerp(main, Color.White, 0.5f).words(), lerp(heat, Color.White, 0.5f).words())
    private val card = lerp(palette.ground, if (palette.pale) Color.White else palette.ink, if (palette.pale) 0.45f else 0.055f)
    private val rim = lerp(palette.ground, palette.main, 0.55f)
    private val skin = lerp(palette.ground, palette.main, 0.34f)
    private val rest = lerp(palette.ground, palette.ink, 0.62f)
    private val round = SHEET * density

    // The pictures are soft at their edges themselves. Smoothing the edges of the pieces as well would show where they meet.
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val more = Paint(paint).apply { blendMode = BlendMode.PLUS }
    private val from = Rect()
    private val to = RectF()

    /** The colour of words on what [solid] draws, or in a [cell]. */
    fun words(heated: Boolean, cell: Boolean = false) = (if (cell) lit else on).let { if (heated) it.second else it.first }

    /** A cell round [middle], [half] wide to both sides and [r] high. It shines more while [light] falls on it. */
    fun DrawScope.drop(middle: Offset, half: Float, r: Float, alpha: Float = 1f, heated: Boolean = false, light: Float = 0f) {
        drop(paint, middle, half, r, alpha, heated)
        if (light > 0.01f) drop(more, middle, half, r, alpha * light * SHINES, heated)
    }

    /** A cell that rests: its skin, and a speck of light in it. */
    fun DrawScope.rest(middle: Offset, r: Float, alpha: Float = 1f) {
        drawCircle(card, r, middle, alpha)
        drawCircle(rest, r * 0.92f, middle, alpha, Stroke(1.5f * density))
        drawCircle(rest, r * 0.16f, middle, alpha)
    }

    /** A card over everything from [left], [top] to [right], [bottom], with corners as round as [corner]. */
    fun DrawScope.sheet(left: Float = 0f, top: Float = 0f, right: Float = size.width, bottom: Float = size.height, corner: Float = round, alpha: Float = 1f, light: Float = 0f) =
        plain(lerp(card, main, light * 0.22f), lerp(rim, main, light), 1.5f, left, top, right, bottom, corner, alpha)

    /** What is chosen, with a skin of the colour of this place. */
    fun DrawScope.chosen(left: Float, top: Float, right: Float, bottom: Float, alpha: Float = 1f) = plain(skin, main, 2f, left, top, right, bottom, (bottom - top) / 2, alpha)

    /** The one thing to press, full of colour. */
    fun DrawScope.solid(corner: Float, alpha: Float = 1f, heated: Boolean = false, light: Float = 0f) {
        val colour = lerp(if (heated) heat else main, Color.White, light * 0.4f)
        plain(colour, colour, 0f, 0f, 0f, size.width, size.height, corner, alpha)
    }

    /** A sheath of short pieces round a nerve, from [start] to [end]. */
    fun DrawScope.sheath(start: Offset, end: Offset, thick: Float, alpha: Float = 1f) =
        drawLine(main, start, end, thick, pathEffect = PathEffect.dashPathEffect(floatArrayOf(PIECE * density, GAP * density)), alpha = alpha)

    private fun DrawScope.plain(fill: Color, edge: Color, wide: Float, left: Float, top: Float, right: Float, bottom: Float, corner: Float, alpha: Float) {
        if (right - left < 2 || bottom - top < 2 || alpha <= 0f) return
        drawRoundRect(fill, Offset(left, top), Size(right - left, bottom - top), CornerRadius(corner), alpha = alpha.coerceAtMost(1f))
        val line = wide * density
        if (line > 0f) drawRoundRect(edge, Offset(left + line / 2, top + line / 2), Size(right - left - line, bottom - top - line), CornerRadius(corner - line / 2), Stroke(line), alpha.coerceAtMost(1f))
    }

    private fun DrawScope.drop(paint: Paint, middle: Offset, half: Float, r: Float, alpha: Float, heated: Boolean) {
        if (r < 0.5f || alpha <= 0f) return
        val pieces = if (heated) hot else drops
        val small = r < large * 0.45f
        val bitmap = if (small) pieces.small else pieces.large
        val own = (bitmap.width - 3) / 2f
        val k = r / own
        val cap = (own + 1) * k
        val end = max(half, r) + k
        paint.alpha = (alpha.coerceAtMost(1f) * 255).roundToInt()
        val top = middle.y - r - k * 1.5f
        val bottom = top + bitmap.height * k
        val left = bitmap.width / 2
        val canvas = drawContext.canvas.nativeCanvas
        // The caps keep their shape, and what lies between them is one column that is drawn as wide as needed.
        from.set(0, 0, left, bitmap.height)
        to.set(middle.x - end, top, middle.x - end + cap, bottom)
        canvas.drawBitmap(bitmap, from, to, paint)
        from.set(left + 1, 0, bitmap.width, bitmap.height)
        to.set(middle.x + end - cap, top, middle.x + end, bottom)
        canvas.drawBitmap(bitmap, from, to, paint)
        if (end - cap > 0.01f) {
            from.set(left, 0, left + 1, bitmap.height)
            to.set(middle.x - end + cap, top, middle.x + end - cap, bottom)
            canvas.drawBitmap(bitmap, from, to, paint)
        }
    }

    private class Pieces(val large: Bitmap, val small: Bitmap)

    companion object {
        /** How high the cells are that the larger and the smaller ones are cut from, and how round the corners of a card are, in dp. */
        private const val LARGE = 40f
        private const val SMALL = 13f
        private const val SHEET = 34f

        /** The pieces of a sheath and the gaps between them, in dp. */
        private const val PIECE = 19f
        private const val GAP = 3f

        /** So much more light there is on a cell under a finger. */
        private const val SHINES = 0.4f

        // The palettes of the places as well as those of the three.
        private const val MOST = 12
        private val made = object : LinkedHashMap<Pair<Palette, Float>, Glass>(8, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<Pair<Palette, Float>, Glass>) = size > MOST
        }

        /** Makes glass before it is shown, for tests, which don't wait. */
        var atOnce = false

        fun ready(palette: Palette, density: Float) = synchronized(made) { made[palette to density] }
        fun of(palette: Palette, density: Float) = ready(palette, density) ?: Glass(palette, density).also { synchronized(made) { made[palette to density] = it } }

        /** The one thing that is on right now glows in the other colour. */
        private fun Palette.heated() = copy(main = hot)

        /** A cell: light that is brightest in its middle, a dark gap round it, and its skin. */
        private fun drop(palette: Palette, r: Float): Bitmap {
            val side = r.roundToInt() * 2 + 3
            val own = (side - 3) / 2f
            val out = IntArray(side * side)
            val colour = FloatArray(3)
            val soft = 0.8f / own
            for (row in 0 until side) for (column in 0 until side) {
                val x = column - side / 2
                val y = side / 2 - row
                val d = sqrt((x * x + y * y).toFloat()) / own
                val covers = 1 - smooth(1 - soft, 1 + soft, d)
                if (covers <= 0f) continue
                val bright = mix(0.92f, 0.12f, smooth(0f, 0.74f, d))
                val inside = 1 - smooth(0.76f - soft, 0.76f + soft, d)
                val skin = smooth(0.91f - soft, 0.91f + soft, d)
                for (k in 0..2) {
                    val main = palette.main.part(k)
                    colour[k] = mix(mix(palette.ground.part(k), main, 0.30f), mix(main, 1f, bright), inside)
                    colour[k] = mix(colour[k], main, skin)
                }
                out[row * side + column] = colour.packed(covers)
            }
            return Bitmap.createBitmap(out, side, side, Bitmap.Config.ARGB_8888).apply { setHasMipMap(true) }
        }

        private fun Color.part(k: Int) = if (k == 0) red else if (k == 1) green else blue
        private fun FloatArray.packed(alpha: Float): Int {
            fun byte(v: Float) = (v.coerceIn(0f, 1f) * 255).roundToInt()
            return byte(alpha) shl 24 or (byte(this[0]) shl 16) or (byte(this[1]) shl 8) or byte(this[2])
        }

        /** White or nearly black, whichever is easier to read on this. White is taken as long as it is easy enough. */
        private fun Color.words() = if (contrast(1f, light(toArgb())) >= 3.2) Color.White else DARK

        private val DARK = Color(0xFF041327)
    }
}

/** The glass of this room, or null for the moment that it takes to make it. Meanwhile the glass of the last room stays. */
@Composable
internal fun rememberGlass(): Glass? {
    val palette = Look.palette
    val density = LocalDensity.current.density
    val now = remember(palette, density) { if (Glass.atOnce) Glass.of(palette, density) else Glass.ready(palette, density) }
    var last by remember { mutableStateOf(now) }
    if (now != null) return now.also { last = it }
    return produceState(last, palette, density) { value = withContext(Dispatchers.Default) { Glass.of(palette, density) }.also { last = it } }.value
}
