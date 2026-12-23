package dev.jarvis.astra63.look

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import dev.jarvis.astra63.ModelState
import dev.jarvis.astra63.SetupState
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.actions.SetupNeed
import dev.jarvis.astra63.actions.XiaomiStep
import dev.jarvis.astra63.chat.ChatCalls
import dev.jarvis.astra63.chat.ChatScreen
import dev.jarvis.astra63.chat.ChatState
import dev.jarvis.astra63.chat.Over
import dev.jarvis.astra63.chat.Shaped
import dev.jarvis.astra63.core.GemmaE2B
import dev.jarvis.astra63.core.JarvisModels
import dev.jarvis.astra63.core.LocalModel
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Qwen3
import dev.jarvis.astra63.core.learning.Progress
import dev.jarvis.astra63.core.things.Cloud
import dev.jarvis.astra63.settings.AlarmNeeds
import dev.jarvis.astra63.settings.MemoryCalls
import dev.jarvis.astra63.settings.MemoryScreen
import dev.jarvis.astra63.settings.MemoryState
import dev.jarvis.astra63.settings.MemoryView
import dev.jarvis.astra63.settings.ModelCalls
import dev.jarvis.astra63.settings.ModelsScreen
import dev.jarvis.astra63.settings.SettingsCalls
import dev.jarvis.astra63.settings.SettingsPart
import dev.jarvis.astra63.settings.SettingsScreen
import dev.jarvis.astra63.settings.SettingsState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Uses the screens with a finger, and checks what a screen reader and a thumb need. */
class UseTest : ScreenTest() {
    private val done = ArrayList<String>()
    private val answered = Examples.answered("How far away is the Moon?", "About 384,000 kilometres.")

    private fun open(textScale: Float = 1f, content: @Composable () -> Unit) = shoot("use", textScale = textScale) { JarvisTheme { content() } }

    private fun pass(ms: Long = 500) = compose.mainClock.advanceTimeBy(ms)

    private fun chat(state: ChatState = answered, over: Over? = null, textScale: Float = 1f) = open(textScale) {
        ChatScreen(
            state,
            ChatCalls(
                send = { done += "send $it" }, stop = { done += "stop" }, talk = { done += "talk" }, mute = { done += "mute" },
                choose = { model: LocalModel -> done += "choose ${model.name}" }, clear = { done += "clear" }, openSettings = { done += "settings" },
                openModels = { done += "models" }, dismissMissed = { done += "got it" }, comeBack = { done += "come back" },
            ),
            opensWith = over,
        )
    }

    /** Everything that can be pressed has a name, and is big enough for a thumb. */
    private fun checkEverything() {
        val nodes = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue(nodes.isNotEmpty())
        val least = 47.5f * compose.density.density
        for (node in nodes) {
            val name = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                ?: node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: ""
            assertTrue("Something to press has no name: ${node.config}", name.isNotBlank())
            if (node.config.getOrNull(SemanticsActions.SetText) != null) continue
            assertTrue("$name is only ${node.size}", node.size.width >= least && node.size.height >= least)
        }
    }

    @Test fun chatIsEasyToPress() { chat(); checkEverything() }
    @Test fun attachingIsEasyToPress() { chat(over = Over.Attach); checkEverything() }
    @Test fun menuIsEasyToPress() { chat(over = Over.Menu); checkEverything() }
    @Test fun welcomeIsEasyToPress() { chat(ChatState(visible = true), textScale = 2f); checkEverything() }
    @Test fun modelsAreEasyToPress() {
        open { ModelsScreen(SetupState(JarvisModels.map { ModelState(it, it == GemmaE2B, 0) }, GemmaE2B.id), ModelCalls()) }
        checkEverything()
    }
    @Test @Config(qualifiers = "w393dp-h3300dp-320dpi") fun settingsAreEasyToPress() {
        var part by mutableStateOf<SettingsPart?>(null)
        val state = SettingsState(hearing = true, moreVoices = true, ownVoices = false, hasKey = true, learning = true, learned = Progress(12, 3_000_000, 0))
        open { key(part) { SettingsScreen(state, AlarmNeeds(SetupNeed.entries, XiaomiStep.entries), SettingsCalls(), part) } }
        checkEverything()
        for (each in SettingsPart.entries - SettingsPart.Licences) {
            part = each
            Snapshot.sendApplyNotifications()
            pass()
            compose.onNodeWithText(each.title).assertIsDisplayed()
            checkEverything()
        }
    }

