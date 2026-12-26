package dev.jarvis.astra63.core.things

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// Plants, food, the sky, and people. y is up, and the owner looks along z.

private const val BARK = 0x6E4A2C
private const val LEAF = 0x4C8F3A
private const val GOLDEN = 2.399963

/** [many] places on a ball, spread evenly: x, y, z of each. */
private inline fun around(many: Int, put: (Int, Double, Double, Double) -> Unit) {
    for (i in 0 until many) { val y = 1 - 2 * (i + 0.5) / many; val r = sqrt(1 - y * y); put(i, cos(i * GOLDEN) * r, y, sin(i * GOLDEN) * r) }
}

/** A ring of petals that open upwards. [open] is how far they lean outwards, in degrees from the upright. */
private fun Model.petals(many: Int, y: Double, from: Double, long: Double, wide: Double, open: Double, shift: Double = 0.0, thin: Double = 0.03) {
    val a = Math.toRadians(open)
    for (i in 0 until many) {
        val turn = 360.0 * (i + shift) / many; val t = Math.toRadians(turn); val out = from + sin(a) * long / 2
        egg(sin(t) * out, y + cos(a) * long / 2, cos(t) * out, wide / 2, long / 2, thin, turn = turn, lean = open)
    }
}

/** The outline of a star with [points] points, or of a flower. */
internal fun star(points: Int, far: Double, near: Double, from: Double = PI / 2) = DoubleArray(points * 4) { i ->
    val k = i / 2; val r = if (k % 2 == 0) far else near; val a = from + PI * k / points; if (i % 2 == 0) cos(a) * r else sin(a) * r
}

internal fun heart(size: Double) = DoubleArray(80) { i ->
    val t = 2 * PI * (i / 2) / 40; if (i % 2 == 0) size * 16 * sin(t) * sin(t) * sin(t) / 16 else size * (13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t)) / 16
}

