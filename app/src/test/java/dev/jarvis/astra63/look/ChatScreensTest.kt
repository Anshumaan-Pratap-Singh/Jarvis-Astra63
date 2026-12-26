package dev.jarvis.astra63.look

import android.graphics.Insets
import android.view.View
import android.view.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import dev.jarvis.astra63.Chip
import dev.jarvis.astra63.Processor
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.chat.ChatCalls
import dev.jarvis.astra63.chat.ChatScreen
import dev.jarvis.astra63.chat.ChatState
import dev.jarvis.astra63.chat.MenuCalls
import dev.jarvis.astra63.chat.MenuScreen
import dev.jarvis.astra63.chat.Tuning
import dev.jarvis.astra63.core.link.Pc
import dev.jarvis.astra63.core.GemmaE2B
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.Trial
import dev.jarvis.astra63.core.actions.AlertKind
import dev.jarvis.astra63.core.chat.Attached
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.film
import dev.jarvis.astra63.core.visual.painting
import dev.jarvis.astra63.visual.LocalCinema
import dev.jarvis.astra63.visual.LocalKeeping
import dev.jarvis.astra63.visual.cubic
import org.junit.Test
import org.robolectric.annotation.Config

private const val SMALL = "w320dp-h568dp-320dpi"
private const val WIDE = "w873dp-h393dp-440dpi"

/** The main screen in every state, and with the worst that real use can bring. */
class ChatScreensTest : LookTest() {
    private fun chat(
        name: String, state: ChatState, picture: Picture? = null, typing: Boolean = false,
        textScale: Float = 1f, afterMs: Long = 1_200, still: Boolean = false, dark: Boolean = true,
    ) = both(name, textScale, afterMs, still, dark, calm = false) {
        ChatScreen(state, ChatCalls(loudness = Examples.loudness()), picture, opensTyping = typing)
    }

    private val ready = Examples.ready
    private val curve = cubic()

