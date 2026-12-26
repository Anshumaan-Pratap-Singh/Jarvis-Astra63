package dev.jarvis.astra63.droid.graphics

import org.jetbrains.skia.BlendMode as Blend
import org.jetbrains.skia.Canvas as Skia
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.Color4f
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Gradient
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.Point
import org.jetbrains.skia.Shader as Shade
import java.nio.ByteBuffer
import java.nio.ByteOrder

// The part of Android's drawing that the shared files use. Android draws with Skia, and so does this, so it looks the same.

internal class Rect(@JvmField var left: Int = 0, @JvmField var top: Int = 0, @JvmField var right: Int = 0, @JvmField var bottom: Int = 0) {
    fun set(left: Int, top: Int, right: Int, bottom: Int) {
        this.left = left
        this.top = top
        this.right = right
        this.bottom = bottom
    }
}

internal class RectF(@JvmField var left: Float = 0f, @JvmField var top: Float = 0f, @JvmField var right: Float = 0f, @JvmField var bottom: Float = 0f) {
    fun set(left: Float, top: Float, right: Float, bottom: Float) {
        this.left = left
        this.top = top
        this.right = right
        this.bottom = bottom
    }

    fun width() = right - left
    fun height() = bottom - top
}

internal class Bitmap private constructor(private val colours: IntArray, val width: Int, val height: Int) {
    enum class Config { ARGB_8888 }

    internal val image: Image by lazy {
        val bytes = ByteBuffer.allocate(colours.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply { asIntBuffer().put(colours) }.array()
        Image.makeRaster(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL), bytes, width * 4)
    }

    fun getPixel(x: Int, y: Int) = colours[y * width + x]
    @Suppress("UNUSED_PARAMETER") fun setHasMipMap(has: Boolean) = Unit

    companion object {
        @Suppress("UNUSED_PARAMETER") fun createBitmap(colours: IntArray, width: Int, height: Int, config: Config) = Bitmap(colours.copyOf(width * height), width, height)
    }
}

internal enum class BlendMode(val skia: Blend) { PLUS(Blend.PLUS) }

internal open class Shader(internal var skia: Shade?) {
    enum class TileMode(val skia: FilterTileMode) { CLAMP(FilterTileMode.CLAMP) }
}

internal class RadialGradient(x: Float, y: Float, radius: Float, colours: IntArray, stops: FloatArray, tile: TileMode) :
    Shader(Shade.makeRadialGradient(Point(x, y), radius, Gradient(Gradient.Colors(Array(colours.size) { Color4f(colours[it]) }, stops, tile.skia))))

internal class BitmapShader(private val bitmap: Bitmap, private val x: TileMode, private val y: TileMode) : Shader(null) {
    var filterMode = FILTER_MODE_LINEAR

    fun setLocalMatrix(matrix: Matrix) {
        skia = bitmap.image.makeShader(x.skia, y.skia, FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE), matrix.skia)
    }

    companion object {
        const val FILTER_MODE_LINEAR = 2
    }
}

internal class Matrix {
    internal var skia = Matrix33.IDENTITY
        private set

    fun setScale(x: Float, y: Float) {
        skia = Matrix33.makeScale(x, y)
    }

    fun postTranslate(x: Float, y: Float) {
        skia = Matrix33.makeTranslate(x, y).makeConcat(skia)
    }
}

internal open class PathEffect(internal val skia: org.jetbrains.skia.PathEffect)
internal class DashPathEffect(steps: FloatArray, from: Float) : PathEffect(org.jetbrains.skia.PathEffect.makeDash(steps, from))
internal class CornerPathEffect(radius: Float) : PathEffect(org.jetbrains.skia.PathEffect.makeCorner(radius))

internal class Paint(flags: Int = 0) {
    enum class Style(val skia: PaintMode) { FILL(PaintMode.FILL), STROKE(PaintMode.STROKE) }
    enum class Cap(val skia: PaintStrokeCap) { ROUND(PaintStrokeCap.ROUND), SQUARE(PaintStrokeCap.SQUARE) }
    enum class Join(val skia: PaintStrokeJoin) { ROUND(PaintStrokeJoin.ROUND) }

    internal val skia = org.jetbrains.skia.Paint().apply { isAntiAlias = flags and ANTI_ALIAS_FLAG != 0 }

    constructor(like: Paint) : this() {
        skia.isAntiAlias = like.skia.isAntiAlias
        skia.color = like.skia.color
        isFilterBitmap = like.isFilterBitmap
    }