internal val NATURE: List<Thing> = listOf(
    Thing("tree", "oak", "oak tree", "bonsai", "apple tree") {
        paint(BARK); melt(0.12)
        limb(0.0, 0.0, 0.0, 0.24, 0.0, 0.5, 0.0, 0.17, 0.03, 1.1, 0.0, 0.14)
        for (i in 0..4) { val a = i * 1.257; limb(0.0, 0.10, 0.0, 0.14, cos(a) * 0.42, 0.0, sin(a) * 0.42, 0.05); limb(0.03, 0.95, 0.0, 0.10, cos(a + 0.5) * 0.6, 1.55, sin(a + 0.5) * 0.6, 0.05) }
        melt(0.05); val luck = Random(3)
        around(42) { i, x, y, z -> paint(listOf(0x3F7F33, 0x4C8F3A, 0x5FA545, 0x6FB34C)[i % 4]); ball(x * 0.82, 1.95 + y * 0.60, z * 0.82, 0.27 + luck.nextDouble() * 0.10) }
    },
    Thing("palm tree", "palm", "coconut tree") {
        paint(0x9A7448); melt(0.02); tail(0.0, 0.0, 0.0, 0.17, 0.10, 0.7, 0.0, 0.12, 0.30, 1.4, 0.0, 0.10, 0.62, 2.1, 0.0, 0.09)
        paint(0x7E5C36); for (i in 1..13) { val k = i / 14.0; ring(0.62 * k * k * 0.95 + 0.03, 2.05 * k, 0.0, 0.115 - 0.02 * k, 0.03, roll = -14.0 * k) }
        for (i in 0 until 9) {
            val a = i * 0.698; val c = cos(a); val s = sin(a); val up = 0.30 + 0.14 * (i % 3); paint(if (i % 2 == 0) 0x3F8A35 else 0x57A342); melt(0.02)
            fun at(r: Double, y: Double, w: Double) = doubleArrayOf(0.62 + c * r, 2.12 + y, s * r, w)
            tail(*at(0.02, 0.0, 0.05), *at(0.42, up, 0.04), *at(0.86, up * 0.6, 0.035), *at(1.18, up - 0.75, 0.012))
            for (k in 1..8) { val r = 0.14 * k; val y = up * sin(k / 8.0 * 2.2) - (if (k > 4) (k - 4) * 0.11 else 0.0); for (side in listOf(-1, 1)) limb(0.62 + c * r, 2.12 + y, s * r, 0.028, 0.62 + c * (r + 0.13) - s * side * 0.20, 2.02 + y, s * (r + 0.13) + c * side * 0.20, 0.010) }
        }
        paint(0x6B4526); melt(0.0); for (i in 0..3) ball(0.62 + cos(i * 1.7) * 0.13, 1.99, sin(i * 1.7) * 0.13, 0.10)
    },
    Thing("christmas tree", "fir", "pine", "pine tree", "fir tree") {
        paint(BARK); can(0.0, 0.15, 0.0, 0.14, 0.34)
        melt(0.03)
        for (i in 0..4) { paint(if (i % 2 == 0) 0x1F6B3A else 0x2A7F45); val r = 0.92 - i * 0.165; val y = 0.35 + i * 0.40; turned(0.0, y, 0.0, 0.0, 0.0, r, -0.06, r * 0.72, 0.12, r * 0.30, 0.44, 0.03, 0.62, 0.0, 0.62, round = 0.02) }
        melt(0.0)
        for (i in 0 until 34) { val k = (i + 0.5) / 34; val y = 0.36 + 1.72 * k; val a = i * GOLDEN; val r = 0.90 - 0.80 * k; paint(listOf(0xE23B3B, 0xF2C230, 0x3F8FE0, 0xE86AB0)[i % 4]); ball(cos(a) * r, y, sin(a) * r, 0.062) }
        paint(0xFFD84A); slab(0.0, 2.68, 0.0, 0.10, *star(5, 0.26, 0.11))
        for ((x, z, c) in listOf(Triple(0.62, 0.62, 0xC8323C), Triple(-0.66, 0.50, 0x3F6FC4))) { paint(c); block(x, 0.14, z, 0.34, 0.28, 0.30, turn = 20.0); paint(0xF7E7B0); block(x, 0.14, z, 0.07, 0.29, 0.31, turn = 20.0); block(x, 0.14, z, 0.35, 0.29, 0.06, turn = 20.0) }
    },
    Thing("rose") {
        paint(0x3C7A34); melt(0.02); tail(0.0, -1.5, 0.0, 0.055, 0.06, -0.8, 0.0, 0.05, 0.0, -0.05, 0.0, 0.06)
        both { egg(0.34, -0.72, 0.0, 0.30, 0.02, 0.15, roll = 24.0) }; petals(5, -0.12, 0.10, 0.42, 0.14, 105.0, thin = 0.02)
        for (i in 0..3) limb(0.04, -1.2 + i * 0.25, 0.0, 0.02, 0.13, -1.13 + i * 0.25, 0.02, 0.003)
        melt(0.0)
        paint(0xB3122B); petals(6, 0.0, 0.18, 0.62, 0.66, 48.0, thin = 0.035); paint(0xC61A35); petals(5, 0.04, 0.15, 0.62, 0.58, 30.0, 0.5, thin = 0.035)
        paint(0xD42943); petals(5, 0.06, 0.12, 0.62, 0.46, 15.0, 0.2, thin = 0.035); paint(0xE13A52); petals(4, 0.10, 0.08, 0.60, 0.32, 5.0, 0.6, thin = 0.035); egg(0.0, 0.40, 0.0, 0.09, 0.28, 0.09)
    },
    Thing("tulip") {
        paint(0x3C7A34); melt(0.02); limb(0.0, -1.5, 0.0, 0.06, 0.0, 0.0, 0.0, 0.05); both { tail(0.05, -1.45, 0.0, 0.10, 0.34, -0.9, 0.0, 0.13, 0.42, -0.25, 0.02, 0.02) }
        melt(0.0); paint(0xE8457A); petals(3, -0.02, 0.17, 0.95, 0.55, 10.0, thin = 0.10); paint(0xF06B98); petals(3, -0.02, 0.15, 0.92, 0.55, 8.0, 0.5, thin = 0.10)
        paint(0xF2C230); for (i in 0..5) limb(cos(i * 1.05) * 0.07, 0.3, sin(i * 1.05) * 0.07, 0.02, cos(i * 1.05) * 0.10, 0.78, sin(i * 1.05) * 0.10, 0.035)
    },
    Thing("sunflower", "flower", "daisy", turn = 24.0) {
        paint(0x3C7A34); melt(0.02); tail(0.0, -1.9, -0.1, 0.075, 0.0, -1.1, -0.16, 0.065, 0.0, -0.1, -0.12, 0.06); both { egg(0.36, -1.15, -0.10, 0.34, 0.03, 0.20, roll = 26.0) }
        melt(0.0)
        for (ring in 0..1) for (i in 0 until 17) { paint(if (ring == 0) 0xF5B31E else 0xFFD03A); val a = 2 * PI * (i + ring * 0.5) / 17; egg(cos(a) * 0.68, sin(a) * 0.68, ring * 0.05 - 0.02, 0.115, 0.34, 0.03, roll = Math.toDegrees(a) - 90) }
        paint(0x5A3518); egg(0.0, 0.0, 0.03, 0.46, 0.46, 0.13)
        for (i in 0 until 90) { paint(if (i < 34) 0x8A5A24 else 0x3A2010); val r = 0.045 * sqrt(i + 0.5); val a = i * GOLDEN; ball(cos(a) * r, sin(a) * r, 0.03 + 0.13 * sqrt(1 - (r / 0.46) * (r / 0.46)), 0.032) }
    },
    Thing("lotus", "water lily", "lily") {
        paint(0x3E7F4A); egg(0.0, -0.28, 0.0, 1.25, 0.035, 1.25)
        melt(0.0); paint(0xF09BBE); petals(9, -0.24, 0.25, 0.95, 0.44, 66.0); paint(0xF6B7D0); petals(9, -0.20, 0.20, 0.92, 0.42, 45.0, 0.5); paint(0xFAD0E0); petals(7, -0.18, 0.15, 0.85, 0.38, 26.0); paint(0xFDE6EF); petals(5, -0.15, 0.10, 0.74, 0.32, 10.0, 0.5)
        paint(0xF2C230); egg(0.0, 0.05, 0.0, 0.13, 0.16, 0.13)
    },
    Thing("mushroom", "toadstool") {
        paint(0xF1E7D2); melt(0.05); turned(0.0, 0.0, 0.0, 0.0, 0.0, 0.32, 0.0, 0.34, 0.12, 0.22, 0.45, 0.20, 0.95, 0.0, 0.95, soft = true, round = 0.03); melt(0.02); turned(0.0, 0.74, 0.0, 0.0, 0.0, 0.34, -0.05, 0.36, 0.02, 0.20, 0.09, 0.0, 0.09)
        paint(0xD62F2B); melt(0.0); turned(0.0, 0.92, 0.0, 0.0, 0.0, 0.88, -0.05, 0.92, 0.06, 0.80, 0.34, 0.52, 0.58, 0.20, 0.70, 0.0, 0.72, soft = true, round = 0.03)
        paint(0xEADBC0); turned(0.0, 0.87, 0.0, 0.0, 0.0, 0.84, -0.01, 0.84, 0.03, 0.0, 0.03)
        paint(0xFFF8EC); for (i in 0 until 17) { val k = sqrt((i + 0.6) / 17); val a = i * GOLDEN; val r = 0.88 * k; ball(cos(a) * r, 0.95 + 0.68 * sqrt(1 - k * k * 0.98), sin(a) * r, 0.085 + 0.03 * (i % 3) / 2) }
    },
    Thing("cactus") {
        paint(0x4B8B45); melt(0.05)
        limb(0.0, 0.3, 0.0, 0.30, 0.0, 1.75, 0.0, 0.27); limb(0.2, 0.85, 0.0, 0.14, 0.66, 0.90, 0.0, 0.16, 0.70, 1.45, 0.0, 0.14); limb(-0.2, 1.10, 0.0, 0.13, -0.60, 1.15, 0.0, 0.14, -0.62, 1.58, 0.0, 0.12)
        paint(0xE9E3BE); melt(0.0); for (i in 0 until 90) { val a = (i % 10) * PI / 5; val y = 0.42 + (i / 10) * 0.165; limb(cos(a) * 0.27, y, sin(a) * 0.27, 0.012, cos(a) * 0.37, y + 0.02, sin(a) * 0.37, 0.004) }
        paint(0xF0709A); for (i in 0..5) egg(cos(i * 1.05) * 0.09, 2.08, sin(i * 1.05) * 0.09, 0.06, 0.10, 0.06)
        paint(0xC0683C); turned(0.0, 0.0, 0.0, 0.0, -0.42, 0.40, -0.42, 0.52, 0.16, 0.58, 0.16, 0.58, 0.30, 0.0, 0.30, round = 0.02); paint(0x5B4030); can(0.0, 0.30, 0.0, 0.50, 0.04)
    },
    Thing("leaf", "maple leaf", turn = 20.0) {
        paint(0x5AA03C); melt(0.03); slab(0.0, 0.0, 0.0, 0.05, *DoubleArray(60) { i -> val t = 2 * PI * (i / 2) / 30; val w = 0.62 * sin(t / 2).let { it } ; if (i % 2 == 0) sin(t) * 0.55 * (1 + 0.25 * cos(t)) else -cos(t) * 1.0 + 0 * w }, bend = 0.25)
        paint(0xBFD98A); melt(0.01); limb(0.0, -1.45, -0.02, 0.035, 0.0, -0.95, 0.02, 0.03, 0.0, 0.9, 0.02, 0.01); for (i in 0..5) both { limb(0.0, -0.72 + i * 0.26, 0.025, 0.018, 0.38 - i * 0.035, -0.45 + i * 0.26, 0.06, 0.006) }
    },
    // ---- Food ----
    Thing("apple", "tomato") {
        paint(0xD02A2A); turned(0.0, 0.0, 0.0, 0.0, -0.66, 0.16, -0.78, 0.42, -0.76, 0.70, -0.45, 0.86, 0.0, 0.84, 0.38, 0.62, 0.68, 0.34, 0.74, 0.12, 0.62, 0.0, 0.48, soft = true, round = 0.05)
        paint(0xE8B24A); melt(0.12); egg(0.32, 0.50, 0.42, 0.22, 0.20, 0.10); melt(0.0)
        paint(0x5A3B20); tail(0.0, 0.48, 0.0, 0.04, 0.03, 0.80, 0.0, 0.035, 0.14, 1.05, 0.0, 0.045); paint(LEAF); egg(0.36, 0.98, 0.0, 0.30, 0.03, 0.14, roll = 18.0)
    },
    Thing("banana", turn = 0.0) {
        paint(0xF6D23A); melt(0.03); tail(-0.95, 0.42, 0.0, 0.07, -0.80, 0.10, 0.0, 0.17, -0.35, -0.24, 0.0, 0.25, 0.25, -0.26, 0.0, 0.25, 0.75, 0.05, 0.0, 0.18, 0.98, 0.40, 0.0, 0.075); paint(0x5A4420); melt(0.02); limb(0.98, 0.42, 0.0, 0.07, 1.06, 0.64, 0.0, 0.06); ball(-0.97, 0.47, 0.0, 0.06)
    },
    Thing("pineapple") {
        paint(0xD99A2B); egg(0.0, 0.0, 0.0, 0.60, 0.85, 0.60); melt(0.0)
        around(110) { i, x, y, z -> paint(if (i % 2 == 0) 0xE8AE3C else 0xC98524); limb(x * 0.57, y * 0.82, z * 0.57, 0.085, x * 0.68, y * 0.90 + 0.04, z * 0.68, 0.02) }
        for (ring in 0..3) for (i in 0..6) { paint(if (ring % 2 == 0) 0x3E8A3A else 0x5BA64B); val a = (i + ring * 0.5) * 0.898; val o = 0.46 - ring * 0.12; limb(cos(a) * 0.10, 0.80, sin(a) * 0.10, 0.075, cos(a) * o * 0.8, 1.10 + ring * 0.13, sin(a) * o * 0.8, 0.055, cos(a) * o * 1.35, 1.32 + ring * 0.22, sin(a) * o * 1.35, 0.008) }
    },
    Thing("strawberry") {
        paint(0xDE2438); turned(0.0, 0.0, 0.0, 0.0, -0.95, 0.12, -0.92, 0.42, -0.52, 0.66, 0.05, 0.66, 0.40, 0.44, 0.60, 0.0, 0.62, soft = true, round = 0.05); melt(0.0)
        paint(0xF9DC7A); for (i in 0 until 80) { val k = (i + 0.5) / 80; val y = 0.48 - 1.32 * k; val r = if (y > 0.05) 0.72 - 0.25 * (y - 0.05) else 0.72 * sqrt(((y + 1.0) / 1.05).coerceAtLeast(0.0)) * 0.97; val a = i * GOLDEN; egg(cos(a) * r, y, sin(a) * r, 0.026, 0.045, 0.026) }
        paint(0x3F8E3A); petals(8, 0.62, 0.02, 0.55, 0.20, 100.0); limb(0.0, 0.62, 0.0, 0.05, 0.05, 0.98, 0.0, 0.035)
    },
    Thing("carrot") {
        paint(0xEE7C22); melt(0.0); limb(0.0, 0.45, 0.0, 0.33, 0.0, -1.35, 0.0, 0.03); paint(0xC95F12); for (i in 0..8) ring(0.0, 0.40 - i * 0.18, 0.0, 0.325 - i * 0.030, 0.012)
        for (i in 0..6) { paint(if (i % 2 == 0) 0x3E8A3A else 0x5BA64B); val a = i * 0.898; tail(cos(a) * 0.05, 0.72, sin(a) * 0.05, 0.045, cos(a) * 0.16, 1.15, sin(a) * 0.16, 0.05, cos(a) * 0.44, 1.52, sin(a) * 0.44, 0.02) }
    },
    Thing("pizza", "slice of pizza", "pizza slice", turn = 20.0) {
        paint(0xE7B765); melt(0.0); slab(0.0, 0.0, 0.0, 0.12, 0.0, -1.15, 0.78, 0.72, 0.42, 0.86, 0.0, 0.91, -0.42, 0.86, -0.78, 0.72, lean = -58.0); paint(0xF6CB4C); melt(0.02); slab(0.0, 0.05, 0.02, 0.12, 0.0, -1.05, 0.68, 0.62, 0.38, 0.74, 0.0, 0.78, -0.38, 0.74, -0.68, 0.62, lean = -58.0)
        paint(0xC98B3A); limb(-0.78, 0.38, -0.62, 0.12, -0.40, 0.46, -0.74, 0.13, 0.0, 0.49, -0.78, 0.13, 0.40, 0.46, -0.74, 0.13, 0.78, 0.38, -0.62, 0.12)
        melt(0.0); paint(0xB8321E); for ((x, y) in listOf(-0.30 to 0.36, 0.30 to 0.30, 0.02 to -0.12, 0.02 to -0.66)) can(x, 0.115 + y * 0.53, -y * 0.85 + 0.05, 0.17, 0.06, lean = 32.0)
        paint(0x3F7F33); for ((x, y) in listOf(0.0 to 0.42, -0.22 to 0.02, 0.24 to -0.08, -0.04 to -0.40)) egg(x, 0.12 + y * 0.53, -y * 0.85 + 0.05, 0.10, 0.025, 0.05, turn = x * 300, lean = 32.0)
    },
    Thing("ice cream", "ice cream cone") {
        paint(0xD9A25A); limb(0.0, 0.0, 0.0, 0.42, 0.0, -1.35, 0.0, 0.05); paint(0xB37A35); melt(0.0); for (i in 0 until 10) for (s in listOf(-1, 1)) { val a = i * PI / 5; limb(cos(a) * 0.43, 0.0, sin(a) * 0.43, 0.018, cos(a + s * 1.2) * 0.07, -1.30, sin(a + s * 1.2) * 0.07, 0.014) }
        melt(0.03); paint(0xF5A8C0); ball(0.0, 0.30, 0.0, 0.52); for (i in 0..8) ball(cos(i * 0.698) * 0.40, 0.06, sin(i * 0.698) * 0.40, 0.13); paint(0xF7EFDC); ball(0.0, 0.88, 0.0, 0.42); for (i in 0..6) ball(cos(i * 0.898) * 0.32, 0.68, sin(i * 0.898) * 0.32, 0.11)
        melt(0.0); paint(0xD0202E); ball(0.05, 1.34, 0.0, 0.13); paint(0x3E7A34); tail(0.05, 1.44, 0.0, 0.018, 0.10, 1.62, 0.0, 0.016, 0.24, 1.72, 0.0, 0.018)
        for (i in 0 until 26) { paint(listOf(0xE23B3B, 0x3F8FE0, 0xF2C230, 0x4CB56A)[i % 4]); val y = 0.25 + 0.75 * (i + 0.5) / 26; val r = 0.42 * sqrt(1 - y * y); val a = i * GOLDEN; egg(cos(a) * r, 0.88 + y * 0.42, sin(a) * r, 0.05, 0.018, 0.018, turn = i * 50.0) }
    },
    Thing("cake", "birthday cake", "cupcake") {
        paint(0xF7E3CF); can(0.0, 0.0, 0.0, 0.95, 0.62, round = 0.06); paint(0xF29BB4); can(0.0, 0.58, 0.0, 0.62, 0.56, round = 0.06)
        melt(0.05); paint(0xFFFFFF); for (i in 0 until 22) { val a = 2 * PI * i / 22; ball(cos(a) * 0.93, 0.30, sin(a) * 0.93, 0.09); if (i < 15) { val b = 2 * PI * i / 15; ball(cos(b) * 0.60, 0.85, sin(b) * 0.60, 0.08) }; ball(cos(a) * 0.96, -0.30, sin(a) * 0.96, 0.08) }
        melt(0.0); paint(0xD0202E); for (i in 0 until 7) { val a = 2 * PI * i / 7 + 0.2; ball(cos(a) * 0.79, 0.40, sin(a) * 0.79, 0.09) }
        for (i in 0 until 5) { val a = 2 * PI * i / 5; paint(if (i % 2 == 0) 0x58A7E8 else 0xF2C230); limb(cos(a) * 0.34, 0.85, sin(a) * 0.34, 0.035, cos(a) * 0.34, 1.20, sin(a) * 0.34, 0.035); paint(0xFFB02E); limb(cos(a) * 0.34, 1.28, sin(a) * 0.34, 0.045, cos(a) * 0.34, 1.42, sin(a) * 0.34, 0.006) }
    },
    Thing("burger", "hamburger", "cheeseburger") {
        paint(0xD6924A); turned(0.0, 0.18, 0.0, 0.0, 0.0, 0.88, 0.0, 0.92, 0.12, 0.78, 0.36, 0.45, 0.54, 0.0, 0.60, round = 0.05); turned(0.0, -0.52, 0.0, 0.0, -0.16, 0.80, -0.14, 0.90, 0.02, 0.88, 0.12, 0.0, 0.12, round = 0.04)
        melt(0.0); paint(0x5B3420); can(0.0, -0.24, 0.0, 0.93, 0.24, round = 0.09); paint(0xF8C530); slab(0.0, -0.08, 0.0, 0.05, -0.80, -0.80, 0.80, -0.80, 0.80, 0.80, -0.80, 0.80, lean = 90.0, turn = 20.0)
        paint(0xD3352E); can(0.0, 0.0, 0.0, 0.86, 0.10, round = 0.03); paint(0x6DB445); melt(0.03); for (i in 0 until 26) { val a = 2 * PI * i / 26; ball(cos(a) * 0.90, 0.09 + 0.035 * (i % 2), sin(a) * 0.90, 0.10) }
        melt(0.0); paint(0xFBEFD0); for (i in 0 until 34) { val k = sqrt((i + 0.5) / 34) * 0.80; val a = i * GOLDEN; egg(cos(a) * k, 0.22 + 0.62 * sqrt(1 - k * k * 0.95), sin(a) * k, 0.045, 0.022, 0.026, turn = i * 70.0) }
    },
    Thing("doughnut", "donut") {
        paint(0xD9A25A); ring(0.0, 0.0, 0.0, 0.62, 0.34, lean = 22.0); paint(0xF08AB0); ring(0.0, 0.055, 0.02, 0.62, 0.325, lean = 22.0)
        melt(0.0); val luck = Random(5); for (i in 0 until 60) { paint(listOf(0xFFFFFF, 0x58A7E8, 0xF2C230, 0x6DC46A)[i % 4]); val a = i * GOLDEN; val b = (luck.nextDouble() - 0.5) * 2.0; val r = 0.62 + sin(b) * 0.33; val x = cos(a) * r; val z = sin(a) * r; val y = 0.055 + cos(b) * 0.33; val l = 0.384; egg(x, y * cos(l) - z * sin(l), y * sin(l) + z * cos(l) + 0.02, 0.055, 0.022, 0.022, turn = i * 77.0, lean = 22.0) }
    },
    // ---- The sky ----
    Thing("sun", turn = 0.0) {
        paint(0xFFC42E); ball(0.0, 0.0, 0.0, 0.58); melt(0.0); paint(0xFF9A1E); for (i in 0 until 16) { val a = i * PI / 8; val far = if (i % 2 == 0) 1.22 else 0.96; limb(cos(a) * 0.70, sin(a) * 0.70, 0.0, 0.10, cos(a) * far, sin(a) * far, 0.0, 0.012) }
    },
    Thing("moon", "full moon") {
        paint(0xDAD3BE); ball(0.0, 0.0, 0.0, 1.0); melt(0.10); paint(0xA9A392)
        stain { egg(-0.35, 0.45, 0.80, 0.36, 0.30, 0.3); egg(0.20, 0.30, 0.92, 0.28, 0.24, 0.3); egg(-0.45, -0.05, 0.86, 0.26, 0.34, 0.3); egg(0.50, 0.55, 0.62, 0.2, 0.2, 0.3) }
        melt(0.0); cut { paint(0xC4BDA8); around(34) { i, x, y, z -> val r = 0.07 + 0.09 * ((i * 7) % 10) / 10; val out = 0.985 + r * 0.55; ball(x * out, y * out, z * out, r) } }
    },
    Thing("crescent", "crescent moon", "half moon", turn = 0.0) { paint(0xF3E3A8); ball(0.0, 0.0, 0.0, 1.0); cut { limb(0.50, 0.12, 2.0, 0.86, 0.50, 0.12, -2.0, 0.86) } },
    Thing("star", turn = 24.0) { paint(0xFFD23C); slab(0.0, 0.0, 0.0, 0.10, *star(5, 1.0, 0.42)); melt(0.10); val points = star(5, 0.95, 0.40); for (i in 0 until 10) limb(0.0, 0.0, 0.0, 0.26, points[i * 2], points[i * 2 + 1], 0.0, 0.04) },
    Thing("earth", "globe", "world", "planet earth", "planet") {
        paint(0x2F6FB8); ball(0.0, 0.0, 0.0, 1.0); melt(0.02)
        // Where the land is, roughly: degrees east and north, and how large.
        stain {
            for ((east, north, size) in LAND) { val a = Math.toRadians(east); val b = Math.toRadians(north); paint(if (north in 12.0..34.0 && east in -20.0..60.0 || north < -20 && east > 110 && east < 150) 0xC9AE6E else if (north > 58) 0x9CB29A else 0x4F9A4A); ball(sin(a) * cos(b), sin(b), cos(a) * cos(b), size * 0.0165) }
            paint(0xF2F6F8); egg(0.0, -1.0, 0.0, 0.42, 0.10, 0.42); egg(0.0, 1.0, 0.0, 0.30, 0.06, 0.30); ball(sin(-0.73) * 0.31, 0.95, cos(-0.73) * 0.31, 0.17)
        }
    },
    Thing("saturn", "jupiter", "ringed planet") {
        paint(0xE2BE84); ball(0.0, 0.0, 0.0, 0.60); melt(0.03); for ((y, c) in listOf(0.32 to 0xC99A5B, 0.10 to 0xF0D6A6, -0.14 to 0xC99A5B, -0.36 to 0xD9B070)) { paint(c); ring(0.0, y, 0.0, sqrt(0.36 - y * y) - 0.035, 0.05, lean = 0.0) }
        melt(0.0); paint(0xD9C39A); turned(0.0, 0.0, 0.0, 0.82, -0.008, 1.06, -0.008, 1.06, 0.008, 0.82, 0.008, lean = 24.0, roll = 14.0); paint(0xB59A6E); turned(0.0, 0.0, 0.0, 1.11, -0.008, 1.36, -0.008, 1.36, 0.008, 1.11, 0.008, lean = 24.0, roll = 14.0)
    },
    Thing("cloud", "rain cloud", turn = 12.0) { paint(0xF1F5FA); melt(0.10); for ((x, y, r) in listOf(Triple(-0.78, -0.08, 0.32), Triple(-0.35, 0.16, 0.46), Triple(0.18, 0.28, 0.52), Triple(0.66, 0.06, 0.40), Triple(1.0, -0.12, 0.26), Triple(0.1, -0.12, 0.40), Triple(-0.4, -0.14, 0.34), Triple(0.55, -0.16, 0.32))) egg(x, y, 0.0, r, r, r * 0.85) },
    Thing("lightning", "lightning bolt", "thunderbolt", "bolt", turn = 24.0) { paint(0xFFD02E); slab(0.0, 0.0, 0.0, 0.26, 0.20, 1.10, -0.50, -0.05, -0.08, -0.05, -0.24, -1.10, 0.52, 0.18, 0.10, 0.18, 0.52, 1.10) },
    Thing("snowman") {
        paint(0xF3F7FB); melt(0.05); egg(0.0, 0.55, 0.0, 0.68, 0.60, 0.68); ball(0.0, 1.38, 0.0, 0.48); ball(0.0, 2.02, 0.0, 0.35)
        melt(0.0); paint(0x1C1A1D); both { ball(0.12, 2.11, 0.31, 0.045) }; for (i in -2..2) ball(i * 0.07, 1.90 + i * i * 0.013, 0.335, 0.025); for (y in listOf(1.20, 1.42, 1.62)) ball(0.0, y, 0.455, 0.05); paint(0xEE7C22); limb(0.0, 2.02, 0.33, 0.055, 0.02, 1.99, 0.68, 0.008)
        paint(0x5A3B20); both { limb(0.40, 1.48, 0.0, 0.035, 0.98, 1.86, 0.10, 0.025); limb(0.80, 1.74, 0.07, 0.022, 1.00, 1.66, 0.12, 0.012); limb(0.86, 1.78, 0.08, 0.02, 0.92, 2.0, 0.10, 0.012) }
        paint(0xC8323C); ring(0.0, 1.74, 0.0, 0.34, 0.085); limb(0.16, 1.70, 0.32, 0.08, 0.24, 1.30, 0.44, 0.09); paint(0x24232A); can(0.0, 2.32, 0.0, 0.46, 0.05, roll = 5.0); can(-0.02, 2.55, 0.0, 0.29, 0.44, roll = 5.0); paint(0xC8323C); can(-0.01, 2.39, 0.0, 0.30, 0.09, roll = 5.0)
    },
    Thing("snowflake", turn = 20.0) { paint(0xCFE8FA); melt(0.01); for (i in 0 until 6) { val a = i * PI / 3 + PI / 2; val c = cos(a); val s = sin(a); limb(0.0, 0.0, 0.0, 0.06, c, s, 0.0, 0.04); for ((r, l) in listOf(0.36 to 0.24, 0.62 to 0.30, 0.84 to 0.16)) for (side in listOf(-1, 1)) { val b = a + side * PI / 3; limb(c * r, s * r, 0.0, 0.038, c * r + cos(b) * l, s * r + sin(b) * l, 0.0, 0.028) } }; slab(0.0, 0.0, 0.0, 0.08, *star(6, 0.22, 0.19)) },
    Thing("fire", "flame", "campfire", "bonfire") {
        paint(0x6B4526); for (i in 0..4) { val a = i * 1.257; limb(cos(a) * 0.72, 0.08, sin(a) * 0.72, 0.09, -cos(a) * 0.18, 0.30, -sin(a) * 0.18, 0.08) }
        melt(0.10); paint(0xE8431E); for (i in 0..5) { val a = i * 1.047; val h = 1.15 + 0.35 * (i % 2); tail(cos(a) * 0.26, 0.25, sin(a) * 0.26, 0.22, cos(a) * 0.40, 0.62, sin(a) * 0.40, 0.20, cos(a) * 0.24, h * 0.8, sin(a) * 0.24, 0.11, cos(a + 0.5) * 0.34, h, sin(a + 0.5) * 0.34, 0.01) }
        paint(0xF98A22); tail(0.0, 0.3, 0.0, 0.36, 0.06, 0.8, 0.0, 0.34, -0.04, 1.35, 0.0, 0.17, 0.10, 1.90, 0.0, 0.012); paint(0xFFD23C); for (i in 0..4) { val a = i * 1.257 + 0.5; tail(cos(a) * 0.32, 0.22, sin(a) * 0.32, 0.12, cos(a) * 0.40, 0.45, sin(a) * 0.40, 0.09, cos(a) * 0.36, 0.72, sin(a) * 0.36, 0.01) }
    },
    Thing("volcano", "mountain") {
        paint(0x6B5548); turned(0.0, 0.0, 0.0, 0.0, 0.0, 1.35, 0.0, 0.95, 0.22, 0.62, 0.62, 0.36, 1.10, 0.28, 1.10, 0.20, 0.92, 0.0, 0.92, round = 0.03); melt(0.12); for (i in 0..8) { val a = i * 0.698; limb(cos(a) * 1.30, 0.0, sin(a) * 1.30, 0.13, cos(a + 0.15) * 0.55, 0.70, sin(a + 0.15) * 0.55, 0.06) }
        melt(0.03); paint(0xF25A1C); for (i in 0..4) { val a = i * 1.257 + 0.4; tail(cos(a) * 0.28, 1.10, sin(a) * 0.28, 0.085, cos(a) * 0.48, 0.86, sin(a) * 0.48, 0.08, cos(a + 0.12) * 0.70, 0.55, sin(a + 0.12) * 0.70, 0.075, cos(a) * 0.98 , 0.22, sin(a) * 0.98, 0.07) }; can(0.0, 1.0, 0.0, 0.25, 0.08)
        paint(0xFFB02E); for (i in 0..6) { val a = i * 0.898; tail(0.0, 1.0, 0.0, 0.10, cos(a) * 0.14, 1.45, sin(a) * 0.14, 0.05, cos(a) * 0.42, 1.60, sin(a) * 0.42, 0.045, cos(a) * 0.58, 1.38, sin(a) * 0.58, 0.05) }; paint(0x8D8784); melt(0.10); for ((x, y, r) in listOf(Triple(0.0, 1.85, 0.24), Triple(0.18, 2.12, 0.28), Triple(-0.14, 2.26, 0.26), Triple(0.08, 2.48, 0.28))) ball(x, y, 0.0, r)
    },
    Thing("heart", "love heart", turn = 22.0) { paint(0xE0263C); slab(0.0, 0.05, 0.0, 0.16, *heart(0.86)); melt(0.18); both { egg(0.43, 0.32, 0.0, 0.44, 0.40, 0.34, roll = 30.0); limb(0.36, 0.18, 0.0, 0.34, 0.0, -0.78, 0.0, 0.05) } },
    // ---- People and spirits ----
    Thing("person", "human", "man", "woman", "statue", "human body", "body") {
        paint(0xE0AC86); melt(0.06); egg(0.0, 2.62, 0.02, 0.21, 0.27, 0.23); limb(0.0, 2.2, 0.0, 0.10, 0.0, 2.45, 0.0, 0.10); both { limb(0.80, 1.18, 0.10, 0.05, 0.82, 1.06, 0.13, 0.055, 0.80, 0.94, 0.16, 0.03) }
        melt(0.08); paint(0x3F6FC4); limb(0.0, 1.35, 0.0, 0.24, 0.0, 1.9, 0.0, 0.29); both { limb(0.22, 2.08, 0.0, 0.14, 0.45, 2.02, 0.0, 0.12, 0.66, 1.62, 0.0, 0.10, 0.79, 1.26, 0.09, 0.075) }
        paint(0x2B3444); melt(0.05); both { limb(0.13, 1.22, 0.0, 0.18, 0.17, 0.68, 0.03, 0.125, 0.19, 0.16, -0.02, 0.09) }; paint(0x1E1A1A); both { limb(0.19, 0.07, -0.05, 0.08, 0.21, 0.06, 0.20, 0.07) }
        paint(0x3B2418); melt(0.02); egg(0.0, 2.74, -0.04, 0.225, 0.20, 0.23); melt(0.0); both { ball(0.075, 2.63, 0.22, 0.025) }; paint(0xB9605A); egg(0.0, 2.50, 0.215, 0.05, 0.014, 0.02)
    },
    Thing("skull", "skeleton head") {
        paint(0xEDE5D0); melt(0.10); egg(0.0, 0.35, -0.10, 0.68, 0.66, 0.78); egg(0.0, -0.10, 0.32, 0.46, 0.40, 0.36); melt(0.05); both { egg(0.44, -0.08, 0.34, 0.16, 0.10, 0.20) }; block(0.0, -0.62, 0.36, 0.62, 0.26, 0.46, round = 0.12)
        both { limb(0.52, -0.05, 0.0, 0.07, 0.42, -0.55, 0.12, 0.08, 0.26, -0.70, 0.44, 0.08) }
        cut { melt(0.0); paint(0x1D1512); both { egg(0.25, 0.10, 0.62, 0.19, 0.18, 0.30) }; both { egg(0.055, -0.20, 0.68, 0.055, 0.13, 0.20, roll = 14.0) } }
        melt(0.0); paint(0xF7F1E0); for (i in -3..3) { block(i * 0.088, -0.42, 0.60 - i * i * 0.012, 0.076, 0.14, 0.07, round = 0.02); block(i * 0.084, -0.58, 0.58 - i * i * 0.012, 0.072, 0.13, 0.07, round = 0.02) }
    },
    Thing("ghost", "spirit") {
        paint(0xEAF0FA); melt(0.06); turned(0.0, 0.0, 0.0, 0.0, -0.6, 0.70, -0.72, 0.62, 0.0, 0.56, 0.50, 0.40, 0.84, 0.18, 0.98, 0.0, 1.0, soft = true, round = 0.03); for (i in 0 until 9) { val a = i * 0.698; limb(cos(a) * 0.58, -0.5, sin(a) * 0.58, 0.18, cos(a) * 0.68, -0.90, sin(a) * 0.68, 0.10) }; both { limb(0.50, 0.25, 0.10, 0.15, 0.86, 0.38, 0.30, 0.11) }
        melt(0.0); paint(0x1D1B26); both { egg(0.19, 0.55, 0.50, 0.09, 0.14, 0.06) }; egg(0.0, 0.24, 0.56, 0.10, 0.13, 0.06)
    },
    Thing("alien", "extraterrestrial") {
        paint(0x7CC46A); melt(0.08); egg(0.0, 1.70, 0.02, 0.50, 0.46, 0.44); egg(0.0, 1.34, 0.10, 0.27, 0.34, 0.27); limb(0.0, 0.55, 0.0, 0.17, 0.0, 1.15, 0.0, 0.12); egg(0.0, 0.62, 0.02, 0.26, 0.34, 0.20)
        both { limb(0.18, 0.86, 0.0, 0.07, 0.50, 0.62, 0.10, 0.05, 0.60, 0.36, 0.32, 0.05); for (a in -1..1) limb(0.60, 0.36, 0.32, 0.04, 0.62 + a * 0.07, 0.28, 0.48, 0.022); limb(0.13, 0.42, 0.0, 0.10, 0.18, 0.08, 0.02, 0.06, 0.20, 0.04, 0.20, 0.055); limb(0.18, 2.10, 0.0, 0.03, 0.28, 2.42, 0.04, 0.02); ball(0.28, 2.44, 0.04, 0.06) }
        melt(0.0); paint(0x14131A); both { egg(0.21, 1.60, 0.36, 0.17, 0.115, 0.10, roll = 28.0, turn = 16.0) }; paint(0xFFFFFF); both { ball(0.25, 1.67, 0.445, 0.028) }; paint(0x3E7A34); egg(0.0, 1.16, 0.345, 0.07, 0.014, 0.02)
    },
    Thing("hand", turn = 14.0) {
        paint(0xE0AC86); melt(0.10); block(0.0, 0.0, 0.0, 0.72, 0.74, 0.24, round = 0.11); limb(0.0, -0.95, 0.0, 0.22, 0.0, -0.4, 0.0, 0.24); melt(0.05)
        for ((x, l, o) in listOf(Triple(-0.28, 0.62, -0.07), Triple(-0.095, 0.76, -0.02), Triple(0.095, 0.70, 0.03), Triple(0.28, 0.52, 0.10))) limb(x, 0.30, 0.0, 0.105, x + o * 0.6, 0.38 + l * 0.55, 0.02, 0.095, x + o, 0.36 + l, 0.05, 0.075); limb(-0.26, -0.18, 0.03, 0.13, -0.56, 0.08, 0.08, 0.11, -0.70, 0.36, 0.12, 0.08)
        paint(0xF3CDB6); melt(0.01); for ((x, l) in listOf(-0.35 to 0.62, -0.115 to 0.76, 0.125 to 0.70, 0.38 to 0.52)) egg(x, 0.39 + l, -0.02, 0.05, 0.07, 0.03)
    },
    Thing("eye", "eyeball", turn = -22.0) {
        paint(0xF5F1EA); ball(0.0, 0.0, 0.0, 1.0); melt(0.05); egg(0.0, 0.0, 0.80, 0.42, 0.42, 0.30)
        melt(0.01)
        stain {
            paint(0xD8574F); for (i in 0..11) { val a = i * 0.524 + 0.2; tail(cos(a) * 0.95, sin(a) * 0.95, -0.35, 0.03, cos(a + 0.10) * 0.985, sin(a + 0.10) * 0.985, 0.05, 0.022, cos(a) * 0.86, sin(a) * 0.86, 0.50, 0.010) }
            fun disc(r: Double) = limb(0.0, 0.0, 0.5, r, 0.0, 0.0, 1.5, r)
            paint(0x1E2A3A); disc(0.47); paint(0x3F8FC4); disc(0.42); paint(0x8FD4F0); for (i in 0 until 26) { val a = 2 * PI * i / 26; limb(cos(a) * 0.20, sin(a) * 0.20, 1.02, 0.022, cos(a) * 0.38, sin(a) * 0.38, 0.93, 0.012) }; paint(0x08080C); disc(0.19)
            paint(0xFFFFFF); ball(-0.17, 0.18, 1.04, 0.085)
        }
    },
    Thing("brain") {
        val luck = Random(11); melt(0.03); both { around(70) { i, x, y, z -> paint(if (i % 2 == 0) 0xE8A0A0 else 0xDD8E90); val cx = 0.34 + x * 0.30; val cy = 0.12 + y * 0.50; val cz = z * 0.78; val a = luck.nextDouble() * 6.28; limb(cx, cy, cz, 0.105, cx + 0.05 * cos(a), cy + sin(a) * 0.13, cz + cos(a) * 0.15, 0.10) } }
        melt(0.05); paint(0xC97478); both { egg(0.24, -0.46, -0.48, 0.30, 0.20, 0.26) }; for (i in 0..4) both { ring(0.24, -0.56 + i * 0.05, -0.48, 0.27 - (i - 2) * (i - 2) * 0.02, 0.018) }; limb(0.0, -0.35, -0.25, 0.13, 0.0, -0.95, -0.36, 0.09)
    },
    Thing("angel") {
        paint(0xF4EFE6); melt(0.06); turned(0.0, 0.0, 0.0, 0.0, 0.0, 0.62, 0.0, 0.50, 0.5, 0.26, 1.15, 0.20, 1.55, 0.0, 1.62, soft = true, round = 0.03); both { limb(0.20, 1.48, 0.0, 0.11, 0.42, 1.12, 0.18, 0.12, 0.10, 1.10, 0.42, 0.08) }
        paint(0xE8B894); melt(0.03); egg(0.0, 1.95, 0.03, 0.20, 0.24, 0.21); both { limb(0.06, 1.12, 0.45, 0.05, 0.02, 1.32, 0.48, 0.035) }; paint(0xD9A84A); egg(0.0, 2.04, -0.05, 0.23, 0.20, 0.22); both { limb(0.18, 2.0, -0.06, 0.09, 0.22, 1.66, -0.06, 0.05) }
        melt(0.03); paint(0xFFFFFF); both { for (i in 0..7) limb(0.10, 1.40 - i * 0.03, -0.18, 0.08, 0.66 + 0.02 * i, 1.96 - i * 0.14, -0.30, 0.075, 1.22 - i * 0.07, 2.02 - i * 0.24, -0.36, 0.025) }; melt(0.0); paint(0xFFD23C); ring(0.0, 2.38, 0.0, 0.22, 0.028); paint(0x4A3020); both { ball(0.07, 1.96, 0.225, 0.02) }
    },
)