    @Test fun idle() = chat("idle", ready.copy(canHear = false, microphone = false, listening = false))
    @Test fun quietRoom() = chat("listening-quiet", ready)
    @Test fun listening() = chat("listening", ready.copy(heard = "How far away is the Moon?"))
    @Test fun thinking() = chat("thinking", Examples.writing("How far away is the Moon?", ""), afterMs = 900)
    @Test fun slowThinking() = chat("thinking-slow", Examples.writing("How far away is the Moon?", "").copy(slow = true), afterMs = 2_000)
    @Test fun speaking() = chat("speaking", Examples.moon)
    @Test fun acting() = chat("acting", Examples.timer)
    @Test fun done() = chat("acting-done", Examples.ended("Turn on the torch", Outcome.Succeeded("The torch is on.")))
    @Test fun error() = chat("error", Examples.ended("Open Spotify", Outcome.Failed("I couldn’t find Spotify on this phone.")))
    @Test fun muted() = chat("muted", ready.copy(microphone = false, listening = false))
    @Test fun loading() = chat("loading", ready.copy(brain = BrainState.Loading(GemmaE2B)), afterMs = 3_000)
    @Test fun answered() = chat("answered", Examples.answered("How far away is the Moon?", "About 384,000 kilometres, or thirty Earths side by side.", sources = Examples.webSources))
    @Test fun picture() = chat("picture", Examples.answered("Show me the slope of x³ − 3x", "At x = −1.5 the slope is 3.75."), picture = curve)
    @Test fun pictureTouched() {
        chat("picture-before", Examples.answered("Show me the slope of x³ − 3x", "Drag the dot to see the slope anywhere."), picture = curve, dark = false)
        // Touch the picture itself, wherever the words above it leave it.
        compose.onNodeWithContentDescription("x³ − 3x", substring = true).performTouchInput { click(Offset(width * 0.3f, height * 0.3f)) }
        Snapshot.sendApplyNotifications()
        save("picture-touched", 900)
        compose.onNodeWithText("Drag the dot", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("the slope is", substring = true).assertExists()
    }
    private fun image(name: String, state: ChatState, source: String = painting("1-1", "a lighthouse in a storm")) = both(name, calm = false) {
        val picture = remember { Examples.image(source) }
        CompositionLocalProvider(LocalKeeping provides Examples.keeping, LocalCinema provides Examples.cinema) { ChatScreen(state, ChatCalls(loudness = Examples.loudness()), picture) }
    }
    @Test fun image() = image("image", Examples.answered("Make me an image of a lighthouse in a storm", "Give me a moment to paint that. Here it is."))
    @Test fun imageComing() = image("image-coming", Examples.writing("Make it night", "Give me a moment to paint that."))
    private val waits = "Give me a few minutes to film that. You can use other apps until then."
    @Test fun film() = image("film", Examples.answered("Make a short film about a lonely robot", "$waits Here it is."), film("1-1", "a lonely robot", told = true))
    @Test fun filmComing() = image("film-coming", Examples.writing("Make a short film about a lonely robot", waits), film("1-1", "a lonely robot", told = true, title = "Scene 2 of 4"))
    @Test fun pictureArriving() = chat("picture-arriving", Examples.writing("Show me the slope of x³ − 3x", "Drag the dot to see the slope."), picture = curve, afterMs = 260, dark = false)
    @Test fun onlyThePcThinks() = chat("pc-thinks", ChatState(visible = true, pc = Pc.Here("STUDY-PC", "Gemma 4 E4B", true)), afterMs = 3_000)
    @Test fun welcome() = chat("welcome", ChatState(visible = true), afterMs = 3_000)
    @Test fun slowProcessor() = chat("slow-processor", ready.copy(brain = BrainState.Ready(GemmaE2B, "CPU")))
    @Test fun modelFailed() = chat("model-failed", ready.copy(brain = BrainState.Failed(GemmaE2B, "Gemma 4 E2B couldn’t start. Close other apps, then try again.")))
    @Test fun missed() = chat("missed", ready.copy(missed = "You missed this: a reminder to take the bins out, at 7:30 am today."))
    @Test fun ringing() = chat("ringing", ready.copy(ringing = listOf(Examples.alert(AlertKind.Timer)), listening = false))
    @Test fun ringingFour() = chat("ringing-four", ready.copy(ringing = listOf(
        Examples.alert(AlertKind.Reminder, "Take the bins out", 1), Examples.alert(AlertKind.Timer, "Pasta", 2),
        Examples.alert(AlertKind.Alarm, "Leave for the station", 3), Examples.alert(AlertKind.Reminder, "Ring the dentist about Thursday", 4),
    ), listening = false))
    @Test fun notice() = chat("notice", Examples.answered("How far away is the Moon?", "About 384,000 kilometres.").copy(
        notice = "Jarvis can’t hear anything. Another app may be using the microphone.", microphone = false, listening = false,
    ))

    @Test fun plato() = shoot("plato") { JarvisTheme(Persona.Plato) { InTheRoom(calm = false) { ChatScreen(Examples.moon, ChatCalls(loudness = Examples.loudness())) } } }

    private fun debate(name: String, who: Persona, state: ChatState) = shoot("debate-$name") { JarvisTheme(who) { InTheRoom(calm = false) { ChatScreen(state, ChatCalls(loudness = Examples.loudness())) } } }
    @Test fun platoArgues() = debate("plato", Persona.Plato, Examples.debate(Examples.DEBATE, 118))
    @Test fun brahmaBegins() = debate("brahma-begins", Persona.Brahma, Examples.debate(Examples.DEBATE, Examples.DEBATE.indexOf("Steam is")))
    @Test fun brahmaArgues() = debate("brahma", Persona.Brahma, Examples.debate(Examples.DEBATE, Examples.DEBATE.indexOf("sunrise") + 7))
    @Test fun irisSumsUp() = debate("iris", Persona.Iris, Examples.debate(Examples.DEBATE, Examples.DEBATE.length - 12))
    @Test fun debateWithoutAVoice() = debate("silent", Persona.Brahma, Examples.debate(Examples.DEBATE.substringBefore("\n\nIris"), null))
    @Test fun debateDone() = debate("done", Persona.Plato, Examples.answered("Let Plato and Brahma argue about tea or coffee", Examples.DEBATE).copy(turns = Examples.debate(Examples.DEBATE, null).turns))

    /** The whole app takes on the colours of a room that the owner has asked for. */
    private fun room(name: String, colours: String, who: Persona = Persona.Plato, content: @Composable () -> Unit = { ChatScreen(Examples.answered("Make your background another colour", "Here you are.", sources = Examples.webSources), ChatCalls()) }) =
        shoot("room-$name") { JarvisTheme(who, his = HisLook.read("background: $colours")) { InTheRoom(calm = false) { content() } } }
    @Test fun whiteRoom() = room("white", "#ffffff")
    @Test fun blackRoom() = room("black", "#000000", Persona.Iris)
    @Test fun redRoom() = room("red", "#e0202c")
    @Test fun greenRoom() = room("green", "#2fae4e", Persona.Brahma)
    @Test fun rainbowRoom() = room("rainbow", "fading #e8202c #ff8a1e #ffdc32 #2fae4e #2f6cf0 #4b2cc0 #a03ce0")
    @Test fun nightRoom() = room("night", "fading #1a1040 #5a2a9a #101830", Persona.Brahma) { MenuScreen(stands, MenuCalls()) }

    @Test fun searching() = chat("searching", Examples.writing("Who won the match?", "").copy(searching = true))

    private val apart = Trial(drawsOnChip = false, thinksOnChip = true, pictures = 57.6, late = 0.01, words = 9.4)
    @Test fun findingTheFastest() = chat("fastest", ready.copy(tuning = Tuning(WorksOn.Processor, WorksOn.Chip, step = 1, steps = 3), listening = false))
    @Test fun foundTheFastest() = chat("fastest-found", ready.copy(
        tuning = Tuning(best = apart, tried = listOf(apart.copy(drawsOnChip = true, pictures = 23.0), apart, apart.copy(drawsOnChip = true, thinksOnChip = false, pictures = 59.0, words = 4.0))),
    ))

    @Test fun attached() = chat("attached", ready.copy(attached = Attached.Paper("Tenancy agreement, signed by both of us (final version 2).pdf", "Text")))
    @Test fun attachedTyping() = chat("attached-typing", ready.copy(attached = Attached.Photo("Photo", ByteArray(0))), typing = true, dark = false)
    @Test @Config(qualifiers = SMALL) fun attachedSmall() = chat("attached-small", ready.copy(attached = Attached.Paper("report.pdf", "Text")), dark = false)
    @Test fun reading() = chat("reading", Examples.writing("Summarise this", "").copy(reading = 2 to 5), dark = false)

    private val stands = mapOf(Living.Memories to "24", Living.Earlier to "200", Living.Models to "Gemma 4 E2B")
    private fun menu(name: String, textScale: Float = 1f, dark: Boolean = true, afterMs: Long = 1_200) = both(name, textScale, afterMs, alsoDark = dark) { MenuScreen(stands, MenuCalls()) }

    @Test fun menu() = menu("menu")
    @Test @Config(qualifiers = SMALL) fun smallMenu() = menu("menu-small", dark = false)
    @Test @Config(qualifiers = WIDE) fun wideMenu() = menu("menu-wide", dark = false)

    @Test fun typing() {
        insets(top = 36, bottom = 300)
        chat("typing", Examples.answered("How far away is the Moon?", "About 384,000 kilometres, or thirty Earths side by side."), typing = true)
    }
    @Test fun bars() {
        insets(top = 40, bottom = 24)
        chat("with-system-bars", Examples.moon, dark = false)
    }

    @Test fun longReply() = chat("long-reply", Examples.writing("Why are there tides?", Examples.longReply, 60))
    @Test fun longReplyLater() = chat("long-reply-later", Examples.writing("Why are there tides?", Examples.longReply, 760), afterMs = 2_500, dark = false)
    @Test fun noSpaces() = chat("no-spaces", Examples.writing("Pneumonoultramicroscopicsilicovolcanoconiosisllanfairpwllgwyn", "Donaudampfschifffahrtselektrizitätenhauptbetriebswerkbauunterbeamtengesellschaft."), dark = false)
    @Test fun longName() = chat("long-model-name", ready.copy(chosen = Examples.longName, installed = listOf(Examples.longName)), dark = false)
    @Test fun large() = chat("large-text", Examples.moon, textScale = 2f)
    @Test fun largeMenu() = menu("large-text-menu", textScale = 2f, dark = false)
    @Test fun stillThinking() = chat("still-thinking", Examples.writing("How far away is the Moon?", ""), still = true, dark = false)

    @Test @Config(qualifiers = SMALL) fun smallSpeaking() = chat("small-speaking", Examples.moon, dark = false)
    @Test @Config(qualifiers = SMALL) fun smallPicture() = chat("small-picture", Examples.answered("Show me the slope of x³ − 3x", "At x = −1.5 the slope is 3.75."), picture = curve, dark = false)
    @Test @Config(qualifiers = SMALL) fun smallLarge() = chat("small-large-text", Examples.answered("How far away is the Moon?", "About 384,000 kilometres, or thirty Earths side by side.", sources = Examples.webSources), textScale = 2f, dark = false)
    @Test @Config(qualifiers = SMALL) fun smallWelcome() = chat("small-large-welcome", ChatState(visible = true), textScale = 2f, dark = false)
    @Test @Config(qualifiers = SMALL) fun smallRinging() = chat("small-ringing", ready.copy(ringing = listOf(Examples.alert(AlertKind.Alarm, "Leave for the station")), listening = false), textScale = 1.5f, dark = false)
    @Test @Config(qualifiers = WIDE) fun wideSpeaking() = chat("wide-speaking", Examples.moon, dark = false)
    @Test @Config(qualifiers = WIDE) fun wideActing() = chat("wide-acting", Examples.timer, dark = false)
    @Test @Config(qualifiers = WIDE) fun wideLong() = chat("wide-long-reply", Examples.writing("Why are there tides?", Examples.longReply, 60), dark = false)
    @Test @Config(qualifiers = WIDE) fun widePicture() = chat("wide-picture", Examples.answered("Show me the slope of x³ − 3x", "At x = −1.5 the slope is 3.75."), picture = curve, dark = false)

    @Test fun earlier() {
        both("earlier-now", calm = false) {
            ChatScreen(ready.copy(entries = Examples.history), ChatCalls(), null, { if (it.id == 199L) curve else null })
        }
        drag(120f)
        save("earlier-halfway", 700)
        drag(700f)
        save("earlier", 600)
        drag(900f)
        save("earlier-picture", 600)
    }
}

/** Draws one screen as Iris and then as Brahma, whose colours are the furthest from hers. */
abstract class LookTest : ScreenTest() {
    private var dark by mutableStateOf(false)

