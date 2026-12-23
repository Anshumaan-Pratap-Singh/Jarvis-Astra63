package dev.jarvis.astra63.look

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.performClick
import dev.jarvis.astra63.chat.ChatCalls
import dev.jarvis.astra63.chat.ChatEntry
import dev.jarvis.astra63.chat.ChatScreen
import dev.jarvis.astra63.chat.ChatState
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.visual.exactPicture
import dev.jarvis.astra63.core.visual.readPicture
import org.junit.Test

/** The newest exchange must come on the screen by itself, whatever was there before. */
class PageTest : ScreenTest() {
    private val asked = "What is the capital of France?"
    private val reply = "The capital of France is Paris."
    private var state by mutableStateOf(Examples.answered(asked, reply))
    private val pictures = HashMap<String, dev.jarvis.astra63.core.visual.Picture?>()
    private fun pictureOf(entry: ChatEntry) = entry.picture?.let { pictures.getOrPut(it) { readPicture(it) } }

    private fun become(next: ChatState, ms: Long) {
        state = next
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(ms)
    }

    /** How much of the screen the keyboard leaves. */
    private var room by mutableStateOf(1f)

    private fun keyboard(comes: Boolean) = repeat(16) {
        room = if (comes) 1 - 0.4f * (it + 1) / 16 else 0.6f + 0.4f * (it + 1) / 16
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(16)
    }

    private fun ask(request: String, reply: String, word: Long, both: Long, picture: String? = null) {
        compose.onNodeWithContentDescription("Type instead").performClick()
        compose.mainClock.advanceTimeBy(100)
        keyboard(true)
        compose.onNode(hasSetTextAction()).performTextInput(request)
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithContentDescription("Send").performClick()
        val before = state.entries
        val writing = state.copy(request = request, partial = "", busy = true, spoken = 0, outcome = null)
        become(writing, 0)
        keyboard(false)
        compose.mainClock.advanceTimeBy(both * 8)
        drawn = picture
        val words = reply.split(' ')
        for (i in 1..words.size) become(writing.copy(partial = words.take(i).joinToString(" "), spoken = if (i > 2) words.take(i - 2).joinToString(" ").length else 0), word)
        val entries = before + ChatEntry(before.size + 1L, request, reply, "LFM3 1.7B", System.currentTimeMillis(), picture = picture)
        // The history tells the screen a moment before the request is over.
        become(state.copy(entries = entries), both)
        drawn = null
        become(state.copy(request = null, partial = "", outcome = Outcome.Answered(reply, picture = picture)), 600)
        become(state.copy(spoken = reply.length), 300)
        become(state.copy(busy = false, spoken = null), 3_000)
    }

    /** What is being drawn while a request is answered. */
    private var drawn by mutableStateOf<String?>(null)

    private fun answers(word: Long, both: Long) {
        state = Examples.ready
        shoot("page") {
            JarvisTheme {
                val last = state.entries.lastOrNull()
                val newest = if (state.request != null) drawn?.let { pictures.getOrPut(it) { readPicture(it) } } else if (state.outcome != null) last?.let(::pictureOf) else null
                Box(Modifier.fillMaxWidth().fillMaxHeight(room)) { ChatScreen(state, ChatCalls(), picture = newest, pictureOf = ::pictureOf) }
            }
        }
        for (request in listOf("Plot x squared minus 3", "Plot arcsin x", "Draw a random histogram")) {
            val picture = exactPicture(request)
            ask(request, "Here’s a picture of ${request.lowercase()}, and some words about it that fill more than a line or two.", word, both, checkNotNull(picture))
        }
        ask(asked, reply, word, both)
        save("page")
        compose.onNodeWithText("Back to now").assertDoesNotExist()
        compose.onNode(hasText(reply)).assertIsDisplayed()
    }

    /** A finger on the page takes the page away from everything else that moves it. */
    @Test fun aFingerDoesntKeepTheAnswerAway() {
        val before = List(4) { ChatEntry(it + 1L, "Question $it", "An answer that fills a few lines of the page. ".repeat(8), null, System.currentTimeMillis()) }
        state = Examples.answered("Question 4", "An answer.").copy(entries = before)
        shoot("page") { JarvisTheme { ChatScreen(state, ChatCalls()) } }
        val page = compose.onNode(hasScrollToIndexAction())
        page.performTouchInput { down(center); repeat(6) { moveBy(Offset(0f, height / 12f), 16) } }
        val writing = state.copy(request = asked, partial = "", busy = true, spoken = 0, outcome = null)
        become(writing, 200)
        page.performTouchInput { moveBy(Offset(0f, height / 12f), 16); up() }
        become(writing.copy(partial = reply, spoken = 10), 2_000)
        compose.onNodeWithText("Back to now").assertDoesNotExist()
        compose.onNode(hasText(reply)).assertIsDisplayed()
    }

    /** Nothing is ever "live" when the answer is there before the next frame. */
    @Test fun anInstantAnswerBringsThePageBack() {
        val before = List(4) { ChatEntry(it + 1L, "Question $it", "An answer that fills a few lines of the page. ".repeat(8), null, System.currentTimeMillis()) }
        state = Examples.answered("Question 4", "An answer.").copy(entries = before)
        shoot("page") { JarvisTheme { ChatScreen(state, ChatCalls()) } }
        val page = compose.onNode(hasScrollToIndexAction())
        page.performTouchInput { swipeDown(durationMillis = 100) }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText("Back to now").assertIsDisplayed()
        become(state.copy(entries = before + ChatEntry(5, asked, reply, null, System.currentTimeMillis()), outcome = Outcome.Answered(reply)), 2_000)
        compose.onNodeWithText("Back to now").assertDoesNotExist()
        // Whoever goes back to read something stays there.
        page.performTouchInput { swipeDown(durationMillis = 100) }
        become(state.copy(listening = false), 9_000)
        compose.onNodeWithText("Back to now").assertIsDisplayed()
    }

    @Test fun aSlowAnswer() = answers(200, 100)
    @Test fun aQuickAnswer() = answers(16, 16)
    @Test fun anAnswerAtOnce() = answers(0, 0)
    @Test fun anAnswerWithinAFrame() = answers(8, 4)
}
