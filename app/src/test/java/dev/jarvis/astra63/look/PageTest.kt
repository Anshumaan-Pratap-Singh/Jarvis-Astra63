package dev.jarvis.astra63.look

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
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
import kotlin.random.Random
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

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

    private fun keyboard(comes: Boolean, tall: Float = 0.4f) = repeat(16) {
        room = 1 - tall * (if (comes) it + 1 else 15 - it) / 16
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(16)
    }

    private fun ask(request: String, reply: String, word: Long, both: Long, picture: String? = null) {
        compose.onNodeWithText("Write").performClick()
        compose.mainClock.advanceTimeBy(100)
        keyboard(true)
        compose.onNode(hasSetTextAction()).performTextInput(request)
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Send").performClick()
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

    @Composable private fun Chat() {
        val newest = if (state.request != null) drawn?.let { pictures.getOrPut(it) { readPicture(it) } } else if (state.outcome != null) state.entries.lastOrNull()?.let(::pictureOf) else null
        Box(Modifier.fillMaxWidth().fillMaxHeight(room)) { ChatScreen(state, ChatCalls(), picture = newest, pictureOf = ::pictureOf) }
    }

    private fun answers(word: Long, both: Long) {
        state = Examples.ready
        shoot("page") {
            JarvisTheme {
                Chat()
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

    /** The menu has the screen to itself, so the chat starts anew after it. */
    private fun wantsEarlier(chat: ChatState) {
        var wanted by mutableStateOf(true)
        shoot("page") { JarvisTheme { ChatScreen(chat, ChatCalls(), earlierNow = wanted, earlierShown = { wanted = false }) } }
        compose.mainClock.advanceTimeBy(2_000)
        assertFalse(wanted)
        compose.onNodeWithText("Back to now").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText("Back to now").assertDoesNotExist()
    }

    @Test fun theMenuLeadsToWhatWasSaidBeforeAGreeting() = wantsEarlier(Examples.ready.copy(entries = Examples.history))
    @Test fun theMenuLeadsToWhatWasSaidBeforeAnAnswer() = wantsEarlier(Examples.answered("Question 4", "An answer.").copy(entries = Examples.history))

    /** Whatever else moves the page while he answers, such as Android showing what has the focus, doesn't keep it. */
    @Test fun nothingElseKeepsTheAnswerAway() {
        val before = List(4) { ChatEntry(it + 1L, "Question $it", "An answer that fills a few lines of the page. ".repeat(8), null, System.currentTimeMillis()) }
        state = Examples.answered("Question 4", "An answer.").copy(entries = before)
        shoot("page") { JarvisTheme { ChatScreen(state, ChatCalls()) } }
        val page = compose.onNode(hasScrollToIndexAction())
        val writing = state.copy(request = asked, partial = "", busy = true, spoken = 0, outcome = null)
        become(writing, 1_000)
        repeat(3) {
            page.performScrollToIndex(1)
            compose.mainClock.advanceTimeBy(1_500)
            compose.onNodeWithText("Back to now").assertDoesNotExist()
        }
        become(writing.copy(partial = reply, spoken = 10), 100)
        page.performScrollToIndex(2)
        become(state.copy(entries = before + ChatEntry(5, asked, reply, null, System.currentTimeMillis()), request = null, partial = "", busy = false, spoken = null, outcome = Outcome.Answered(reply)), 2_000)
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

    /** Conversations of all kinds and speeds: typed and spoken, with and without pictures, short and long, on a slow and a fast phone. */
    private fun conversation(seed: Int) {
        val chance = Random(seed)
        val now = System.currentTimeMillis()
        var entries = List(3) { ChatEntry(it + 1L, "Question $it", "An answer of a line or two for this one, no more.", "LFM3 1.7B", now) }
        state = Examples.answered("Question 2", entries.last().reply).copy(entries = entries, speaks = true)
        shoot("page") { JarvisTheme { Chat() } }
        repeat(14) { round ->
            val frame = listOf(0L, 8L, 16L, 40L, 120L, 400L).random(chance)
            val board = listOf(0f, 0f, 0.35f, 0.45f, 0.55f, 0.62f).random(chance)
            val plot = chance.nextInt(5) < 2
            val request = if (plot) "Plot x squared minus $round" else "Question number $round of these?"
            val picture = if (plot) checkNotNull(exactPicture(request)) else null
            val words = List(if (plot) 1 else listOf(1, 3, 6, 12).random(chance)) { "The capital of France is Paris, which lies on the Seine and has been the capital for long, sentence $it." }.joinToString(" ").split(' ')
            fun length(count: Int) = words.take(count).joinToString(" ").length
            if (board > 0) {
                compose.onNodeWithText("Write").performClick()
                compose.mainClock.advanceTimeBy(100)
                keyboard(true, board)
                compose.onNode(hasSetTextAction()).performTextInput(request)
                compose.mainClock.advanceTimeBy(300)
                compose.onNodeWithText("Send").performClick()
            }
            var live = state.copy(request = request, partial = "", busy = true, spoken = 0, outcome = null, notice = null)
            become(live, frame)
            if (board > 0) keyboard(false, board)
            compose.mainClock.advanceTimeBy(listOf(0L, 100L, 1_000L, 6_000L).random(chance))
            drawn = picture
            val writes = 1 + chance.nextInt(8)
            val says = 1 + chance.nextInt(4)
            var written = 0
            var said = 0
            while (said < words.size) {
                written = minOf(words.size, written + writes)
                said = minOf(written, said + says)
                if (written == words.size && live.request != null) {
                    entries = entries + ChatEntry(entries.size + 1L, request, words.joinToString(" "), "LFM3 1.7B", now, picture = picture)
                    // The history tells the screen a moment before the request is over.
                    if (chance.nextBoolean()) become(live.copy(entries = entries, partial = words.joinToString(" "), spoken = length(said)), listOf(0L, 16L, 60L).random(chance))
                    live = live.copy(entries = entries, request = null, partial = "", outcome = Outcome.Answered(words.joinToString(" "), picture = picture))
                    drawn = null
                }
                become(live.copy(partial = if (live.request == null) "" else words.take(written).joinToString(" "), spoken = length(said)), frame)
            }
            become(live.copy(busy = false, spoken = null, notice = "I’ll remember this: You like Paris.".takeIf { chance.nextBoolean() }), 2_500)
            val away = compose.onAllNodes(hasText("Back to now")).fetchSemanticsNodes().isNotEmpty()
            val there = compose.onAllNodes(hasText(words.joinToString(" "))).fetchSemanticsNodes().isNotEmpty()
            assertTrue("Conversation $seed, question $round: $request with ${words.size} words, $frame ms a frame and a keyboard of $board", there && !away)
        }
    }

    @Test fun conversations() = conversation(1)
    @Test fun moreConversations() = conversation(2)
    @Test @Config(qualifiers = "w411dp-h914dp-420dpi") fun conversationsOnAnotherPhone() = conversation(3)
}
