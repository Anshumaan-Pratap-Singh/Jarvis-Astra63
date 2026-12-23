package dev.jarvis.astra63.look

import android.graphics.Insets
import android.view.View
import android.view.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.chat.ChatCalls
import dev.jarvis.astra63.chat.ChatScreen
import dev.jarvis.astra63.chat.ChatState
import dev.jarvis.astra63.chat.MenuCalls
import dev.jarvis.astra63.chat.MenuScreen
import dev.jarvis.astra63.chat.Tuning
import dev.jarvis.astra63.core.GemmaE2B
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.actions.AlertKind
import dev.jarvis.astra63.core.Trial
import dev.jarvis.astra63.core.chat.Attached
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.visual.cubic
import org.junit.Test
import org.robolectric.annotation.Config

private const val SMALL = "w320dp-h568dp-320dpi"
private const val WIDE = "w873dp-h393dp-440dpi"

/** The main screen in every state, and with the worst that real use can bring. */
class ChatScreensTest : LookTest() {
    private fun chat(
        name: String, state: ChatState, picture: Picture? = null, choosing: Boolean = false, typing: Boolean = false,
        textScale: Float = 1f, afterMs: Long = 1_200, still: Boolean = false, dark: Boolean = true,
    ) = both(name, textScale, afterMs, still, dark, calm = false) {
        ChatScreen(state, ChatCalls(loudness = Examples.loudness()), picture, choosing = choosing, opensTyping = typing)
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
    @Test fun pictureArriving() = chat("picture-arriving", Examples.writing("Show me the slope of x³ − 3x", "Drag the dot to see the slope."), picture = curve, afterMs = 260, dark = false)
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

    /** The whole app takes on the colours of a room that the owner has asked for. */
    private fun room(name: String, colours: String, who: Persona = Persona.Plato, content: @Composable () -> Unit = { ChatScreen(Examples.answered("Make your background another colour", "Here you are.", sources = Examples.webSources), ChatCalls()) }) =
        shoot("room-$name") { JarvisTheme(who, his = HisLook.read("background: $colours")) { InTheRoom(calm = false) { content() } } }
    @Test fun whiteRoom() = room("white", "#ffffff")
    @Test fun blackRoom() = room("black", "#000000", Persona.Iris)
    @Test fun redRoom() = room("red", "#e0202c")
    @Test fun greenRoom() = room("green", "#2fae4e", Persona.Brahma)
    @Test fun rainbowRoom() = room("rainbow", "fading #e8202c #ff8a1e #ffdc32 #2fae4e #2f6cf0 #4b2cc0 #a03ce0")
    @Test fun nightRoom() = room("night", "fading #1a1040 #5a2a9a #101830", Persona.Brahma) { MenuScreen(Examples.answered("How far away is the Moon?", "About 384,000 kilometres."), 24, MenuCalls()) }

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

    private val before = Examples.ready.copy(entries = Examples.history, speaks = true)
    private fun menu(name: String, state: ChatState = before, memories: Int? = 24, clearing: Boolean = false, textScale: Float = 1f, dark: Boolean = true) =
        both(name, textScale, alsoDark = dark) { MenuScreen(state, memories, MenuCalls(), clearing) }

    @Test fun menu() = menu("menu")
    @Test fun emptyMenu() = menu("menu-empty", ChatState(visible = true), null, dark = false)
    @Test fun clear() = menu("clear", clearing = true)
    @Test @Config(qualifiers = SMALL) fun smallMenu() = menu("menu-small", dark = false)
    @Test @Config(qualifiers = WIDE) fun wideMenu() = menu("menu-wide", dark = false)
    @Test fun models() = chat("model-menu", Examples.answered("How far away is the Moon?", "About 384,000 kilometres."), choosing = true)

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

/** Draws one screen as Iris, which is light, and then as Brahma, which is dark. */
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
