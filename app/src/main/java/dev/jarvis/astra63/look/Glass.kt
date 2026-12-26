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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import dev.jarvis.astra63.look.figure.contrast
import dev.jarvis.astra63.look.figure.light
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Everything that can be pressed is a drop of glass, and what is to be read lies on a sheet of it. The light of a room is
// worked out on them once for each palette, and then they are only pictures, which cost the phone nothing while the lines
// and the character move behind them.

/** The glass of one palette. The drops can be made as wide as anything needs, and the sheet as wide and as tall. */
internal class Glass(palette: Palette, density: Float) {
    private val large = LARGE * density
    private val drops = Pieces(drop(palette, large), drop(palette, SMALL * density))
    private val hot = Pieces(drop(palette.heated(), large), drop(palette.heated(), SMALL * density))
    private val on = Pair(drops.large.words(), hot.large.words())
    private val round = SHEET * density
    private val sheet = sheet(palette, round, density)

    // The pictures are soft at their edges themselves. Smoothing the edges of the pieces as well would show where they meet.
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val more = Paint(paint).apply { blendMode = BlendMode.PLUS }
    private val from = Rect()
    private val to = RectF()

    /** The colour of words on a drop. */
    fun words(heated: Boolean) = if (heated) on.second else on.first

    /** A drop round [middle], [half] wide to both sides and [r] high. It shines more while [light] falls on it. */
    fun DrawScope.drop(middle: Offset, half: Float, r: Float, alpha: Float = 1f, heated: Boolean = false, light: Float = 0f) {
        drop(paint, middle, half, r, alpha, heated)
        if (light > 0.01f) drop(more, middle, half, r, alpha * light * SHINES, heated)
    }