    protected fun both(name: String, textScale: Float = 1f, afterMs: Long = 1_200, still: Boolean = false, alsoDark: Boolean = true, calm: Boolean = true, content: @Composable () -> Unit) {
        shoot(name, textScale = textScale, afterMs = afterMs) { JarvisTheme(if (dark) Persona.Brahma else Persona.Iris, still) { InTheRoom(calm, content) } }
        if (!alsoDark) return
        dark = true
        Snapshot.sendApplyNotifications()
        save("$name-dark", 900)
        dark = false
        Snapshot.sendApplyNotifications()
    }

    /** System bars, or a keyboard when [bottom] is large, in dp. */
    protected fun insets(top: Int, bottom: Int) = compose.runOnUiThread {
        val view: View = compose.activity.window.decorView
        val density = view.resources.displayMetrics.density
        val bars = WindowInsets.Builder()
            .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, (top * density).toInt(), 0, 0))
            .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, (minOf(bottom, 24) * density).toInt()))
            .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, if (bottom > 100) (bottom * density).toInt() else 0))
            .build()
        view.setOnApplyWindowInsetsListener { target, _ -> target.onApplyWindowInsets(bars) }
        view.requestApplyInsets()
    }

    /** Pulls the page down by some dp, as a slow finger would. */
    protected fun drag(by: Float) {
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput {
            // From just above the plates, where the words are.
            down(Offset(centerX, height * 0.8f))
            repeat(20) { moveBy(Offset(0f, by * density / 20), 16) }
            advanceEventTime(200)
            up()
        }
    }
}
