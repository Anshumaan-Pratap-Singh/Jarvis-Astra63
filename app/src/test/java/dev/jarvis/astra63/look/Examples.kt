package dev.jarvis.astra63.look

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke as Pen
import androidx.compose.ui.unit.dp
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
import dev.jarvis.astra63.core.visual.Disc
import dev.jarvis.astra63.core.visual.Frame
import dev.jarvis.astra63.core.visual.Ink
import dev.jarvis.astra63.core.visual.Mark
import dev.jarvis.astra63.core.visual.Moment
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.Slider
import dev.jarvis.astra63.core.visual.Stroke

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

    fun alert(kind: AlertKind, label: String? = null, id: Long = 1) = Alert(id, kind, now, label = label)

    val longName = LocalModel("long", "Gemma 4 E2B Instruct with a very long name", "Quickest to start speaking", false, false, GemmaE2B.file)

    val webSources = listOf(
        Source("Moon", "Wikipedia, December 2026"),
        Source("How far away is the Moon?", "nasa.gov", "https://spaceplace.nasa.gov/moon-distance/"),
    )
}

/** Stands in for a real picture: the curve from the design, with a dot to drag. */
internal object Cubic : Picture {
    override val title = "x cubed minus 3x"
    override val source = "plot x^3 - 3x"
    override val sliders = emptyList<Slider>()
    override val moves = false
    override fun height(width: Float) = 380f
    override fun describe(values: Map<String, Double>) = title
    override fun frame(moment: Moment): Frame = object : Frame {
        override val marks: List<Mark> = listOf(
            Stroke(1, Ink.Quiet, floatArrayOf(0f, 190f, moment.width, 190f), 1.5f),
            Stroke(1, Ink.Quiet, floatArrayOf(moment.width / 2, 0f, moment.width / 2, 380f), 1.5f),
            Stroke(2, Ink.Line, curve(moment.width), 9f),
            Disc(3, Ink.Line, x(-1.5f, moment.width), y(-1.5f), 19f, handle = true),
        )
        override val readout = "At x = −1.5 the slope is 3.75."
        override fun touch(x: Float, y: Float, down: Boolean) = emptyMap<String, Double>()
    }

    private fun x(v: Float, width: Float) = width / 2 + v * width * 0.21f
    private fun y(v: Float) = 190 - (v * v * v - 3 * v) * 31
    private fun curve(width: Float) = FloatArray(2 * 161) { i ->
        val v = -2.42f + 4.84f * (i / 2) / 160
        if (i % 2 == 0) x(v, width) else y(v)
    }
}

/** Stands in for the view that draws pictures. */
@Composable
internal fun StandIn(picture: Picture, modifier: Modifier, drawing: Modifier) {
    val line = Look.line
    Box(
        modifier.then(drawing).fillMaxWidth().height(picture.height(393f).dp).drawBehind {
            val marks = picture.frame(Moment(size.width / density, size.height / density) { text, size, _ -> text.length * size * 0.55f }).marks
            for (mark in marks) when (mark) {
                is Stroke -> {
                    val path = Path()
                    for (i in mark.points.indices step 2) {
                        val x = mark.points[i] * density
                        val y = mark.points[i + 1] * density
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, line, if (mark.ink == Ink.Quiet) 0.28f else 1f, Pen(mark.width * density, cap = StrokeCap.Round))
                }
                is Disc -> drawCircle(line, mark.radius * density, Offset(mark.x * density, mark.y * density))
                else -> Unit
            }
        }
    )
}
