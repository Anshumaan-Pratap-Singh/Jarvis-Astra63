package dev.jarvis.astra63.core.films

import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.images.pattern
import kotlin.math.roundToInt

/**
 * One place in a film.
 *
 * @property see What it looks like, for the model that makes images.
 * @property say What is told while it is seen, or null.
 * @property seconds How long it is seen. What is told may need longer.
 */
class Shot(val see: String, val say: String?, val seed: Long, val seconds: Float)

/** What a film is made from. */
class Script(val shots: List<Shot>) {
    val told get() = shots.any { it.say != null }

    companion object {
        /**
         * A film without a story: [description] from further and further, or closer and closer.
         *
         * @param seed The first place looks like the image that is made from the same one.
         */
        fun of(description: String, seed: Long, seconds: Int?): Script {
            val all = (seconds ?: USUAL).toFloat()
            val count = (all / LONGEST_SHOT).let { if (it > it.toInt()) it.toInt() + 1 else it.toInt() }.coerceIn(1, VIEWS.size)
            // Two places are seen at once for a moment, which each of them needs more.
            val each = (all + (count - 1) * Film.OVER) / count
            return Script(VIEWS.take(count).mapIndexed { n, view -> Shot(description + view, null, seed + n * NEXT, each) })
        }

        /** The one place that an image shows. */
        fun of(description: String, seed: Long) = Script(listOf(Shot(description, null, seed, ALONE)))

        /** Reads what the language model [wrote], or null when that isn't a story. */
        fun from(wrote: String, seed: Long): Script? {
            val shots = ArrayList<Shot>()
            var say: String? = null
            for (line in wrote.lines()) {
                val (what, text) = part.find(line)?.destructured ?: continue
                val words = text.trim().trim('"', '“', '”', '*', ' ')
                if (words.length < 3) continue
                if (what.equals("tell", true)) say = words.take(LONGEST_SENTENCE) else {
                    val said = say ?: continue
                    // The same noise for all of them keeps the light and the style alike.
                    shots += Shot(words.trimEnd('.').take(LONGEST_VIEW), said, seed + shots.size * NEXT, LEAST)
                    say = null
                }
            }
            // Small models change their mind about the style half-way.
            val style = shots.firstOrNull()?.let { style.find(it.see)?.value }.orEmpty()
            return Script(shots.take(MOST).map { Shot(Companion.style.replace(it.see, "") + style, it.say, it.seed, it.seconds) }).takeIf { it.shots.size >= 2 }
        }

        internal const val MOST = 6
        private const val USUAL = 12
        private const val LONGEST_SHOT = 7.5f
        private const val ALONE = 8f
        private const val LEAST = 5f
        private const val LONGEST_SENTENCE = 240
        private const val LONGEST_VIEW = 300
        private const val NEXT = 1_000_003L
        private val VIEWS = listOf("", ", close-up", ", seen from far away, wide view", ", seen from above", ", from a low angle", ", small detail, close-up", ", from the side", ", from behind")
        private val style = pattern(""",[^,]*\b(?:illustration|photograph|photo|painting|watercolou?r|animation|cartoon|film still|art|style|render)$""")
        private val part = pattern("""^\W*(?:\d+\W+)?\**(tell|show)\**\s*\**[:.\-]\**\s*(.+)$""")
    }
}

private const val SCRIPT = "You write short films. Each part has two lines. “Tell:” is one spoken sentence of the story, at most 20 words. “Show:” says what can be seen then, in at most 25 words, for a painter who knows nothing about the story: say each time what the main character looks like, where it is and what the light is like. Never use names in “Show:”. Write nothing else."

private val fox = """
Tell: High in the mountains lived a little fox who had never seen the sea.
Show: a small red fox with a white scarf sitting on a snowy mountain top, sunrise, storybook illustration
Tell: One morning she followed the river, through forests that grew darker and darker.
Show: a small red fox with a white scarf walking beside a river in a dark pine forest, storybook illustration
Tell: When she was about to give up, she heard a sound like the breathing of a giant.
Show: a small red fox with a white scarf standing on a grassy hill, listening, evening light, storybook illustration
Tell: And there it was, wider than the sky, and she ran into the waves and laughed.
Show: a small red fox with a white scarf running into the waves of the sea at sunset, storybook illustration
""".trim()

private val rome = """
Tell: Rome began as a few huts of shepherds on the hills beside the Tiber.
Show: small straw huts on green hills beside a river, morning mist, cinematic photograph
Tell: Its armies marched further every year, along roads that are still there today.
Show: a long column of Roman soldiers with red cloaks and shields marching on a stone road, cinematic photograph
Tell: At its height, fifty thousand people cheered in the Colosseum.
Show: the inside of the full Colosseum in ancient Rome, huge crowd, bright sunlight, cinematic photograph
Tell: Then the great city fell silent, and grass grew between its columns.
Show: ruins of Roman temples with broken columns and grass, sunset, cinematic photograph
""".trim()

/** Asks for the story of a film about [description]. */
internal fun scriptPrompt(id: Long, description: String, seconds: Int?): Prompt {
    val parts = ((seconds ?: 24) / 6f).roundToInt().coerceIn(2, Script.MOST)
    return Prompt(
        id, SCRIPT,
        listOf(Exchange(-420, "A film in 4 parts about a fox who wants to see the sea", fox), Exchange(-421, "A film in 4 parts about the history of Rome", rome)),
        "A film in $parts parts about $description", aside = true,
    )
}
