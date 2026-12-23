package dev.jarvis.astra63.core.looks

import dev.jarvis.astra63.core.things.Model
import dev.jarvis.astra63.core.things.crown
import dev.jarvis.astra63.core.things.glasses
import dev.jarvis.astra63.core.things.heart
import dev.jarvis.astra63.core.things.oval
import dev.jarvis.astra63.core.things.star
import dev.jarvis.astra63.core.things.topHat
import dev.jarvis.astra63.core.looks.Spot.Ears
import dev.jarvis.astra63.core.looks.Spot.Eyes
import dev.jarvis.astra63.core.looks.Spot.Head
import dev.jarvis.astra63.core.looks.Spot.Mouth
import dev.jarvis.astra63.core.looks.Spot.Neck
import dev.jarvis.astra63.core.looks.Spot.Nose
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val RED = 0xD0202C
private const val WHITE = 0xF4F2EC
private const val INK = 0x24222A
private const val GOLD = 0xE8B030

/** The upper part of a ball that sits on the head like a bowl, down to [low]. */
private fun Model.dome(wide: Double, tall: Double, low: Double = 0.0, deep: Double = wide) {
    egg(0.0, 0.0, 0.0, wide, tall, deep)
    cut { block(0.0, low - 1.0, 0.0, 4.0, 2.0, 4.0, round = 0.0) }
}

/** Something at [many] places round the head, each with its angle, where 0 is at the front. */
private inline fun round(many: Int, from: Double = 0.0, to: Double = 2 * PI, each: (Double) -> Unit) { for (i in 0 until many) each(from + (to - from) * i / (if (to - from > 6.2) many else many - 1)) }

private fun Model.badge(x: Double, y: Double, z: Double, size: Double) = slab(x, y, z, size * 0.4, *star(5, size, size * 0.45))
private fun Model.love(x: Double, y: Double, z: Double, size: Double) = slab(x, y, z, 0.12, *heart(size))

private fun Model.blossom(x: Double, y: Double, z: Double, size: Double, turn: Double, rgb: Int, lean: Double = 0.0) {
    val t = Math.toRadians(turn); val l = Math.toRadians(lean)
    paint(rgb)
    for (i in 0 until 5) {
        val a = i * 2 * PI / 5; val u = cos(a) * size * 0.62; val v = sin(a) * size * 0.62
        egg(x + u * cos(t) + v * sin(t) * sin(l), y + v * cos(l), z - u * sin(t) + v * cos(t) * sin(l), size * 0.46, size * 0.46, size * 0.26, turn = turn, lean = lean)
    }
    paint(0xFFDC50); ball(x + sin(t) * size * 0.2, y, z + cos(t) * size * 0.2, size * 0.30)
}

/** Long hair, combed back from a high forehead, over the top of the head and down behind the ears. */
internal fun Model.hair(rgb: Int) {
    paint(rgb); egg(0.0, 0.05, -0.20, 1.04, 0.76, 0.90); melt(0.07)
    for (i in 0..30) {
        val side = (i - 15) / 15.0 + 0.02 * sin(i * 5.1); val w = abs(side); val a = side * 1.62; val x = sin(a); val wave = 0.05 * sin(i * 2.3); val thick = 0.052 + 0.016 * sin(i * 3.7)
        val y = 0.33 * cos(a * 0.9) + 0.05 * cos(3 * a) + 0.03 * sin(i * 1.7); val r = 1.02 * sqrt(1 - (y / 0.74) * (y / 0.74))
        tail(
            x * r, y, cos(a) * r - 0.03, 0.028, x * (0.86 + 0.20 * w), 0.76 * (1 - 0.86 * w * w) + wave * 0.4, 0.12 - 0.36 * w, thick,
            x * (1.00 + 0.05 * w) + wave, 0.34 - 0.80 * w, -0.62 + 0.10 * w, thick * 1.2, x * 1.08 - wave * 1.4, -0.80 - 0.60 * w * w, -0.80 + 0.38 * w, thick * 1.2, x * 1.00 + wave * 2, -1.25 - (0.75 + 2 * abs(wave)) * w * w, -0.76 + 0.36 * w, 0.02, steps = 4,
        )
    }
}

