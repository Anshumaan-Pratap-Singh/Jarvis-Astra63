package dev.jarvis.astra63.look

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import dev.jarvis.astra63.look.figure.contrast
import dev.jarvis.astra63.look.figure.light
import kotlinx.coroutines.flow.map

/**
 * The six colours that everything in the app is made of.
 *
 * @property ink Words, and the brightest light.
 * @property main What the glass and most lines are.
 * @property second Its lighter companion, for the light on glass and for what stands out among words.
 * @property hot The other colour, for the few lines and edges that glow, and for what is on right now.
 * @property ground The dark behind it all.
 * @property deep The light that is left in the dark right behind him.
 */
internal data class Palette(val ink: Color, val main: Color, val second: Color, val hot: Color, val ground: Color, val deep: Color) {
    /** The words are darker than what is behind them. */
    val pale get() = light(ground.toArgb()) > light(ink.toArgb())

    /** What the middle of a sheet of glass looks like over the room. */
    val sheet get() = if (pale) lerp(ground, Color.White, 0.45f) else Color(ground.red * 0.715f + deep.red * 0.28f, ground.green * 0.715f + deep.green * 0.28f, ground.blue * 0.715f + deep.blue * 0.28f)

    /** What the lines are made of, in the order of [dev.jarvis.astra63.look.figure.Air.DYES]. */
    fun air() = listOf(ink, main, second, hot).flatMap { listOf(it.red, it.green, it.blue) }.toFloatArray()

    /** The same character before another background, where [line] can be read. What wouldn't stand out from it gives way. */
    fun before(ground: Color, line: Color, dark: Boolean): Palette {
        val behind = light(ground.toArgb())
        fun stands(colour: Color, least: Float) =
            (0..10).map { lerp(colour, line, it / 10f) }.firstOrNull { contrast(light(it.toArgb()), behind) >= least } ?: line
        // What is on right now glows in another of his colours where its own is lost in the background.
        val glows = listOf(hot, second, main).firstOrNull { contrast(light(it.toArgb()), behind) >= 2.2f } ?: stands(hot, 2.2f)
        return Palette(line, stands(main, 1.9f), stands(second, 4.5f), glows, ground, lerp(if (dark) ground else main, Color.Black, if (dark) 0.35f else 0.5f))
    }

}

/** The palette of six colours that are written as rgb. */
internal fun palette(ink: Long, main: Long, second: Long, hot: Long, ground: Long, deep: Long): Palette {
    fun solid(rgb: Long) = Color(0xFF000000 or rgb)
    return Palette(solid(ink), solid(main), solid(second), solid(hot), solid(ground), solid(deep))
}