    /** The page and the row it came from can change places as often as the owner likes, at any moment. */
    @Test fun aSettingCanTurnAroundHalfway() {
        open { SettingsScreen(SettingsState(), AlarmNeeds(), SettingsCalls(back = { done += "back" })) }
        repeat(3) {
            // Halfway, the page's own title is there too.
            compose.onNode(hasText("Web search") and hasClickAction()).performClick()
            pass(90)
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            pass(70)
        }
        pass(900)
        compose.onNodeWithText("Search the web when needed").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf("back"), done)
    }

    @Test fun choosesWhatDrawsTheCharacters() {
        open {
            SettingsScreen(
                SettingsState(), AlarmNeeds(),
                SettingsCalls(setDrawsOn = { done += "draw $it" }, setThinksOn = { done += "think $it" }), SettingsPart.Speed,
            )
        }
        compose.onAllNodesWithText("Processor").onFirst().performClick()
        compose.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 3_000f) }
        pass(900)
        compose.onAllNodesWithText("Processor").onLast().performClick()
        assertEquals(listOf("draw ${WorksOn.Processor}", "think ${WorksOn.Processor}"), done)
    }

    @Test fun findsTheFastestSetupAndLessDetail() {
        var detail by mutableIntStateOf(100)
        open {
            SettingsScreen(SettingsState(detail = detail), AlarmNeeds(), SettingsCalls(setDetail = { detail = it }, findFastest = { done += "find" }), SettingsPart.Speed)
        }
        compose.onNodeWithContentDescription("Detail of the faces").performSemanticsAction(SemanticsActions.SetProgress) { it(62f) }
        Snapshot.sendApplyNotifications()
        pass()
        assertEquals("In steps of five", 60, detail)
        compose.onNodeWithText("60% of the dots", substring = true).assertExists()
        compose.onNodeWithText("Find the fastest setup").performClick()
        assertEquals(listOf("find"), done)
    }

    @Test fun typesAndSends() {
        chat()
        compose.onNodeWithContentDescription("Type instead").performClick()
        pass()
        compose.onNode(hasSetTextAction()).performTextInput("And the Sun?")
        pass()
        compose.onNodeWithContentDescription("Send").performClick()
        pass()
        assertEquals(listOf("send And the Sun?"), done)
        // The reply has the whole screen again.
        compose.onNodeWithContentDescription("Type instead").assertIsDisplayed()
    }

    @Test fun backLeavesTypingBeforeTheApp() {
        chat()
        compose.onNodeWithContentDescription("Type instead").performClick()
        pass()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        pass()
        compose.onNodeWithText("Mute").assertIsDisplayed()
        assertTrue(!compose.activity.isFinishing)
    }

    @Test fun switchesModelFromTheTop() {
        chat()
        compose.onNodeWithContentDescription("Model: Gemma 4 E2B. Change model").performClick()
        pass()
        compose.onNodeWithText("Qwen3 1.7B", substring = true).performClick()
        pass()
        assertEquals(listOf("choose ${Qwen3.name}"), done)
    }

    @Test fun asksBeforeClearing() {
        chat()
        compose.onNodeWithContentDescription("Menu").performClick()
        pass()
        compose.onNodeWithText("Clear chat").performClick()
        pass()
        compose.onNodeWithText("Clear this chat?").assertIsDisplayed()
        assertTrue(done.isEmpty())
        compose.onNodeWithText("Keep").performClick()
        pass()
        assertTrue(done.isEmpty())
    }

    /** Changing your mind halfway must work, and the last choice counts. */
    @Test fun aSheetCanTurnAroundHalfway() {
        chat()
        repeat(4) {
            compose.onNodeWithContentDescription("Menu").performClick()
            pass(90)
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            pass(60)
        }
        pass(800)
        compose.onNodeWithText("Clear chat").assertDoesNotExist()
        compose.onNodeWithText("Mute").performClick()
        assertEquals(listOf("mute"), done)
    }

    @Test fun stopsWithOneTap() {
        chat(Examples.moon)
        compose.onNodeWithText("Stop").performClick()
        assertEquals(listOf("stop"), done)
    }

    @Test fun oneTapBringsHimBackFromWhatHeTurnedInto() {
        chat(answered.copy(form = Shaped("a dragon", Cloud(FloatArray(3), FloatArray(3), IntArray(1), 0.1f))))
        compose.onNodeWithContentDescription("Back to Iris").assertIsDisplayed().performClick()
        assertEquals(listOf("come back"), done)
        checkEverything()
    }

    @Test fun oneTapLeadsFromHelloToTheModels() {
        chat(ChatState(visible = true))
        compose.onNodeWithText("Choose a model").performClick()
        assertEquals(listOf("models"), done)
    }

    @Test fun aSliderFollowsTheFinger() {
        var speed = 1f
        open { SettingsScreen(SettingsState(speed = speed), AlarmNeeds(), SettingsCalls(setSpeed = { speed = it }), SettingsPart.Voice) }
        compose.onNodeWithContentDescription("Speaking speed").performTouchInput { swipeRight() }
        assertEquals(1.6f, speed)
    }

    private val kept = NoteMap(
        listOf(Note("a", "Limits are unique", 1, 1), Note("b", "You live in Leeds", 2, 2, fact = true), Note("c", "Series are limits", 3, 3)), listOf("a" to "c"),
    )

    private fun memory(view: MemoryView, opened: String? = null) = open {
        MemoryScreen(
            MemoryState(kept, found = kept.notes, view = view),
            MemoryCalls(
                back = { done += "back" }, show = { done += "show $it" }, add = { done += "add $it" }, delete = { done += "delete ${it.id}" },
                link = { note, other, on -> done += "link ${note.id} ${other.id} $on" },
            ),
            opened = opened,
        )
    }

    @Test fun theBrainIsEasyToPress() { memory(MemoryView.Brain, "a"); checkEverything() }
    @Test fun theMemoryListIsEasyToPress() { memory(MemoryView.List); checkEverything() }

    @Test fun followsALinkAndGoesBack() {
        memory(MemoryView.Brain, "a")
        compose.onNodeWithText("Series are limits").performClick()
        pass()
        compose.onNodeWithText("Limits are unique").assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        Snapshot.sendApplyNotifications()
        pass()
        compose.onNodeWithText("1 memory, 2 notes, 1 link").assertIsDisplayed()
        compose.onNodeWithText("List").performClick()
        assertEquals(listOf("show List"), done)
    }

    @Test fun linksWithATick() {
        memory(MemoryView.Brain, "a")
        compose.onNodeWithText("Link").performClick()
        pass()
        compose.onNodeWithText("You live in Leeds").performClick()
        compose.onAllNodesWithText("Series are limits").onLast().performClick()
        assertEquals(listOf("link a b true", "link a c false"), done)
    }

    @Test fun asksBeforeDeletingANote() {
        memory(MemoryView.List)
        compose.onNodeWithText("Limits are unique").performClick()
        pass()
        compose.onNodeWithText("Change").performClick()
        pass()
        compose.onNodeWithText("Delete").performClick()
        pass(900)
        assertTrue(done.isEmpty())
        compose.onNodeWithText("Delete").performClick()
        assertEquals(listOf("delete a"), done)
    }

    @Test fun writesANote() {
        memory(MemoryView.Brain)
        compose.onNodeWithText("Write a note").performClick()
        pass()
        compose.onNode(hasSetTextAction()).performTextInput("Every group has one identity")
        pass()
        compose.onNodeWithText("Save note").performClick()
        assertEquals(listOf("add Every group has one identity"), done)
    }
}