    /** A sheet over everything from [left], [top] to [right], [bottom], with corners as round as [corner]. */
    fun DrawScope.sheet(left: Float = 0f, top: Float = 0f, right: Float = size.width, bottom: Float = size.height, corner: Float = round, alpha: Float = 1f, light: Float = 0f) {
        sheet(paint, left, top, right, bottom, corner, alpha)
        if (light > 0.01f) sheet(more, left, top, right, bottom, corner, alpha * light * SHINES)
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

    private fun DrawScope.sheet(paint: Paint, left: Float, top: Float, right: Float, bottom: Float, corner: Float, alpha: Float) {
        if (right - left < 2 || bottom - top < 2 || alpha <= 0f) return
        val bitmap = sheet
        val part = bitmap.width / 2
        val k = min(corner, min(right - left, bottom - top) / 2) / round
        val out = k * 1.5f
        val reach = part * k
        paint.alpha = (alpha.coerceAtMost(1f) * 255).roundToInt()
        val canvas = drawContext.canvas.nativeCanvas
        for (row in 0..2) for (column in 0..2) {
            from.set(if (column == 0) 0 else part + column - 1, if (row == 0) 0 else part + row - 1, if (column == 0) part else if (column == 1) part + 1 else bitmap.width, if (row == 0) part else if (row == 1) part + 1 else bitmap.height)
            to.set(
                if (column == 0) left - out else if (column == 1) left - out + reach else right + out - reach, if (row == 0) top - out else if (row == 1) top - out + reach else bottom + out - reach,
                if (column == 0) left - out + reach else if (column == 1) right + out - reach else right + out, if (row == 0) top - out + reach else if (row == 1) bottom + out - reach else bottom + out,
            )
            if (to.width() > 0.01f && to.height() > 0.01f) canvas.drawBitmap(bitmap, from, to, paint)
        }
    }

    private class Pieces(val large: Bitmap, val small: Bitmap)

    companion object {
        /** How high the drops are that the larger and the smaller ones are cut from, and how round the corners of a sheet are, in dp. */
        private const val LARGE = 40f
        private const val SMALL = 13f
        private const val SHEET = 34f

        /** So much more light there is on glass under a finger. */
        private const val SHINES = 0.55f

        /** How far the thick edge of a sheet reaches in, in dp. */
        private const val EDGE = 17f

        private const val MOST = 5
        private val made = object : LinkedHashMap<Pair<Palette, Float>, Glass>(8, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<Pair<Palette, Float>, Glass>) = size > MOST
        }

        /** Makes glass before it is shown, for tests, which don't wait. */
        var atOnce = false

        fun ready(palette: Palette, density: Float) = synchronized(made) { made[palette to density] }
        fun of(palette: Palette, density: Float) = ready(palette, density) ?: Glass(palette, density).also { synchronized(made) { made[palette to density] = it } }

        /** The one thing that is on right now glows in the other colour. */
        private fun Palette.heated() = copy(main = hot, second = lerp(hot, Color.White, 0.55f), hot = lerp(hot, second, 0.6f), deep = lerp(Color.Black, hot, 0.35f))

        /** A drop: a flat middle that falls away at the edge, under a wide light from above, a narrow one from the side and a coloured one from below. */
        private fun drop(palette: Palette, r: Float): Bitmap {
            val side = r.roundToInt() * 2 + 3
            val own = (side - 3) / 2f
            val out = IntArray(side * side)
            val colour = FloatArray(3)
            for (row in 0 until side) for (column in 0 until side) {
                val x = column - side / 2
                val y = side / 2 - row
                val far = sqrt((x * x + y * y).toFloat())
                val d = far / own
                val covers = 1 - smooth(1 - 0.6f / own, 1 + 0.8f / own, d)
                if (covers <= 0f) continue
                val fall = min(d, 1f).pow(3.2f)
                val slope = if (far < 0.01f) 0f else fall * 1.25f / far
                val nz = 1 - 0.75f * fall
                val long = sqrt(slope * slope * far * far + nz * nz)
                val cx = 2 * nz * slope * x / (long * long)
                val cy = 2 * nz * slope * y / (long * long)
                val high = y / own
                val above = smooth(0.25f, 0.80f, cy) * (1 - smooth(0.86f, 1f, cy))
                val beside = strip(cx + cy * 0.3f, 0.72f, 0.06f)
                val below = (1 - smooth(-1f, -0.45f, cy)) * (1 - smooth(-0.95f, -0.35f, high))
                val body = smooth(-1f, 1f, high) * 0.6f + 0.4f * fall
                for (k in 0..2) {
                    val shines = if (palette.pale) 1f else palette.second.part(k)
                    val brightest = if (palette.pale) 1f else palette.ink.part(k)
                    val base = mix(palette.deep.part(k) * 0.55f, palette.main.part(k) * 0.9f, body) + shines * above * 0.75f + brightest * (beside * 0.9f + above * above * above * above * 0.5f)
                    colour[k] = mix(base, palette.hot.part(k), below * 0.62f)
                }
                out[row * side + column] = colour.packed(covers)
            }
            return Bitmap.createBitmap(out, side, side, Bitmap.Config.ARGB_8888).apply { setHasMipMap(true) }
        }

        /** Thick glass with a rounded edge, along which the light of the room lies. */
        private fun sheet(palette: Palette, r: Float, density: Float): Bitmap {
            val pale = palette.pale
            val part = (max(r, EDGE * density) + 2).roundToInt()
            val side = part * 2 + 1
            val out = IntArray(side * side)
            val colour = FloatArray(3)
            for (row in 0 until side) for (column in 0 until side) {
                val x = (column - part).toFloat()
                val y = (part - row).toFloat()
                val half = part - 1.5f
                val qx = abs(x) - half + r
                val qy = abs(y) - half + r
                val mx = max(qx, 0f)
                val my = max(qy, 0f)
                val corner = sqrt(mx * mx + my * my)
                val d = corner + min(max(qx, qy), 0f) - r
                val covers = 1 - smooth(-1f, 1f, d)
                if (covers <= 0f) continue
                val e = (1 + d / (EDGE * density)).coerceIn(0f, 1f)
                val fall = e * e * e
                val wx = if (qx > 0 && qy > 0) mx / corner * sign(x) else if (qx > qy) sign(x) else 0f
                val wy = if (qx > 0 && qy > 0) my / corner * sign(y) else if (qx > qy) 0f else sign(y)
                val nx = wx * fall * 1.3f
                val ny = wy * fall * 1.3f
                val nz = 1 - 0.7f * fall
                val long = nx * nx + ny * ny + nz * nz
                val cx = 2 * nz * nx / long
                val cy = 2 * nz * ny / long
                val above = smooth(0.22f, 0.78f, cy) * (1 - smooth(0.90f, 1f, cy))
                val beside = strip(abs(cx), 0.62f, 0.10f) * 0.6f
                val below = 1 - smooth(-0.95f, -0.35f, cy)
                val rim = strip(d, -1.1f * density, density)
                for (k in 0..2) colour[k] =
                    if (pale) mix(mix(palette.ground.part(k), 1f, 0.45f + 0.5f * above), palette.main.part(k), below * 0.35f + rim * 0.4f + fall * 0.1f)
                    else mix(palette.ground.part(k) * 1.3f, palette.deep.part(k) * 0.62f, 0.45f) + palette.second.part(k) * above * 0.55f + palette.ink.part(k) * (above * above * above * above * 0.45f + beside * 0.5f) +
                        mix(palette.hot.part(k), palette.main.part(k), 0.25f) * below * 0.5f + mix(palette.second.part(k), palette.ink.part(k), 0.4f) * rim * 0.32f
                out[row * side + column] = colour.packed(covers * mix(0.80f, 1f, fall))
            }
            return Bitmap.createBitmap(out, side, side, Bitmap.Config.ARGB_8888).apply { setHasMipMap(true) }
        }

        private fun Color.part(k: Int) = if (k == 0) red else if (k == 1) green else blue
        private fun FloatArray.packed(alpha: Float): Int {
            fun byte(v: Float) = (v.coerceIn(0f, 1f) * 255).roundToInt()
            return byte(alpha) shl 24 or (byte(this[0]) shl 16) or (byte(this[1]) shl 8) or byte(this[2])
        }

        /** White or nearly black, whichever is easier to read in the middle of this drop. White is taken as long as it is easy enough. */
        private fun Bitmap.words(): Color {
            val behind = (1..5).map { light(getPixel(width / 2, height * (it + 2) / 10)) }.average().toFloat()
            return if (contrast(1f, behind) >= 3.2) Color.White else DARK
        }

        private val DARK = Color(0xFF0B0910)

        private fun strip(x: Float, at: Float, wide: Float) = ((x - at) / wide).let { exp(-it * it) }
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
