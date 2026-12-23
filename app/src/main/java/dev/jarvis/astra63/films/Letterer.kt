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

/** Writes what is told in a film below its middle, in the app's own letters, with a soft shadow that keeps them readable on snow. */
internal class Letterer(context: Context) : Letters {
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.resources.getFont(R.font.sans_semibold)
        textSize = SIZE
        color = Color.WHITE
    }

    override fun write(words: String, from: Float, to: Float): Caption {
        val wide = Film.SIZE
        val text = StaticLayout.Builder.obtain(words, 0, words.length, paint, wide - 2 * SIDE)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED)
            .build()
        val image = Bitmap.createBitmap(wide, text.height + 2 * ROOM, Bitmap.Config.ARGB_8888)
        Canvas(image).run {
            translate(SIDE.toFloat(), ROOM.toFloat())
            // A wide shadow for the background and a narrow one for the edge of each letter.
            for ((far, dark) in listOf(16f to 0xB0, 4f to 0xD0)) {
                paint.setShadowLayer(far, 0f, 1f, Color.argb(dark, 0, 0, 0))
                text.draw(this)
            }
            paint.clearShadowLayer()
        }
        val colours = IntArray(image.width * image.height)
        image.getPixels(colours, 0, image.width, 0, 0, image.width, image.height)
        return Caption(from, to, 0, Film.SIZE - image.height - BELOW, image.width, image.height, colours).also { image.recycle() }
    }

    private companion object {
        const val SIZE = 34f
        const val SIDE = 48
        const val ROOM = 18
        const val BELOW = 26
    }
}

/** Writes [words] as they are laid over a film. */
internal fun interface Letters {
    fun write(words: String, from: Float, to: Float): Caption?
}
