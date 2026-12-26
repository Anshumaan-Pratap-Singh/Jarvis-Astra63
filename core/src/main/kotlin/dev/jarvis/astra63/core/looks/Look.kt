package dev.jarvis.astra63.core.looks

import java.util.Locale

/** What of a character can have a colour of its own. */
enum class Part(val word: String) {
    /** Everything that has none of its own, except the eyes, the teeth and the background. */
    All("all"),
    Skin("skin"), Eyes("eyes"), Lips("lips"), Teeth("teeth"), Hair("hair"), Beard("beard"), Moustache("moustache"), Brows("eyebrows"), Crown("crown"), Gems("jewels"),

    /** The dots that float around him. */
    Halo("halo"),

    /** What is behind him, and with it the colours of the app. */
    Room("background"),
}

/** Something that he wears, in its own colours without a [dye]. */
data class Wear(val garment: Garment, val dye: Dye? = null)

/**
 * How a character looks, where it differs from how he always did. Everything about it can be drawn, so whatever he says
 * about it is true.
 *
 * @property face Whose head he has, by the name of a [Face], or nothing when it is his own.
 * @property dots How wide his dots or fibres are, as a share of what they were. The other numbers mean the same.
 * @property shine How bright he is.
 * @property cover How much of what is behind him he hides.
 * @property nose How far his nose stands out. He has to have one, and so for [ears].
 * @property flipped He stands on his head.
 * @property turns His colours never stop moving.
 */
data class Look(
    val dyes: Map<Part, Dye> = emptyMap(), val wears: List<Wear> = emptyList(), val without: Set<Part> = emptySet(),
    val dots: Float = 1f, val shine: Float = 1f, val cover: Float = 1f, val size: Float = 1f, val wide: Float = 1f, val tall: Float = 1f,
    val nose: Float = 1f, val ears: Float = 1f, val flipped: Boolean = false, val turns: Boolean = false, val face: String = "",
) {
    val plain get() = this == Look()

    fun number(of: Size) = when (of) {
        Size.Dots -> dots; Size.Shine -> shine; Size.Cover -> cover; Size.Whole -> size; Size.Wide -> wide; Size.Tall -> tall; Size.Nose -> nose; Size.Ears -> ears
    }

    fun with(of: Size, by: Float): Look {
        val to = by.coerceIn(of.least, of.most).let { if (it in 0.97f..1.03f) 1f else it }
        return when (of) {
            Size.Dots -> copy(dots = to); Size.Shine -> copy(shine = to); Size.Cover -> copy(cover = to); Size.Whole -> copy(size = to); Size.Wide -> copy(wide = to); Size.Tall -> copy(tall = to)
            Size.Nose -> copy(nose = to); Size.Ears -> copy(ears = to)
        }
    }

    fun with(part: Part, dye: Dye?): Look = when {
        dye == null -> copy(dyes = dyes - part)
        // A colour for all of him covers those that single parts had before.
        part == Part.All -> copy(dyes = dyes.filterKeys { it == Part.Room || it == Part.Eyes || it == Part.Teeth } + (part to dye))
        else -> copy(dyes = dyes + (part to dye), without = without - part)
    }

    fun with(wear: Wear) = copy(wears = wears.filterNot { wear.garment.replaces(it.garment) } + wear)

    /** One line for each thing, as [read] reads it, and as a language model is asked to write it. */
    override fun toString() = buildList {
        if (face.isNotEmpty()) add("face: $face")
        for ((part, dye) in dyes) add("${part.word}: $dye")
        for (wear in wears) add("wear: ${wear.garment}${wear.dye?.let { " | $it" }.orEmpty()}")
        for (part in without) add("without: ${part.word}")
        for (of in Size.entries) if (number(of) != 1f) add(String.format(Locale.ROOT, "%s: %.2f", of.word, number(of)))
        if (flipped) add("upside down: yes")
        if (turns) add("moving colours: yes")
    }.joinToString("\n")

    companion object {
        /** Reads what [toString] wrote. What can't be read is left out. */
        fun read(text: String): Look = text.lines().fold(Look()) { look, line ->
            val name = line.substringBefore(':').trim().lowercase()
            val said = line.substringAfter(':', "").trim()
            when (name) {
                "face" -> faceCalled(said)?.let { look.copy(face = it.id) } ?: look
                "wear" -> GARMENTS.find { it.name == said.substringBefore('|').trim() }?.let { look.copy(wears = look.wears + Wear(it, if ('|' in said) Dye.read(said.substringAfter('|')) else null)) } ?: look
                "without" -> Part.entries.find { it.word == said }?.let { look.copy(without = look.without + it) } ?: look
                "upside down" -> look.copy(flipped = said == "yes")
                "moving colours" -> look.copy(turns = said == "yes")
                else -> Size.entries.find { it.word == name }?.let { size -> said.toFloatOrNull()?.takeIf { it.isFinite() }?.let { look.with(size, it) } }
                    ?: Part.entries.find { it.word == name }?.let { part -> Dye.read(said)?.let { look.copy(dyes = look.dyes + (part to it)) } } ?: look
            }
        }
    }
}

/** What can be more or less than it was, from [least] to [most]. */
enum class Size(val word: String, val least: Float, val most: Float) {
    Dots("dots", 0.45f, 2.6f), Shine("brightness", 0.35f, 1.7f), Cover("solid", 0.18f, 1f), Whole("size", 0.45f, 1.25f), Wide("width", 0.55f, 1.6f), Tall("height", 0.6f, 1.35f),
    Nose("nose", 0.4f, 2.6f), Ears("ears", 0.4f, 2.4f),
}

/** What [name] has at all in [look]. */
fun partsOf(name: String, look: Look = Look()): Set<Part> = faceCalled(look.face)?.parts ?: when (name) {
    "Plato" -> Part.entries.toSet() - Part.Crown - Part.Gems
    "Brahma" -> Part.entries.toSet()
    else -> setOf(Part.All, Part.Eyes, Part.Room)
}
