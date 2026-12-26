package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.core.looks.Part
import dev.jarvis.astra63.core.looks.Spot as WornOn

/**
 * What the stage has to know about a carved head to move it. Every head stands the same way: the middle of its eyes at
 * 86 and 90 above the bridge of the nose, and its mouth at -61.
 *
 * @property file Its dots: 20 bytes each, with the number of a [Part] at 6 where [own] is false.
 * @property broad How much farther apart Plato's eyes are than these.
 * @property curl How far the ends of the mouth hang down.
 * @property mouth How much wider Plato's mouth is.
 * @property eyes How far to the front the left and the right eye are, [lip] the same for the lips and [nose] for its tip.
 * @property own It is Plato himself, with everything that floats around him.
 */
internal class Head(
    val file: String, val broad: Float, val curl: Float, val mouth: Float, val eyes: Pair<Float, Float>, val lip: Float, nose: Float, hat: Fit, neck: Fit = Fit(0f, -322f, 212f, 104f), wide: Float = 224f, val own: Boolean = false,
) {
    val body = Body(
        mapOf(
            WornOn.Head to hat, WornOn.Eyes to Fit(2f / broad, 88f, (eyes.first + eyes.second) / 2 + 4, 74f / broad), WornOn.Nose to Fit(0f, 14f, nose, 34f),
            WornOn.Mouth to Fit(-2f / broad, -66f, lip + 6, 46f / broad / mouth), WornOn.Ears to Fit(0f, 30f, 0f, wide), WornOn.Neck to neck,
        ),
        ears = 2.95 * wide / 224 * broad, reach = 400f, skull = Fit(0f, 20f, 0f, 160f, 300f, 180f),
    )

    companion object {
        val PLATO = Head("plato", 1f, 9f, 1f, 200.2f to 191.9f, 226f, 256f, Fit(3f, 226f, -66f, 246f, 246f, 244f), own = true)

        /** By the name of the [dev.jarvis.astra63.core.looks.Face]. */
        val ALL = mapOf(
            "lincoln" to Head("lincoln", 1.016f, 0f, 0.85f, 232f to 224f, 224f, 295f, Fit(-4f, 240f, 56f, 235f, 235f, 256f), Fit(0f, -258f, 200f, 104f), wide = 209f),
            "einstein" to Head("einstein", 1.116f, 0f, 0.8f, 186f to 183f, 220f, 254f, Fit(-2f, 240f, -48f, 254f, 254f, 255f), wide = 236f),
            "washington" to Head("washington", 1.15f, 7f, 0.8f, 193f to 194f, 223f, 267f, Fit(13f, 240f, -2f, 252f, 252f, 249f), wide = 231f),
            "napoleon" to Head("napoleon", 1.188f, 3f, 1f, 210f to 198f, 222f, 269f, Fit(-30f, 240f, -3f, 233f, 233f, 254f), wide = 205f),
            "socrates" to Head("socrates", 0.86f, 12f, 1f, 170f to 191f, 219f, 257f, Fit(14f, 240f, -32f, 233f, 233f, 259f), wide = 219f),
            "aurelius" to Head("aurelius", 0.923f, 11f, 0.9f, 232f to 218f, 220f, 270f, Fit(-25f, 240f, 45f, 287f, 287f, 273f), wide = 236f),
            "beethoven" to Head("beethoven", 1.242f, 3f, 0.8f, 182f to 195f, 225f, 263f, Fit(-8f, 240f, -13f, 263f, 263f, 252f), Fit(0f, -235f, 200f, 104f), wide = 236f),
            "mozart" to Head("mozart", 0.995f, 0f, 0.85f, 229f to 217f, 224f, 271f, Fit(-24f, 240f, 46f, 296f, 296f, 279f), wide = 236f),
            "shakespeare" to Head("shakespeare", 1.019f, -2f, 0.9f, 172f to 160f, 223f, 259f, Fit(0f, 240f, 11f, 207f, 207f, 176f), Fit(0f, -243f, 200f, 104f), wide = 236f),
            "leonardo" to Head("leonardo", 1.096f, 9f, 0.85f, 188f to 206f, 223f, 269f, Fit(28f, 240f, 41f, 272f, 272f, 223f), wide = 236f),
            "franklin" to Head("franklin", 0.98f, 0f, 0.85f, 210f to 194f, 223f, 272f, Fit(-30f, 240f, 11f, 226f, 226f, 235f), wide = 236f),
            "darwin" to Head("darwin", 1.181f, 8f, 0.85f, 168f to 170f, 225f, 240f, Fit(6f, 240f, -21f, 242f, 242f, 220f), wide = 228f),
            "augustus" to Head("augustus", 0.951f, 8.5f, 0.9f, 202f to 197f, 224f, 273f, Fit(-2f, 240f, 12f, 262f, 262f, 240f), wide = 236f),
        )
    }
}
