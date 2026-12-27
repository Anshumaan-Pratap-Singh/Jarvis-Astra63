package dev.jarvis.astra63.look

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import dev.jarvis.astra63.core.looks.Dye
import dev.jarvis.astra63.core.looks.Part
import dev.jarvis.astra63.core.looks.Pattern
import dev.jarvis.astra63.core.looks.blend
import dev.jarvis.astra63.look.figure.contrast
import dev.jarvis.astra63.look.figure.light
import dev.jarvis.astra63.visual.at
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * What is behind a character, and the colours of the app that go with it.
 *
 * @property ways The colours that it goes through, from right behind him to its edges. They are two or four.
 * @property glow The light from two of its corners.
 * @property palette What the lines and all the glass in it are made of.
 * @property round The light is round him. Otherwise the colours lie above each other, from the top of the screen to its bottom.
 */
internal class Room(val ways: List<Color>, val glow: Color, val field: Field, val palette: Palette, val round: Boolean = true) {
    /** The colour on the way from its first one, at 0, to its last one, at 1. */
    fun at(share: Float): Color {
        val along = share.coerceIn(0f, 1f) * (ways.size - 1)
        val from = along.toInt().coerceAtMost(ways.size - 2)
        return lerp(ways[from], ways[from + 1], along - from)
    }

    val near get() = ways.first()
    val far get() = ways.last()

    /** All of it in the order of [dev.jarvis.astra63.look.figure.SKY]. */
    fun numbers(): FloatArray {
        fun Color.parts() = floatArrayOf(red, green, blue)
        val between = if (ways.size == 4) ways[1].parts() + ways[2].parts() else FloatArray(6) { i ->
            near.parts()[i % 3].let { it + (far.parts()[i % 3] - it) * (1 + i / 3) / 3 }
        }
        return near.parts() + far.parts() + glow.parts() + between
    }
}

/** The deep sea that all of them live in, with nerves of the colour [main], its lighter companion [second], and what glows in it in [hot]. */
internal fun nerves(main: Long, second: Long, hot: Long): Room {
    val palette = palette(0xEAF4FB, main, second, hot, 0x0A2140, 0x143C5E)
    val field = Field(palette.ground, palette.ink, solid(0xA9C1D5), palette.main, solid(0x041327), dark = true)
    return Room(listOf(0x12395A, 0x0A2140, 0x081A33, 0x050F24).map(::solid), palette.main, field, palette)
}

/** The same room with [tone] for what glows in it, and with what glowed before for what is on right now. A pale one stays as it is. */
internal fun Room.toned(tone: Color): Room {
    if (!field.dark || contrast(light(tone.toArgb()), light(field.ground.toArgb())) < MAIN) return this
    return Room(ways, glow, Field(field.ground, field.line, field.quiet, tone, solid(0x041327), dark = true), palette.copy(main = tone, second = lerp(tone, Color.White, 0.42f), hot = palette.main), round)
}

/** The room with the light turned down, for places where there is more to read. A dark one gets darker and a pale one paler. */
internal fun Room.calm(): Room {
    val to = if (field.dark) far else near
    return Room(ways.map { lerp(it, to, CALM) }, lerp(glow, to, CALM), field, palette, round)
}

/** The same room in the colours that the owner has asked for, if there are any in [look]. */
internal fun Persona.room(look: HisLook): Room {
    val dye = look.dyes[Part.Room] ?: return room
    val single = dye.colours.size == 1
    val asked = if (single) dye.colours else List(4) { Dye(dye.colours, Pattern.Down).at(0f, 1 - it * 2 / 3f, 0.5f) }

    // White words where they can be read on all of it, or else nearly black ones. Where neither can, it gives way a little.
    val dark = asked.minOf { contrast(light(WHITE), light(it)) } >= asked.minOf { contrast(light(BLACK), light(it)) }
    val end = if (dark) WHITE else BLACK
    val ways = asked.map { it.readable(end, if (dark) 0 else 0xFFFFFF) }.let { ways ->
        // One colour gets darker towards its other end, as the rooms do that everybody has at first, but only as far as words allow.
        if (single) ways + listOf(if (light(ways[0]) < DARK) 0.45f else 0.14f, 0.06f, 0f).map { blend(ways[0], 0, it) }.first { contrast(light(it), light(end)) >= WORDS } else ways
    }
    val ground = ways.drop(1).fold(ways[0]) { all, colour -> blend(all, colour, 0.25f / (ways.size - 1)) }
    fun reads(colour: Int) = (ways + ground).all { contrast(light(colour), light(it)) >= WORDS }
    fun towards(share: Float) = blend(end, ground, share)
    val line = listOf(0.08f, 0.04f, 0f).map(::towards).firstOrNull(::reads) ?: end
    val quiet = listOf(0.30f, 0.22f, 0.15f, 0.08f).map(::towards).firstOrNull(::reads) ?: line
    val own = room.field
    val stands = contrast(light(own.main.toArgb()), light(ground)) >= MAIN
    val field = Field(solid(ground), solid(line), solid(quiet), if (stands) own.main else solid(line), if (stands) own.on else solid(ground), dark)
    val around = Color.White.copy(alpha = if (dark) 0.35f else 0.6f).compositeOver(solid(ways[ways.size / 2]))
    return Room(ways.map(::solid), around, field, room.palette.before(solid(ground), solid(line), dark), round = single)
}

/** What has been asked of [who], where these are the looks of all characters by name. */
internal fun Map<String, HisLook>.his(who: Persona) = this[who.name] ?: HisLook()

/** This colour, or the nearest one on its way to [away] on which words in [words] can be read. */
private fun Int.readable(words: Int, away: Int): Int {
    var share = 0f
    var now = this
    while (share < 1 && contrast(light(now), light(words)) < WORDS) {
        share += 0.04f
        now = blend(this, away, share)
    }
    return now
}

private fun solid(rgb: Int) = Color(0xFF000000 or rgb.toLong())

/** So much of its difference a room gives up. */
private const val CALM = 0.35f

private const val WHITE = 0xFFFFFF
private const val BLACK = 0x0B0910

/** What gives less light than this is a dark colour. */
private const val DARK = 0.30f

/** So much brighter or darker than what they lie on words have to be. */
private const val WORDS = 4.5f

/** The same for a large button in a colour of its own, which its shape and words set off as well. */
private const val MAIN = 1.8f