    var isFilterBitmap = flags and FILTER_BITMAP_FLAG != 0
    var color by skia::color
    var alpha: Int
        get() = skia.alpha
        set(value) {
            skia.alpha = value.coerceIn(0, 255)
        }
    var strokeWidth by skia::strokeWidth
    var style = Style.FILL
        set(value) {
            field = value
            skia.mode = value.skia
        }
    var strokeCap = Cap.ROUND
        set(value) {
            field = value
            skia.strokeCap = value.skia
        }
    var strokeJoin = Join.ROUND
        set(value) {
            field = value
            skia.strokeJoin = value.skia
        }
    var blendMode: BlendMode? = null
        set(value) {
            field = value
            skia.blendMode = value?.skia ?: Blend.SRC_OVER
        }
    var pathEffect: PathEffect? = null
        set(value) {
            field = value
            skia.pathEffect = value?.skia
        }
    var shader: Shader? = null
        set(value) {
            field = value
            skia.shader = value?.skia
        }

    companion object {
        const val ANTI_ALIAS_FLAG = 1
        const val FILTER_BITMAP_FLAG = 2
    }
}

internal class Path {
    internal val skia = PathBuilder()
    fun rewind() {
        skia.reset()
    }

    fun moveTo(x: Float, y: Float) {
        skia.moveTo(x, y)
    }

    fun lineTo(x: Float, y: Float) {
        skia.lineTo(x, y)
    }

    fun quadTo(x: Float, y: Float, toX: Float, toY: Float) {
        skia.quadTo(x, y, toX, toY)
    }

    fun close() {
        skia.closePath()
    }
}

internal class PathMeasure {
    private val skia = org.jetbrains.skia.PathMeasure()

    /** Skia only looks at it, so it has to stay. */
    private var path: org.jetbrains.skia.Path? = null
    val length get() = skia.length

    fun setPath(path: Path, closed: Boolean) {
        this.path = path.skia.snapshot().also { skia.setPath(it, closed) }
    }

    fun getSegment(from: Float, to: Float, into: Path, start: Boolean) = skia.getSegment(from, to, into.skia, start)

    @Suppress("UNUSED_PARAMETER") fun getPosTan(at: Float, place: FloatArray, tangent: FloatArray?): Boolean {
        val point = skia.getPosition(at) ?: return false
        place[0] = point.x
        place[1] = point.y
        return true
    }
}

internal class Canvas(private val skia: Skia) {
    enum class VertexMode { TRIANGLES }

    fun save() = skia.save()
    fun restore() {
        skia.restore()
    }

    fun translate(x: Float, y: Float) {
        skia.translate(x, y)
    }

    fun scale(x: Float, y: Float) {
        skia.scale(x, y)
    }

    fun drawBitmap(bitmap: Bitmap, from: Rect, to: RectF, paint: Paint) {
        skia.drawImageRect(
            bitmap.image, from.left.toFloat(), from.top.toFloat(), from.right.toFloat(), from.bottom.toFloat(), to.left, to.top, to.right, to.bottom,
            SMOOTH, paint.skia, true,
        )
    }

    fun drawPath(path: Path, paint: Paint) {
        skia.drawPath(path.skia.snapshot(), paint.skia)
    }

    fun drawCircle(x: Float, y: Float, radius: Float, paint: Paint) {
        skia.drawCircle(x, y, radius, paint.skia)
    }

    fun drawRoundRect(left: Float, top: Float, right: Float, bottom: Float, x: Float, y: Float, paint: Paint) {
        skia.drawRRect(left, top, right, bottom, floatArrayOf(x, y), paint.skia)
    }

    fun drawPoints(points: FloatArray, from: Int, many: Int, paint: Paint) {
        if (many > 0) skia.drawPoints(points.copyOfRange(from, from + many), paint.skia)
    }

    /** Android takes these numbers from the middle of larger arrays, and Skia only whole ones. */
    @Suppress("UNUSED_PARAMETER") fun drawVertices(
        mode: VertexMode, many: Int, places: FloatArray, from: Int, textures: FloatArray?, texturesFrom: Int, colours: IntArray?, coloursFrom: Int,
        order: ShortArray?, orderFrom: Int, orderMany: Int, paint: Paint,
    ) {
        if (many < 6) return
        skia.drawVertices(org.jetbrains.skia.VertexMode.TRIANGLES, places.copyOfRange(from, from + many), colours?.copyOfRange(coloursFrom, coloursFrom + many / 2), null, null, Blend.DST, paint.skia)
    }

    private companion object {
        val SMOOTH = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)
    }
}