/** East, north and size in degrees of the parts of the land. */
private val LAND = listOf(
    Triple(-100.0, 45.0, 17.0), Triple(-115.0, 58.0, 14.0), Triple(-85.0, 55.0, 12.0), Triple(-150.0, 64.0, 9.0), Triple(-85.0, 36.0, 10.0), Triple(-103.0, 24.0, 8.0), Triple(-88.0, 15.0, 4.0), Triple(-42.0, 72.0, 13.0),
    Triple(-62.0, -4.0, 14.0), Triple(-50.0, -10.0, 13.0), Triple(-62.0, -22.0, 12.0), Triple(-67.0, -36.0, 8.0), Triple(-71.0, -48.0, 5.0), Triple(-74.0, 5.0, 7.0),
    Triple(5.0, 22.0, 15.0), Triple(25.0, 20.0, 14.0), Triple(-6.0, 14.0, 9.0), Triple(20.0, 2.0, 13.0), Triple(28.0, -12.0, 12.0), Triple(24.0, -26.0, 9.0), Triple(40.0, 6.0, 8.0), Triple(47.0, -19.0, 4.0),
    Triple(-4.0, 40.0, 5.0), Triple(8.0, 48.0, 7.0), Triple(-2.0, 54.0, 3.0), Triple(25.0, 50.0, 10.0), Triple(18.0, 63.0, 6.0), Triple(14.0, 42.0, 3.0), Triple(45.0, 57.0, 13.0), Triple(48.0, 24.0, 10.0), Triple(70.0, 60.0, 15.0), Triple(65.0, 40.0, 12.0),
    Triple(95.0, 62.0, 17.0), Triple(125.0, 64.0, 16.0), Triple(155.0, 64.0, 9.0), Triple(90.0, 42.0, 15.0), Triple(110.0, 36.0, 13.0), Triple(78.0, 22.0, 10.0), Triple(77.0, 12.0, 4.0), Triple(102.0, 20.0, 8.0), Triple(114.0, 0.0, 6.0), Triple(102.0, 0.0, 4.0), Triple(140.0, -5.0, 6.0), Triple(138.0, 37.0, 3.0), Triple(142.0, 43.0, 3.0),
    Triple(122.0, -26.0, 10.0), Triple(134.0, -23.0, 12.0), Triple(145.0, -26.0, 10.0), Triple(146.0, -36.0, 4.0), Triple(172.0, -43.0, 3.0), Triple(81.0, 7.0, 2.0), Triple(122.0, 13.0, 3.0),
)