/** All that can be worn. */
internal val GARMENTS: List<Garment> = listOf(
    // ---- On the head ----
    Garment("hat", "fedora", "trilby", "detective hat", "gangster hat", spot = Head, main = 0x6A4A32) { main, _ ->
        paint(main); melt(0.05); slab(0.0, 0.02, 0.0, 0.07, *oval(1.62, 1.62), lean = 90.0); limb(0.0, 0.02, 0.0, 1.03, 0.0, 0.62, -0.05, 0.86)
        cut { egg(0.0, 1.56, -0.05, 0.34, 0.26, 0.95); both { egg(0.72, 1.36, 0.72, 0.34, 0.42, 0.30, turn = 40.0) } }; cut { block(0.0, -0.62, 0.0, 4.0, 1.2, 4.0, round = 0.0) }
        melt(0.0); paint(0x2A1E1A); slab(0.0, 0.20, 0.0, 0.26, *oval(1.045, 1.045), lean = 90.0)
    },
    Garment("top hat", "magician hat", "gentleman's hat", spot = Head, main = INK, dots = 8_000) { main, _ -> topHat(0.0, 0.02, 0.0, 1.03, main) },
    Garment("bowler hat", "bowler", "derby", spot = Head, main = INK) { main, _ ->
        paint(main); melt(0.06); slab(0.0, 0.02, 0.0, 0.08, *oval(1.42, 1.42), lean = 90.0); dome(1.04, 1.06, 0.0); melt(0.0); paint(0x5A5A66); slab(0.0, 0.17, 0.0, 0.22, *oval(1.055, 1.055), lean = 90.0)
    },
    Garment("crown", "king's crown", "queen's crown", "tiara", "royal crown", spot = Head, main = GOLD, dots = 8_000) { main, _ -> crown(0.0, 0.22, 0.0, 1.03, 1.03, main) },
    Garment("cap", "baseball cap", "snapback", "sports cap", spot = Head, main = RED) { main, _ ->
        paint(main); melt(0.03); dome(1.05, 0.98, -0.06); melt(0.02); slab(0.0, -0.02, 1.36, 0.08, *oval(0.74, 0.74), lean = 98.0)
        melt(0.0); ball(0.0, 0.99, 0.0, 0.09); paint(WHITE); egg(0.0, 0.50, 0.92, 0.26, 0.24, 0.07, lean = -28.0)
    },
    Garment("beanie", "woolly hat", "winter hat", "bobble hat", "knitted hat", spot = Head, main = 0x2F6CB8) { main, _ ->
        paint(main); melt(0.02); dome(1.07, 1.04, 0.0); for (i in 0 until 28) { val a = i * PI / 14; limb(cos(a) * 1.09, -0.10, sin(a) * 1.09, 0.115, cos(a) * 1.07, 0.24, sin(a) * 1.07, 0.115) }
        melt(0.0); paint(WHITE); ball(0.0, 1.16, 0.0, 0.25)
    },
    Garment("cowboy hat", "stetson", "cowgirl hat", "sheriff hat", "western hat", spot = Head, main = 0x9C6432, dots = 8_000) { main, _ ->
        paint(main); melt(0.08); slab(0.0, -0.16, 0.0, 0.07, *oval(1.95, 1.50), lean = 90.0, bend = -0.17); limb(0.0, 0.02, 0.0, 1.03, 0.0, 0.78, 0.0, 0.76)
        cut { egg(0.0, 1.66, 0.0, 0.26, 0.42, 0.9); both { egg(0.62, 1.40, 0.62, 0.30, 0.46, 0.28, turn = 42.0) } }; cut { block(0.0, -1.24, 0.0, 1.8, 2.0, 2.6, round = 0.0) }
        melt(0.0); paint(0x4A2C18); slab(0.0, 0.16, 0.0, 0.18, *oval(1.05, 1.05), lean = 90.0); paint(GOLD); badge(0.0, 0.17, 1.07, 0.13)
    },
    Garment("wizard hat", "witch hat", "witch's hat", "wizard's hat", "pointy hat", "pointed hat", "sorcerer hat", spot = Head, main = 0x3C2C9C, dots = 8_000) { main, _ ->
        paint(main); melt(0.05); slab(0.0, 0.0, 0.0, 0.07, *oval(1.66, 1.66), lean = 90.0); tail(0.0, 0.0, 0.0, 1.02, 0.02, 0.70, 0.0, 0.66, 0.10, 1.35, -0.06, 0.36, 0.42, 1.92, -0.12, 0.13, 0.78, 2.10, -0.10, 0.03)
        cut { block(0.0, -1.04, 0.0, 4.0, 2.0, 4.0, round = 0.0) }; melt(0.0); paint(GOLD); slab(0.0, 0.14, 0.0, 0.18, *oval(1.03, 1.03), lean = 90.0)
        for ((x, y, z) in listOf(Triple(-0.36, 0.66, 0.60), Triple(0.40, 0.98, 0.42), Triple(-0.02, 1.22, 0.42))) badge(x, y, z, 0.13)
    },
    Garment("santa hat", "christmas hat", "father christmas hat", "elf hat", spot = Head, main = RED, dots = 8_000) { main, _ ->
        paint(main); melt(0.06); tail(0.0, 0.05, 0.0, 1.00, 0.05, 0.62, -0.02, 0.76, 0.40, 1.16, -0.05, 0.46, 0.98, 1.10, 0.0, 0.24, 1.36, 0.62, 0.10, 0.11); cut { block(0.0, -1.0, 0.0, 4.0, 2.0, 4.0, round = 0.0) }
        melt(0.05); paint(WHITE); for (i in 0 until 22) { val a = i * PI / 11; ball(cos(a) * 1.06, 0.03 + sin(i * 2.4) * 0.02, sin(a) * 1.06, 0.20) }; ball(1.42, 0.46, 0.12, 0.23)
    },
    Garment("party hat", "birthday hat", spot = Head, main = 0xF0509C, dots = 4_000) { main, _ ->
        paint(main); turned(0.0, 0.42, 0.0, 0.0, 0.0, 0.62, 0.0, 0.0, 1.36); stain { paint(0x50D0F0); for (i in 0..3) turned(0.0, 0.50 + i * 0.34, 0.0, 0.0, 0.0, 0.80, 0.0, 0.80, 0.13, 0.0, 0.13) }
        paint(0xFFDC50); for (i in 0 until 9) { val a = i * 2.4; limb(0.0, 1.76, 0.0, 0.05, cos(a) * 0.20, 1.80 + sin(i * 1.7) * 0.16, sin(a) * 0.20, 0.03) }
    },
    Garment("chef's hat", "chef hat", "cook's hat", "chefs hat", spot = Head, main = WHITE) { main, _ ->
        paint(main); melt(0.16); for (i in 0 until 9) { val a = i * 2 * PI / 9; ball(cos(a) * 0.74, 1.12 + sin(i * 2.1) * 0.06, sin(a) * 0.74, 0.52) }; ball(0.0, 1.30, 0.0, 0.72); melt(0.02)
        for (i in 0 until 26) { val a = i * PI / 13; limb(cos(a) * 1.0, 0.0, sin(a) * 1.0, 0.14, cos(a) * 0.94, 0.82, sin(a) * 0.94, 0.15) }
    },
    Garment("viking helmet", "helmet", "horned helmet", "warrior helmet", spot = Head, main = 0xA8B0BC, dots = 7_000) { main, _ ->
        paint(main); dome(1.08, 1.0, -0.04); paint(0xB08438); ring(0.0, 0.0, 0.0, 1.08, 0.11); limb(0.0, 0.06, 1.12, 0.09, 0.0, 0.70, 0.84, 0.08, 0.0, 1.04, 0.0, 0.08, 0.0, 0.70, -0.84, 0.08); limb(0.0, 0.0, 1.14, 0.10, 0.0, -0.52, 1.22, 0.07)
        round(12) { a -> ball(sin(a) * 1.18, 0.0, cos(a) * 1.18, 0.05) }; both { paint(0x6A4A2C); limb(1.02, 0.30, 0.0, 0.25, 1.18, 0.34, 0.0, 0.24); paint(0xF0E4C8); tail(1.12, 0.33, 0.0, 0.22, 1.62, 0.52, 0.04, 0.17, 1.84, 1.02, 0.06, 0.10, 1.72, 1.48, 0.08, 0.02) }
    },
    Garment("space helmet", "astronaut helmet", "astronaut's helmet", spot = Head, main = WHITE, dots = 9_000) { main, _ ->
        paint(main); egg(0.0, -0.78, 0.0, 1.62, 1.72, 1.62); cut { egg(0.0, -0.78, 0.0, 1.46, 1.56, 1.46); egg(0.0, -0.86, 1.52, 1.10, 1.02, 1.10) }; paint(0xE89030); ring(0.0, -0.86, 1.02, 1.14, 0.09, lean = 90.0); both { paint(0x8A94A4); can(1.60, -0.80, 0.0, 0.32, 0.20, roll = 90.0) }
    },
    Garment("turban", "pagri", "safa", "pagdi", spot = Head, main = 0xF08A1E, dots = 8_000) { main, _ ->
        paint(main); melt(0.02); dome(1.02, 0.94, 0.0)
        for (i in 0..6) { val h = i * 0.13; val r = 1.10 - i * i * 0.012; for (k in 0 until 26) { val a = k * PI / 13; val b = a + PI / 13; val wave = if (i % 2 == 0) 0.12 else -0.12; limb(cos(a) * r, h + 0.05 + wave * abs(sin(a)), sin(a) * r, 0.155, cos(b) * r, h + 0.05 + wave * abs(sin(b)), sin(b) * r, 0.155) } }
        melt(0.0); paint(GOLD); egg(0.0, 0.62, 1.10, 0.13, 0.20, 0.07); paint(0xC01C34); ball(0.0, 0.60, 1.18, 0.075); paint(WHITE); egg(0.0, 1.06, 1.02, 0.09, 0.34, 0.05, lean = -10.0)
    },
    Garment("headphones", "headset", spot = Head, main = 0x2A2A32, pair = true, dots = 4_500) { main, _ ->
        paint(main); for (i in 0 until 18) { val a = i * PI / 18; val b = a + PI / 18; limb(cos(a) * 1.17, -0.55 + sin(a) * 1.42, 0.0, 0.085, cos(b) * 1.17, -0.55 + sin(b) * 1.42, 0.0, 0.085) }
        both { can(1.24, -0.72, 0.05, 0.44, 0.26, round = 0.10, roll = 90.0); paint(0xE04848); can(1.38, -0.72, 0.05, 0.27, 0.05, roll = 90.0); paint(main) }
    },
    Garment("halo", "angel halo", "angel's halo", "angel ring", spot = Head, main = 0xFFE27A, dots = 3_000) { main, _ -> paint(main); ring(0.0, 1.10, 0.0, 0.80, 0.085) },
    Garment("horns", "devil horns", "devil's horns", "demon horns", "little horns", spot = Head, main = 0xB01420, pair = true, dots = 2_500) { main, _ -> both { paint(main); tail(0.50, 0.40, 0.55, 0.20, 0.72, 0.78, 0.62, 0.16, 0.72, 1.14, 0.60, 0.09, 0.56, 1.36, 0.56, 0.015) } },
    Garment("bunny ears", "rabbit ears", spot = Head, main = WHITE, pair = true, dots = 4_000) { main, _ -> both { paint(main); melt(0.03); egg(0.36, 1.16, 0.12, 0.20, 0.74, 0.12, roll = -10.0); stain { paint(0xFFA8C0); egg(0.36, 1.14, 0.26, 0.11, 0.58, 0.14, roll = -10.0) } } },
    Garment("cat ears", "kitty ears", "kitten ears", spot = Head, main = 0x3A3640, pair = true, dots = 3_000) { main, _ -> both { paint(main); slab(0.60, 0.72, 0.20, 0.16, -0.34, -0.30, 0.32, -0.36, 0.16, 0.48, turn = 14.0, roll = -12.0); paint(0xFFA0B8); slab(0.61, 0.68, 0.29, 0.06, -0.18, -0.20, 0.19, -0.24, 0.10, 0.26, turn = 14.0, roll = -12.0) } },
    Garment("antlers", "reindeer antlers", "deer antlers", spot = Head, main = 0x8A5C34, pair = true, dots = 3_500) { main, _ ->
        both { paint(main); tail(0.34, 0.44, 0.20, 0.10, 0.62, 0.92, 0.10, 0.09, 1.04, 1.32, 0.06, 0.07, 1.16, 1.86, 0.10, 0.03); tail(0.60, 0.88, 0.10, 0.07, 0.42, 1.26, 0.22, 0.05, 0.48, 1.56, 0.26, 0.02); tail(1.02, 1.30, 0.06, 0.06, 1.44, 1.48, 0.16, 0.04, 1.62, 1.80, 0.20, 0.02) }
    },
    Garment("flower crown", "flowers", "flowers in your hair", "crown of flowers", "flower wreath", spot = Head, main = 0xFF8CB4, dots = 7_000) { main, _ ->
        paint(0x4C8C3C); ring(0.0, 0.06, 0.0, 1.05, 0.06); val colours = intArrayOf(main, WHITE, 0xFFC04C, main, 0xC48CF0, WHITE)
        var i = 0; round(13) { a -> paint(0x4C8C3C); egg(sin(a + 0.24) * 1.10, 0.04, cos(a + 0.24) * 1.10, 0.20, 0.08, 0.06, turn = Math.toDegrees(a + 0.24)); blossom(sin(a) * 1.13, 0.08, cos(a) * 1.13, if (i % 2 == 0) 0.30 else 0.23, Math.toDegrees(a), colours[i++ % 6]) }
    },
    Garment("laurel wreath", "laurel", "wreath", "olive wreath", "laurels", spot = Head, main = 0x5C8C3C, dots = 6_000) { main, _ ->
        paint(main); ring(0.0, 0.04, 0.0, 1.05, 0.04)
        both { for (i in 0..13) { val a = 0.12 + i * 0.205; for (s in listOf(-1, 1)) egg(sin(a) * 1.11, 0.06 + s * 0.11, cos(a) * 1.11, 0.19, 0.075, 0.035, turn = Math.toDegrees(a), roll = -s * 32.0) } }
    },
    Garment("sombrero", "mexican hat", spot = Head, main = 0xE0B050, dots = 9_000) { main, _ ->
        paint(main); melt(0.06); turned(0.0, 0.0, 0.0, 0.0, 0.0, 1.70, -0.06, 2.15, 0.10, 2.28, 0.34, 2.36, 0.32, 2.20, 0.0, 1.70, -0.16, 0.0, -0.12, soft = true); limb(0.0, 0.0, 0.0, 1.03, 0.0, 1.06, 0.0, 0.44); cut { block(0.0, -1.20, 0.0, 5.0, 2.0, 5.0, round = 0.0) }
        stain { melt(0.0); paint(RED); turned(0.0, 0.0, 0.0, 0.0, 0.26, 1.12, 0.26, 1.12, 0.12, 0.0, 0.12); paint(0x2A8C5C); turned(0.0, 0.0, 0.0, 0.0, 0.46, 1.12, 0.46, 1.12, 0.36, 0.0, 0.36); paint(RED); ring(0.0, 0.20, 0.0, 2.22, 0.12) }
    },
    Garment("pirate hat", "tricorn", "captain's hat", "captain hat", "admiral hat", spot = Head, main = INK, dots = 7_000) { main, _ ->
        paint(main); melt(0.05); dome(1.04, 0.92, 0.0); slab(0.0, 0.42, 0.98, 0.10, -1.72, -0.34, -1.10, -0.40, 0.0, -0.46, 1.10, -0.40, 1.72, -0.34, 1.22, 0.24, 0.62, 0.66, 0.0, 0.80, -0.62, 0.66, -1.22, 0.24, bend = -0.24)
        slab(0.0, 0.36, -0.98, 0.10, -1.50, -0.30, 1.50, -0.30, 0.90, 0.36, 0.0, 0.50, -0.90, 0.36, bend = 0.24); melt(0.0); paint(WHITE); egg(0.0, 0.62, 1.05, 0.20, 0.19, 0.06); egg(0.0, 0.45, 1.06, 0.12, 0.09, 0.05); limb(-0.34, 0.26, 1.03, 0.035, 0.34, 0.50, 1.03, 0.035); limb(0.34, 0.26, 1.03, 0.035, -0.34, 0.50, 1.03, 0.035)
        stain { paint(INK); both { ball(0.08, 0.63, 1.11, 0.05) } }
    },
    Garment("graduation cap", "mortarboard", "graduation hat", "scholar's cap", spot = Head, main = INK, dots = 6_000) { main, _ ->
        paint(main); melt(0.02); dome(1.04, 0.86, -0.04); melt(0.0); block(0.0, 0.82, 0.0, 2.3, 0.07, 2.3, turn = 45.0); paint(GOLD); ball(0.0, 0.88, 0.0, 0.08); limb(0.0, 0.88, 0.0, 0.03, 1.05, 0.88, 0.52, 0.03, 1.10, 0.30, 0.56, 0.03); limb(1.10, 0.34, 0.56, 0.06, 1.10, -0.02, 0.56, 0.12)
    },
    Garment("bandana", "headband", "sweatband", spot = Head, main = RED, dots = 4_000) { main, _ -> paint(main); for (h in listOf(-0.06, 0.05, 0.16)) ring(0.0, h, 0.0, 1.04, 0.085); tail(0.10, 0.04, -1.08, 0.12, 0.42, -0.20, -1.26, 0.13, 0.52, -0.62, -1.24, 0.03); tail(-0.10, 0.04, -1.08, 0.12, -0.30, -0.24, -1.28, 0.13, -0.26, -0.72, -1.26, 0.03) },
    Garment("afro", "curly hair", "big hair", "curls", spot = Head, main = 0x2C1C14, dots = 10_000) { main, _ ->
        paint(main); melt(0.10); for (i in 0 until 90) { val h = 1 - (i + 0.5) / 90 * 1.45; val r = sqrt(1 - h * h); val a = i * 2.39996; val z = cos(a) * r; if (z > 0.50 && h < 0.30) continue; ball(sin(a) * r * 1.22, 0.10 + h * 1.06, z * 1.22 - 0.08, 0.34) }
    },
    Garment("wig", "long hair", "longer hair", spot = Head, main = 0x5C3820, dots = 10_000) { main, _ ->
        paint(main); melt(0.05); dome(1.10, 0.92, 0.0)
        for (i in 0 until 26) { val a = 0.62 + i * (2 * PI - 1.24) / 25; val x = sin(a); val z = cos(a); val w = sin(i * 1.9) * 0.10; tail(x * 0.92, 0.44, z * 0.92, 0.16, x * 1.12, -0.10, z * 1.12, 0.17, x * (1.20 + w), -1.00, z * 1.14, 0.16, x * (1.14 - w), -1.75, z * 1.10, 0.13, x * (1.22 + w), -2.30, z * 1.08, 0.03) }
        cut { limb(0.0, 0.66, 0.92, 0.02, 0.0, 1.0, 0.0, 0.03) }
    },
    Garment("mohawk", "mohican", "punk hair", spot = Head, main = 0xF02CA0, dots = 5_000) { main, _ -> paint(main); melt(0.03); for (i in 0..14) { val a = -0.75 + i * 0.17; val y = cos(a) * 0.62; val z = -sin(a) * 1.0; limb(0.0, y, z, 0.13, 0.0, y + cos(a) * 0.86 * (1 - 0.3 * a * a / 3), z - sin(a) * 0.80, 0.02) } },
    Garment("bun", "man bun", "top knot", "hair bun", spot = Head, main = 0x3A2618, dots = 5_000) { main, _ -> paint(main); melt(0.05); dome(1.05, 0.80, 0.0); cut { egg(0.0, -0.10, 1.25, 0.80, 0.62, 0.55) }; ball(0.0, 0.94, -0.35, 0.36); melt(0.0); paint(RED); ring(0.0, 0.72, -0.30, 0.27, 0.05, lean = -14.0) },
    Garment("unicorn horn", "horn", spot = Head, main = 0xFFE0F0, dots = 2_000) { main, _ -> paint(main); limb(0.0, 0.36, 0.86, 0.17, 0.0, 1.34, 1.34, 0.01); stain { paint(GOLD); for (i in 0..5) { val k = i / 6.0; ring(0.0, 0.42 + k * 0.92, 0.88 + k * 0.46, 0.17 * (1 - k), 0.030, lean = 27.0) } } },
    Garment("antennae", "antenna", "alien antennae", "feelers", spot = Head, main = 0x58D858, pair = true, dots = 1_500) { main, _ -> both { paint(main); tail(0.22, 0.54, 0.40, 0.045, 0.34, 1.00, 0.52, 0.035, 0.62, 1.36, 0.60, 0.03); paint(0xFFE050); ball(0.66, 1.42, 0.61, 0.13) } },
    Garment("bow", "ribbon", "hair bow", "hair ribbon", spot = Head, main = 0xF0508C, dots = 2_500) { main, _ -> paint(main); melt(0.03); egg(0.32, 0.72, 0.52, 0.34, 0.24, 0.12, roll = 18.0); egg(-0.30, 0.72, 0.52, 0.34, 0.24, 0.12, roll = -18.0); cut { egg(0.44, 0.76, 0.56, 0.14, 0.10, 0.14); egg(-0.42, 0.76, 0.56, 0.14, 0.10, 0.14) }; ball(0.01, 0.68, 0.56, 0.13) },
    Garment("bald cap", spot = Head, main = 0xDCA67E) { main, _ -> paint(main); dome(1.0, 0.70, -0.05) },

    // ---- On the eyes ----
    Garment("sunglasses", "shades", "dark glasses", "aviators", "cool glasses", spot = Eyes, main = 0x1E1C22, pair = true, dots = 3_000) { main, ears -> paint(main); glasses(0.0, -0.04, 0.10, 1.0, 2.7, dark = true, rgb = main, wide = ears) },
    Garment("glasses", "spectacles", "specs", "reading glasses", "nerd glasses", "round glasses", spot = Eyes, main = 0x2A2428, pair = true, dots = 2_200) { main, ears -> paint(main); glasses(0.0, -0.04, 0.10, 1.0, 2.7, dark = false, rgb = main, wide = ears) },
    Garment("heart glasses", "heart shaped glasses", "heart sunglasses", "heart shaped sunglasses", "love glasses", spot = Eyes, main = 0xF0285C, pair = true, dots = 3_000) { main, ears ->
        paint(main); both { love(1.0, -0.06, 0.12, 0.84); limb(0.0, 0.18, 0.14, 0.07, 0.36, 0.20, 0.12, 0.07); limb(1.72, 0.26, 0.08, 0.07, ears, 0.26, -0.5, 0.07, ears, 0.22, -2.4, 0.06); stain { paint(0x5C1428); love(1.0, -0.06, 0.12, 0.66) }; paint(main) }
    },
    Garment("star glasses", "star shaped glasses", "star sunglasses", "elton john glasses", spot = Eyes, main = 0xFFC83C, pair = true, dots = 3_000) { main, ears ->
        paint(main); both { badge(1.0, -0.04, 0.12, 0.98); limb(0.0, 0.14, 0.14, 0.07, 0.36, 0.14, 0.12, 0.07); limb(1.72, 0.22, 0.08, 0.07, ears, 0.24, -0.5, 0.07, ears, 0.20, -2.4, 0.06); stain { paint(0x4A2C5C); egg(1.0, -0.04, 0.24, 0.46, 0.46, 0.2) }; paint(main) }
    },
    Garment("3d glasses", "three d glasses", "cinema glasses", spot = Eyes, main = WHITE, pair = true, dots = 3_000) { main, ears ->
        paint(main); block(0.0, 0.0, 0.12, 3.5, 1.10, 0.06); both { block(1.74, 0.20, -0.2, 0.06, 0.34, 0.7); limb(1.74, 0.20, -0.5, 0.07, ears, 0.2, -2.4, 0.06) }; paint(0xE8203C); block(-0.98, -0.02, 0.15, 1.18, 0.66, 0.05); paint(0x20A0F0); block(0.98, -0.02, 0.15, 1.18, 0.66, 0.05)
    },
    Garment("goggles", "ski goggles", "swimming goggles", "steampunk goggles", spot = Eyes, main = 0xB07C38, pair = true, dots = 3_500) { main, ears ->
        paint(0x4A3020); both { limb(1.7, 0.0, 0.0, 0.20, ears + 0.1, 0.05, -0.9, 0.20, ears + 0.1, 0.05, -2.2, 0.20) }; paint(main); both { can(1.0, 0.0, 0.12, 0.88, 0.46, lean = 90.0) }; limb(-0.3, 0.0, 0.2, 0.10, 0.3, 0.0, 0.2, 0.10); paint(0x3C6878); both { can(1.0, 0.0, 0.34, 0.66, 0.10, lean = 90.0) }
    },
    Garment("vr headset", "vr goggles", "virtual reality headset", spot = Eyes, main = WHITE, dots = 4_500) { main, ears -> paint(main); block(0.0, 0.0, 0.50, 3.9, 1.80, 1.20, round = 0.35); paint(INK); block(0.0, 0.0, 0.92, 3.3, 1.30, 0.42, round = 0.30); both { paint(0x50505C); limb(1.9, 0.1, 0.2, 0.18, ears + 0.1, 0.1, -0.9, 0.18, ears + 0.1, 0.1, -2.4, 0.18) } },
    Garment("monocle", spot = Eyes, main = GOLD, dots = 1_600) { main, _ -> paint(main); ring(1.0, -0.04, 0.14, 0.78, 0.075, lean = 90.0); tail(1.70, -0.30, 0.12, 0.03, 2.10, -1.10, -0.2, 0.03, 2.02, -2.0, -0.3, 0.03, 2.2, -2.8, -0.5, 0.03) },
    Garment("eye patch", "eyepatch", "pirate patch", "patch", spot = Eyes, main = 0x18161C, dots = 2_200) { main, ears -> paint(main); egg(1.0, -0.06, 0.10, 0.80, 0.74, 0.16); limb(1.4, 0.40, 0.06, 0.06, ears + 0.05, 0.80, -0.9, 0.06); limb(0.5, 0.40, 0.12, 0.06, -0.6, 1.06, 0.14, 0.06, -1.7, 1.5, -0.3, 0.06, -ears, 1.7, -1.2, 0.06) },
    Garment("mask", "superhero mask", "superhero", "domino mask", "zorro mask", "bandit mask", "masquerade mask", spot = Eyes, main = 0x18161C, dots = 4_000) { main, ears ->
        paint(main); slab(0.0, 0.0, 0.06, 0.12, -2.15, 0.62, -1.6, 0.86, -0.8, 0.92, 0.0, 0.62, 0.8, 0.92, 1.6, 0.86, 2.15, 0.62, 1.95, -0.30, 1.3, -0.80, 0.55, -0.70, 0.18, -0.36, -0.18, -0.36, -0.55, -0.70, -1.3, -0.80, -1.95, -0.30, bend = -0.16)
        both { limb(1.95, 0.35, -0.55, 0.10, ears, 0.3, -1.5, 0.08) }; cut { both { egg(1.0, -0.02, 0.0, 0.62, 0.36, 1.2) } }
    },

    // ---- On the nose, the mouth and the ears ----
    Garment("clown nose", "red nose", "rudolph nose", "round nose", spot = Nose, main = 0xF01C2C, dots = 1_800) { main, _ -> paint(main); ball(0.0, 0.0, 0.05, 1.18) },
    Garment("nose ring", "nose piercing", "nath", spot = Nose, main = GOLD, dots = 500) { main, _ -> paint(main); ring(0.72, -0.62, -0.30, 0.42, 0.07, turn = 90.0, lean = 90.0) },
    Garment("handlebar moustache", "fake moustache", "curly moustache", "moustache", "mustache", "handlebar mustache", spot = Mouth, main = 0x2A1C16, dots = 2_200) { main, _ -> paint(main); melt(0.08); both { tail(0.0, 0.50, 0.12, 0.20, 0.55, 0.44, 0.12, 0.24, 1.10, 0.20, 0.0, 0.17, 1.56, 0.36, -0.10, 0.09, 1.60, 0.72, -0.10, 0.05, 1.36, 0.74, -0.06, 0.04) } },
    Garment("pipe", "smoking pipe", spot = Mouth, main = 0x6C3A1E, dots = 1_600) { main, _ -> paint(0x1E1A1C); limb(0.62, -0.06, 0.05, 0.09, 1.05, -0.30, 1.1, 0.10); paint(main); tail(1.05, -0.30, 1.1, 0.12, 1.22, -0.52, 1.6, 0.15, 1.28, -0.60, 1.9, 0.24); turned(1.30, -0.66, 2.0, 0.0, -0.10, 0.30, -0.06, 0.40, 0.30, 0.38, 0.86, 0.28, 0.86, 0.27, 0.66, 0.0, 0.62) },
    Garment("fangs", "vampire teeth", "vampire fangs", spot = Mouth, main = WHITE, pair = true, dots = 500) { main, _ -> both { paint(main); limb(0.44, -0.02, 0.02, 0.10, 0.42, -0.46, 0.06, 0.012) } },
    Garment("surgical mask", "face mask", "medical mask", "ninja mask", spot = Mouth, main = 0x8CC8E8, dots = 4_000) { main, _ -> paint(main); egg(0.0, -0.10, -0.55, 2.35, 1.42, 1.15); cut { egg(0.0, -0.10, -0.75, 2.30, 1.40, 1.12); block(0.0, 0.0, -1.9, 6.0, 4.0, 2.6, round = 0.0) }; both { limb(2.05, 0.45, -0.72, 0.05, 3.9, 0.95, -3.2, 0.05); limb(2.05, -0.65, -0.72, 0.05, 3.9, -0.10, -3.2, 0.05) } },
    Garment("earrings", "hoops", "hoop earrings", "gold earrings", "earring", spot = Ears, main = GOLD, pair = true, dots = 1_600) { main, _ -> both { paint(main); ring(1.02, -0.30, 0.0, 0.16, 0.022, turn = 90.0, lean = 90.0); ball(1.02, -0.12, 0.0, 0.04) } },

    // ---- Under the chin ----
    Garment("bow tie", "bowtie", "dicky bow", spot = Neck, main = RED, dots = 2_800) { main, _ -> paint(main); melt(0.05); both { slab(0.62, 0.0, 0.0, 0.34, -0.50, -0.16, 0.44, -0.52, 0.50, 0.0, 0.44, 0.52, -0.50, 0.16) }; ball(0.0, 0.0, 0.08, 0.26); stain { melt(0.0); paint(WHITE); for (i in 0..11) ball(-1.0 + (i % 6) * 0.40, if (i < 6) 0.18 else -0.18, 0.18, 0.07) } },
    Garment("tie", "necktie", spot = Neck, main = 0x243C8C, dots = 3_200) { main, _ -> paint(main); melt(0.02); slab(0.0, 0.0, 0.0, 0.30, -0.34, 0.24, 0.34, 0.24, 0.18, -0.24, -0.18, -0.24); slab(0.0, -1.30, 0.0, 0.16, -0.16, 1.08, 0.16, 1.08, 0.46, -0.80, 0.0, -1.30, -0.46, -0.80); stain { melt(0.0); paint(0xE8D8A0); for (i in 0..5) block(0.0, -0.45 - i * 0.40, 0.0, 1.6, 0.08, 1.0, roll = 32.0) } },
    Garment("scarf", "woolly scarf", "shawl", spot = Neck, main = RED, dots = 9_000) { main, _ ->
        paint(main); melt(0.08); for (h in 0..2) ring(0.0, 0.10 + h * 0.28, -1.35, 1.75 - 0.1 * h, 0.27, lean = 8.0 - h * 6, roll = h * 5.0 - 4); limb(0.75, 0.0, 0.18, 0.30, 0.95, -0.9, 0.36, 0.34, 0.90, -2.0, 0.40, 0.36); stain { melt(0.0); paint(WHITE); for (i in 0..2) block(0.9, -0.62 - i * 0.52, 0.4, 1.4, 0.18, 1.4) }
    },
    Garment("necklace", "gold chain", "chain", "beads", "pearls", "pearl necklace", "gold necklace", spot = Neck, main = GOLD, dots = 5_000) { main, _ -> round(44) { a -> paint(main); ball(sin(a) * 1.9, -0.55 - cos(a) * 0.55, -1.15 + cos(a) * 1.55, 0.14) }; ball(0.0, -1.30, 0.42, 0.26); paint(RED); ball(0.0, -1.30, 0.60, 0.14) },
    Garment("garland", "flower garland", "mala", "flower necklace", "lei", "haar", spot = Neck, main = 0xF89820, dots = 9_000) { main, _ -> var i = 0; round(30) { a -> blossom(sin(a) * 2.0, -0.70 - cos(a) * 0.75, -1.10 + cos(a) * 1.65, 0.40, Math.toDegrees(a), if (i++ % 3 == 2) WHITE else main, lean = 20.0) } },
    Garment("ruff", "shakespeare collar", "elizabethan collar", spot = Neck, main = WHITE, dots = 8_000) { main, _ -> paint(main); melt(0.02); for (i in 0 until 40) { val a = i * PI / 20; val h = if (i % 2 == 0) 0.22 else -0.10; limb(sin(a) * 1.5, h * 0.5 - 0.1, -1.35 + cos(a) * 1.4, 0.10, sin(a) * 2.5, h - 0.2 - cos(a) * 0.2, -1.35 + cos(a) * 2.2, 0.15) } },
    Garment("cape", "cloak", "vampire cape", "superhero cape", "robe", spot = Neck, main = 0xA01424, dots = 10_000) { main, _ ->
        paint(main); melt(0.10); both { for (i in 0..9) { val a = 0.55 + i * 0.27; tail(sin(a) * 1.8, 1.3 + i * 0.10, -1.7 + cos(a) * 1.7, 0.10, sin(a) * 1.95, 0.1, -1.6 + cos(a) * 1.8, 0.20, sin(a) * 2.9, -1.2, -1.6 + cos(a) * 2.1, 0.26, sin(a) * 3.4, -2.8, -1.6 + cos(a) * 2.2, 0.26) } }; melt(0.0); paint(GOLD); ball(0.0, -0.35, 0.12, 0.24); both { limb(0.1, -0.35, 0.10, 0.07, 1.1, -0.15, -0.15, 0.07) }
    },
    Garment("wings", "angel wings", spot = Neck, main = WHITE, pair = true, dots = 9_000) { main, _ -> both { paint(main); melt(0.05); for (i in 0..8) { val a = Math.toRadians(68.0 - i * 15.5); val l = 3.2 - i * 0.17; limb(1.6 + cos(a) * 0.4, 0.4 + sin(a) * 0.4, -3.4, 0.34, 1.6 + cos(a) * l, 0.4 + sin(a) * l, -3.7, 0.16) }; tail(0.6, -0.5, -3.1, 0.40, 1.7, 0.7, -3.2, 0.42, 2.7, 2.4, -3.3, 0.30, 3.0, 3.2, -3.4, 0.16) } },
)

/** What is worn at the same spot takes the place of the other, except for what goes together. */
internal fun Garment.replaces(other: Garment) = spot == other.spot && (spot != Neck || name !in BEHIND && other.name !in BEHIND) && spot != Mouth || name == other.name
private val BEHIND = setOf("wings", "cape")
