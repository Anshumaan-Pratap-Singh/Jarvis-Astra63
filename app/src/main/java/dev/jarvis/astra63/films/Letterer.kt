package dev.jarvis.astra63.films

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import dev.jarvis.astra63.R
import dev.jarvis.astra63.core.films.Caption
import dev.jarvis.astra63.core.films.Film

/**
 * Writes what is told in a film below its middle, in the app's own letters, with a soft shadow that keeps them readable on snow.
 *
 * @param wide How many points the film has from left to right.
 */
internal class Letterer(context: Context, private val wide: Int = Film.SIZE) {
    private val scale = wide / Film.SIZE.toFloat()
    private val side = (SIDE * scale).toInt()
    private val room = (ROOM * scale).toInt()

    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.resources.getFont(R.font.sans_semibold)
        textSize = SIZE * scale
        color = Color.WHITE
    }

    fun write(words: String, from: Float, to: Float): Caption {
        val text = StaticLayout.Builder.obtain(words, 0, words.length, paint, wide - 2 * side)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED)
            .build()
        val image = Bitmap.createBitmap(wide, text.height + 2 * room, Bitmap.Config.ARGB_8888)
        Canvas(image).run {
            translate(side.toFloat(), room.toFloat())
            // A wide shadow for the background and a narrow one for the edge of each letter.
            for ((far, dark) in listOf(16f to 0xB0, 4f to 0xD0)) {
                paint.setShadowLayer(far * scale, 0f, scale, Color.argb(dark, 0, 0, 0))
                text.draw(this)
            }
            paint.clearShadowLayer()
        }
        val colours = IntArray(image.width * image.height)
        image.getPixels(colours, 0, image.width, 0, 0, image.width, image.height)
        return Caption(from, to, 0, wide - image.height - (BELOW * scale).toInt(), image.width, image.height, colours).also { image.recycle() }
    }

    private companion object {
        const val SIZE = 34f
        const val SIDE = 48
        const val ROOM = 18
        const val BELOW = 26
    }
}
