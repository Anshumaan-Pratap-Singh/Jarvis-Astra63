package dev.jarvis.astra63.look

import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.chat.ChatEntry
import dev.jarvis.astra63.chat.ChatState
import dev.jarvis.astra63.core.GemmaE2B
import dev.jarvis.astra63.core.Lfm3
import dev.jarvis.astra63.core.LocalModel
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.Qwen3
import dev.jarvis.astra63.core.Source
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.actions.AlertKind
import dev.jarvis.astra63.core.chat.Progress
import dev.jarvis.astra63.core.visual.Paintings
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.Pixels
import dev.jarvis.astra63.core.visual.painting
import dev.jarvis.astra63.core.visual.readPicture
import dev.jarvis.astra63.films.FilmStage
import dev.jarvis.astra63.visual.Cinema
import dev.jarvis.astra63.visual.Keeping
import kotlin.math.hypot

/** Made-up moments for the screenshots. None of this is anybody's real chat. */
internal object Examples {
    /** Half past two on a winter afternoon. */
    val now = java.time.LocalDate.now().atTime(14, 32).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    val ready = ChatState(
        installed = listOf(GemmaE2B, Lfm3, Qwen3), chosen = GemmaE2B, brain = BrainState.Ready(GemmaE2B, "GPU"),
        canHear = true, microphone = true, listening = true, visible = true,
    )

    fun entry(request: String, reply: String, id: Long = 1, model: String? = "Gemma 4 E2B", sources: List<Source> = emptyList(), usable: Boolean = true) =
        ChatEntry(id, request, reply, model, now - 60_000 * (1_000 - id), sources, usable)

    /** An exchange that ended just now. */
    fun ended(request: String, outcome: Outcome, model: String? = null, sources: List<Source> = emptyList()) = ready.copy(
        entries = listOf(entry(request, outcome.text, model = model, sources = sources).copy(atMs = System.currentTimeMillis())), outcome = outcome,
    )

    fun answered(request: String, reply: String, sources: List<Source> = emptyList()) =
        ended(request, Outcome.Answered(reply, sources), "Gemma 4 E2B", sources)

    fun writing(request: String, partial: String, spoken: Int? = null) =
        ready.copy(request = request, partial = partial, busy = true, spoken = spoken, listening = false)

    val moon = writing("How far away is the Moon?", "About 384,000 kilometres, or thirty Earths side by side.", 28)

    private val company = listOf("Plato", "Brahma", "Iris")
    private const val PLATO = "Tea lets you sit with the moment, and a mind that isn’t rushed sees further. On a rainy morning I watch the steam rise, and by the last sip the day has an order."
    private const val BRAHMA = "Steam is pleasant, my friend, but the day doesn’t wait for it. Coffee is a sunrise in a cup: it asks you to stand up and begin."
    private const val IRIS = "Brahma convinced me more, because he spoke of what the day asks for."
    const val DEBATE = "Plato: $PLATO\n\nBrahma: $BRAHMA\n\nIris: $IRIS"

    /** Plato and Brahma argue, and Iris sums up. [spoken] is where the voice is, or null when nobody reads it aloud. */
    fun debate(partial: String, spoken: Int?) = writing("Let Plato and Brahma argue about tea or coffee", partial, spoken).copy(
        turns = company.mapNotNull { who -> partial.indexOf("$who: ").takeIf { it >= 0 }?.let { Progress.Speaks(who, it + who.length + 2, company) } },
    )

    val timer get() = ended("Set a timer for ten minutes", Outcome.Succeeded("Timer set for 10 minutes.")).copy(rings = now)

    val longReply = """
        Tides happen because the Moon pulls on the Earth, and it pulls harder on the side that is nearer to it. The sea on
        that side is drawn into a gentle bulge. On the far side the Moon's pull is weakest, so the water there is left
        behind a little and makes a second bulge. As the Earth turns once a day, most coasts pass through both bulges, and
        that is why there are usually two high tides and two low tides about every twenty-five hours. The Sun joins in too.
        It is much bigger, but so far away that its effect is a bit less than half of the Moon's. When the Sun, the Earth
        and the Moon are in a line, at a new or a full Moon, their pulls add up and the tides are at their strongest. Those
        are called spring tides, although they have nothing to do with the season. When the Sun and the Moon pull at right
        angles, a week later, the difference between high and low water is at its smallest, and those are neap tides. The
        shape of the coast matters as well: a narrow bay such as the Bristol Channel can turn a modest bulge into a rise of
        more than twelve metres.
    """.trimIndent().replace("\n", " ").replace("'", "’")

    val history = List(200) {
        entry("Question number ${it + 1}, about something small", "A short answer to question ${it + 1}. It fills a line or two, as most of them do.", it + 1L)
    }

    /** Someone who speaks a few words, stops, and goes on. */
    fun loudness(): () -> Float {
        var step = 0
        return {
            step++
            val words = (kotlin.math.sin(step * 0.21) + 0.45).coerceIn(0.0, 1.0)
            (words * (0.25 + 0.5 * kotlin.math.abs(kotlin.math.sin(step * 1.7) * kotlin.math.cos(step * 0.9)))).toFloat()
        }
    }

    fun alert(kind: AlertKind, label: String? = null, id: Long = 1) = Alert(id, kind, now, label = label)

    val longName = LocalModel("long", "Gemma 4 E2B Instruct with a very long name", "Quickest to start speaking", false, false, GemmaE2B.file)

    val webSources = listOf(
        Source("Moon", "Wikipedia, December 2026"),
        Source("How far away is the Moon?", "nasa.gov", "https://spaceplace.nasa.gov/moon-distance/"),
    )

    val keeping = object : Keeping {
        override suspend fun save(name: String) = true
        override fun share(name: String) = Unit
    }

    /** Shows every film as one that was stopped a third of the way. */
    val cinema = object : Cinema {
        override fun has(name: String) = true
        @Composable override fun Show(name: String, modifier: Modifier) = FilmStage(running = false, { 0.35f }, {}, modifier) {}
    }

    /** A made-up image: a light over the sea. IMAGE can name a real one, to see how that looks. */
    fun image(source: String = painting("1-1", "a lighthouse in a storm")): Picture {
        val side = 128
        val real = System.getenv("IMAGE")?.let { BitmapFactory.decodeFile(it) }
        val pixels = if (real != null) Pixels(real.width, real.height, IntArray(real.width * real.height).also { real.getPixels(it, 0, real.width, 0, 0, real.width, real.height) })
        else Pixels(side, side, IntArray(side * side) { i ->
            val far = hypot(i % side - 80f, i / side - 40f)
            val light = (255 - far * 3).toInt().coerceIn(0, 255)
            if (i / side > 88) Color.rgb(light / 4, 40 + light / 4, 90 + light / 3) else Color.rgb(20 + light * 9 / 10, 24 + light * 7 / 10, 60 + light / 3)
        })
        Paintings.find = { pixels }
        return checkNotNull(readPicture(source))
    }
}
