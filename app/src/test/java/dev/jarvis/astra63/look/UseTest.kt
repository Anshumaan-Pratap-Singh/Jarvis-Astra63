package dev.jarvis.astra63.look

import dev.jarvis.astra63.settings.SketchCalls
import dev.jarvis.astra63.core.notes.SketchMark
import dev.jarvis.astra63.core.notes.Sketch
import dev.jarvis.astra63.settings.PdfCalls
import dev.jarvis.astra63.memory.Leaves
import dev.jarvis.astra63.core.notes.Spot
import dev.jarvis.astra63.core.notes.PageWord
import dev.jarvis.astra63.core.NoteFile
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import android.graphics.Bitmap
import androidx.compose.material3.Text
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
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.LinkAnnotation
import dev.jarvis.astra63.ModelState
import dev.jarvis.astra63.Processor
import dev.jarvis.astra63.SetupState
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.actions.AlarmsScreen
import dev.jarvis.astra63.actions.SetupNeed
import dev.jarvis.astra63.actions.XiaomiStep
import dev.jarvis.astra63.chat.ChatCalls
import dev.jarvis.astra63.chat.ChatScreen
import dev.jarvis.astra63.chat.ChatState
import dev.jarvis.astra63.chat.MenuCalls
import dev.jarvis.astra63.chat.MenuScreen
import dev.jarvis.astra63.chat.Shaped
import dev.jarvis.astra63.core.GemmaE2B
import dev.jarvis.astra63.core.JarvisModels
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.actions.AlertKind
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.hearing.Callee
import dev.jarvis.astra63.core.learning.Progress
import dev.jarvis.astra63.core.notes.Due
import dev.jarvis.astra63.core.notes.LinkedNotes
import dev.jarvis.astra63.core.notes.dayTitle
import dev.jarvis.astra63.core.notes.mentionsOf
import dev.jarvis.astra63.core.things.Cloud
import dev.jarvis.astra63.hearing.CallChoices
import dev.jarvis.astra63.settings.Scribing
import dev.jarvis.astra63.settings.ScribeCalls
import dev.jarvis.astra63.settings.AlarmNeeds
import dev.jarvis.astra63.settings.Disputed
import dev.jarvis.astra63.settings.KEEP
import dev.jarvis.astra63.settings.MemoryCalls
import dev.jarvis.astra63.settings.TaskCalls
import dev.jarvis.astra63.settings.MemoryScreen
import dev.jarvis.astra63.settings.MemoryState
import dev.jarvis.astra63.core.speaking.ChosenVoice
import dev.jarvis.astra63.settings.MemoryView
import dev.jarvis.astra63.settings.ModelCalls
import dev.jarvis.astra63.settings.ModelsScreen
import dev.jarvis.astra63.settings.SettingsCalls
import dev.jarvis.astra63.settings.ShelfCalls
import dev.jarvis.astra63.settings.SettingsScreen
import dev.jarvis.astra63.settings.SettingsState
import dev.jarvis.astra63.settings.Topic
import dev.jarvis.astra63.settings.says
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Uses the screens with a finger, and checks what a screen reader and a thumb need. */
class UseTest : ScreenTest() {
    private val done = ArrayList<String>()
    private val answered = Examples.answered("How far away is the Moon?", "About 384,000 kilometres.")

    private fun open(textScale: Float = 1f, content: @Composable () -> Unit) = shoot("use", textScale = textScale) { JarvisTheme { InTheRoom { content() } } }

    private fun pass(ms: Long = 500) = compose.mainClock.advanceTimeBy(ms)

    private fun chat(state: ChatState = answered, textScale: Float = 1f) = open(textScale) {
        ChatScreen(
            state,
            ChatCalls(
                send = { done += "send $it" }, stop = { done += "stop" }, talk = { done += "talk" }, mute = { done += "mute" },
                openMenu = { done += "menu" },
                openModels = { done += "models" }, dismissMissed = { done += "got it" }, comeBack = { done += "come back" },
            ),
        )
    }

    private fun menu() = open {
        MenuScreen(
            mapOf(Living.Memories to "24", Living.Models to "Gemma 4 E2B"),
            MenuCalls(back = { done += "back" }, open = { done += it.name }, talk = { done += "talk" }, write = { done += "write" }),
        )
    }

    /** Everything that can be pressed has a name, and is big enough for a thumb. */
    private fun checkEverything() {
        val nodes = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue(nodes.isNotEmpty())
        val least = 47.5f * compose.density.density
        for (node in nodes) {
            // A link inside a sentence is read out as a part of that sentence, and is as big as its words.
            if (node.config.any { (key, _) -> key.name == "LinkTestMarker" }) {
                val around = generateSequence(node.parent) { it.parent }.firstNotNullOf { it.config.getOrNull(SemanticsProperties.Text) }
                val links = around.flatMap { words -> words.getLinkAnnotations(0, words.length).map { words.substring(it.start, it.end) } }
                assertTrue("A link has no words: $around", links.isNotEmpty() && links.none { it.isBlank() })
                continue
            }
            val name = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                ?: node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: ""
            assertTrue("Something to press has no name: ${node.config}", name.isNotBlank())
            if (node.config.getOrNull(SemanticsActions.SetText) != null) continue
            assertTrue("$name is only ${node.size}", node.size.width >= least && node.size.height >= least)
        }
    }

    @Test fun chatIsEasyToPress() { chat(); checkEverything() }
    @Test fun writingIsEasyToPress() { chat(); compose.onNodeWithText("Write").performClick(); pass(); checkEverything() }
    @Test fun menuIsEasyToPress() { menu(); checkEverything() }
    @Test fun welcomeIsEasyToPress() { chat(ChatState(visible = true), textScale = 2f); checkEverything() }
    @Test fun modelsAreEasyToPress() {
        open { ModelsScreen(SetupState(JarvisModels.map { ModelState(it, it == GemmaE2B, 0) }, GemmaE2B.id), ModelCalls()) }
        checkEverything()
    }
    @Test @Config(qualifiers = "w393dp-h3800dp-320dpi") fun settingsAreEasyToPress() {
        var topic by mutableStateOf<Topic?>(null)
        val state = SettingsState(imageFileBytes = 1_270_000_000, hearing = true, sharpHearing = true, moreVoices = true, chosen = ChosenVoice.System, hasKey = true, learning = true, learned = Progress(12, 3_000_000, 0),
            callsHere = true, calls = CallChoices(on = true, own = mapOf(Callee.Saraswati to listOf("▁HE Y ▁JA R V"))), callsOpenMs = 7_500_000, callsWorkMs = 190_000)
        val alarms = AlarmNeeds(SetupNeed.entries, XiaomiStep.entries, opensAnywhere = false)
        open { key(topic) { SettingsScreen(state, alarms, SettingsCalls(), topic) } }
        checkEverything()
        for (each in Topic.entries) {
            topic = each
            Snapshot.sendApplyNotifications()
            pass(900)
            compose.onNodeWithContentDescription(state.says(each, alarms).toString()).assertIsDisplayed()
            checkEverything()
        }
    }

    /** What was downloaded for images can go while he makes none, and then there is nothing about it any more. */
    @Test @Config(qualifiers = "w393dp-h3300dp-320dpi") fun theFilesForImagesCanBeDeleted() {
        var bytes by mutableStateOf(1_270_000_000L)
        open { SettingsScreen(SettingsState(imageFileBytes = bytes), AlarmNeeds(), SettingsCalls(removeImages = { bytes = 0 }), Topic.Images) }
        pass(900)
        compose.onNodeWithText("Delete the files (1.27\u00A0GB)").performClick()
        pass(900)
        compose.onNodeWithText("Delete").performClick()
        pass(900)
        assertEquals(0L, bytes)
        assertTrue(Topic.Images !in Topic.entries.filter { it.shows(SettingsState()) })
    }

    /** A sentence can open and close as often as the owner likes, at any moment. */
    @Test @Config(qualifiers = "w393dp-h3300dp-320dpi") fun aSettingCanTurnAroundHalfway() {
        open { SettingsScreen(SettingsState(), AlarmNeeds(), SettingsCalls(back = { done += "back" })) }
        repeat(3) {
            compose.onNodeWithContentDescription("I may not search the web for you.").performClick()
            pass(90)
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            pass(70)
        }
        pass(900)
        compose.onNodeWithText("When needed").assertDoesNotExist()
        compose.onNodeWithText("Back").performClick()
        assertEquals(listOf("back"), done)
    }

    @Test fun choosesWhatDrawsTheCharacters() {
        var topic by mutableStateOf(Topic.Drawing)
        open {
            key(topic) { SettingsScreen(SettingsState(), AlarmNeeds(), SettingsCalls(setDrawsOn = { done += "draw $it" }, setThinksOn = { done += "think $it" }), topic) }
        }
        compose.onNodeWithText("Processor").performClick()
        topic = Topic.Thinking
        Snapshot.sendApplyNotifications()
        pass(900)
        compose.onNodeWithText("Processor").performClick()
        assertEquals(listOf("draw ${WorksOn.Processor}", "think ${WorksOn.Processor}"), done)
    }

    @Test fun findsTheFastestSetupAndLessDetail() {
        var detail by mutableIntStateOf(100)
        var topic by mutableStateOf(Topic.Detail)
        open {
            key(topic) { SettingsScreen(SettingsState(detail = detail), AlarmNeeds(), SettingsCalls(setDetail = { detail = it }, findFastest = { done += "find" }), topic) }
        }
        compose.onNodeWithContentDescription("Detail of the faces").performSemanticsAction(SemanticsActions.SetProgress) { it(62f) }
        Snapshot.sendApplyNotifications()
        pass()
        assertEquals("In steps of five", 60, detail)
        compose.onNodeWithContentDescription("I show you 60% of my dots.").assertExists()
        topic = Topic.Drawing
        Snapshot.sendApplyNotifications()
        pass(900)
        compose.onNodeWithText("Find the fastest setup").performClick()
        assertEquals(listOf("find"), done)
    }

    @Test fun typesAndSends() {
        chat()
        compose.onNodeWithText("Write").performClick()
        pass()
        compose.onNode(hasSetTextAction()).performTextInput("And the Sun?")
        pass()
        compose.onNodeWithText("Send").performClick()
        pass()
        assertEquals(listOf("send And the Sun?"), done)
        // The reply has the whole screen again.
        compose.onNodeWithText("Write").assertIsDisplayed()
    }

    @Test fun backLeavesTypingBeforeTheApp() {
        chat()
        compose.onNodeWithText("Write").performClick()
        pass()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        pass()
        compose.onNodeWithText("Mute").assertIsDisplayed()
        assertTrue(!compose.activity.isFinishing)
    }

    @Test fun asksBeforeClearing() {
        open { SettingsScreen(SettingsState(exchanges = 3), AlarmNeeds(), SettingsCalls(clearChat = { done += "clear" }), Topic.Chat) }
        repeat(2) { round ->
            compose.onNodeWithText("Clear this chat").performClick()
            pass()
            compose.onNodeWithText("Clear this chat?").assertIsDisplayed()
            assertTrue(done.isEmpty())
            compose.onNodeWithText(if (round == 0) "Keep" else "Clear chat").performClick()
            pass()
        }
        assertEquals(listOf("clear"), done)
    }

    @Test fun everyPictureOfTheMenuLeadsSomewhere() {
        menu()
        for (word in listOf("Memories, 24", "Pictures", "Earlier", "Alarms", "Voice", "Models, Gemma 4 E2B", "Settings")) compose.onNodeWithContentDescription(word).performClick()
        for (word in listOf("Write", "Talk", "Close")) compose.onNodeWithText(word).performClick()
        assertEquals(Living.entries.map { it.name } + listOf("write", "talk", "back"), done)
    }

    @Test fun anAlarmIsCancelledWithOneTap() {
        open { AlarmsScreen(listOf(Examples.alert(AlertKind.Alarm, "Leave for the station", 7)), null, {}, { done += "cancel ${it.id}" }, { Examples.now - 60_000 }) }
        checkEverything()
        compose.onNodeWithContentDescription("Cancel Leave for the station").performClick()
        assertEquals(listOf("cancel 7"), done)
    }

    @Test fun anotherVoiceIsOneTapAway() {
        open { JarvisTheme(his = HisLook.read("all: #8a2be2")) { VoiceScreen(ChosenVoice.Iris, false, null, false, VoiceCalls(choose = { done += it.name }, hear = { done += "hear" }, reset = { done += "reset" }, download = { done += "download" })) } }
        checkEverything()
        for (word in listOf("Hear the voice", "Download the real voices", "Look as always")) compose.onNodeWithText(word).performClick()
        for (voice in listOf("Plato", "Brahma", "System")) compose.onNodeWithText(voice).performClick()
        assertEquals(listOf("hear", "download", "reset", "Plato", "Brahma", "System"), done)
    }

    /** Changing your mind halfway must work, and the last choice counts. */
    @Test fun risingPlatesCanTurnAroundHalfway() {
        open { SettingsScreen(SettingsState(exchanges = 3), AlarmNeeds(), SettingsCalls(clearChat = { done += "clear" }), Topic.Chat) }
        repeat(4) {
            compose.onNodeWithText("Clear this chat").performClick()
            pass(90)
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            pass(60)
        }
        pass(800)
        compose.onNodeWithText("Clear this chat?").assertDoesNotExist()
        assertTrue(done.isEmpty())
    }

    @Test fun stopsWithOneTap() {
        chat(Examples.moon)
        compose.onNodeWithText("Stop").performClick()
        assertEquals(listOf("stop"), done)
    }

    @Test fun oneTapBringsHimBackFromWhatHeTurnedInto() {
        chat(answered.copy(form = Shaped("a dragon", Cloud(FloatArray(3), FloatArray(3), IntArray(1), 0.1f))))
        compose.onNodeWithText("Back to normal").assertIsDisplayed().performClick()
        assertEquals(listOf("come back"), done)
        checkEverything()
    }

    @Test fun oneTapLeadsFromHelloToTheModels() {
        chat(ChatState(visible = true))
        compose.onNodeWithText("Choose a model").performClick()
        assertEquals(listOf("models"), done)
    }

    @Test fun theWordBeforeAnAnswerCanBeSwitchedOff() {
        var opens = true
        open { SettingsScreen(SettingsState(hearing = true, moreVoices = true), AlarmNeeds(), SettingsCalls(setOpens = { opens = it }), Topic.Opening) }
        compose.onNodeWithText("Stay silent").performClick()
        assertFalse(opens)
    }

    @Test fun aSliderFollowsTheFinger() {
        var speed = 1f
        open { SettingsScreen(SettingsState(speed = speed), AlarmNeeds(), SettingsCalls(setSpeed = { speed = it }), Topic.Speed) }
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

    private val shelves = listOf(Shelf("r", "Recipes"), Shelf("b", "Baking", "r", members = listOf("a")))
    private fun press(vararg names: String) = names.forEach { name ->
        compose.onNodeWithText(name).performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        pass(900)
    }

    /** Lets the screen catch up with what a finger did. */
    private fun settle() { Snapshot.sendApplyNotifications(); pass(900) }

    /** Waits for something that is worked out beside the screen. */
    private fun await(name: String) {
        repeat(100) {
            settle()
            if (compose.onAllNodes(hasText(name)).fetchSemanticsNodes().isNotEmpty()) return
            Thread.sleep(20)
        }
        throw AssertionError("Never saw $name")
    }

    @Test fun sortsByHand() {
        open {
            MemoryScreen(
                MemoryState(kept.copy(shelves = shelves), view = MemoryView.List),
                MemoryCalls(shelves = ShelfCalls(add = { name, parent -> done += "add $name $parent" }, remove = { done += "remove ${it.id}" }, put = { note, shelf, on -> done += "put ${note.id} ${shelf.id} $on" })),
            )
        }
        press("Categories")
        checkEverything()
        press("Recipes")
        checkEverything()
        press("Baking", "Remove", "Keep it", "Remove", "Remove it", "New topic")
        compose.onNode(hasSetTextAction()).performTextInput("Bread")
        pass()
        press("Make it", "Add notes", "You live in Leeds")
        checkEverything()
        assertEquals(listOf("remove b", "add Bread r", "put b r true"), done)
    }

    private val day = java.time.LocalDate.now()
    private val planned = NoteMap(
        listOf(Note("t", "- [ ] Call the dentist 📅 $day 17:00\n- [/] Dig the pond\n- [x] Buy seeds", 1, 1, title = "To do"), Note("n", "Anna's birthday is on 3 May", 2, 2)),
        shelves = listOf(Shelf("p", "Projects", kind = ShelfKind.PROJECTS), Shelf("g", "Garden", "p", members = listOf("t"), kind = ShelfKind.PROJECTS, goal = "A pond")),
    )

    private fun tasks() = open {
        MemoryScreen(
            MemoryState(planned, view = MemoryView.List),
            MemoryCalls(
                add = { done += "note $it" },
                tasks = TaskCalls(
                    { words, project -> done += "add $words $project" }, { task, to -> done += "${task.words} $to" }, { task, words, due, repeat -> done += "change ${task.words} $words ${if (due == KEEP) "same" else due} $repeat" },
                    { done += "remove ${it.words}" }, { shelf, goal, next, due -> done += "plan ${shelf.id} $goal $next $due" }, { if (it == "Friday") Due(day.plusDays(1)) else null },
                ),
            ),
        )
    }

    @Test fun keepsTasks() {
        tasks()
        press("Tasks")
        checkEverything()
        compose.onNodeWithContentDescription("Call the dentist").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithContentDescription("New task").performTextInput("Buy milk")
        pass()
        press("Add the task", "Show 1 that is done", "Call the dentist")
        checkEverything()
        compose.onNodeWithContentDescription("When it is due").performTextReplacement("Friday")
        pass()
        press("Save")
        assertEquals(listOf("Call the dentist DONE", "add Buy milk null", "change Call the dentist Call the dentist Friday "), done)
    }

    @Test fun movesCardsOnTheBoard() {
        tasks()
        press("Tasks", "Board")
        checkEverything()
        val from = compose.onNodeWithText("Call the dentist").fetchSemanticsNode().boundsInRoot
        val to = compose.onNodeWithText("Dig the pond").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("Call the dentist").performTouchInput {
            down(center)
            advanceEventTime(900)
            repeat(10) { moveBy((to.center - from.center) / 10f) }
            up()
        }
        pass()
        assertEquals(listOf("Call the dentist DOING"), done)
    }

    @Test fun opensADayAndWritesItsNote() {
        tasks()
        press("Calendar")
        checkEverything()
        compose.onNode(hasContentDescription(dayTitle(day), substring = true)).performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        pass(900)
        checkEverything()
        press("Write the note of this day", "Save note")
        assertTrue(done.toString(), done.single().startsWith("note # ${dayTitle(day)}\n\n## To do"))
    }

    @Test fun plansAProject() {
        tasks()
        press("Projects", "Garden")
        checkEverything()
        press("Change the plan")
        checkEverything()
        compose.onNodeWithContentDescription("Next step").performTextInput("Ring the builder")
        compose.onNodeWithContentDescription("Deadline").performTextInput("Friday")
        pass()
        press("Save the plan")
        assertEquals(listOf("plan g A pond Ring the builder Friday"), done)
    }

    @Test fun logsANumber() {
        open { MemoryScreen(MemoryState(NoteMap(listOf(Note("w", "- 2026-12-01: 74 kg\n- 2026-12-05: 73 kg", 1, 1, title = "Tracking: weight"))), view = MemoryView.List), MemoryCalls(log = { name, amount -> done += "$name $amount" })) }
        press("Numbers")
        await("Weight")
        checkEverything()
        press("Weight")
        checkEverything()
        compose.onNodeWithContentDescription("Today’s number").performTextInput("72.4")
        pass()
        press("Log it")
        assertEquals(listOf("Weight 72.4 kg"), done)
    }

    @Test fun asksForTheBlanksOfATemplate() {
        open { MemoryScreen(MemoryState(kept, view = MemoryView.List), MemoryCalls(add = { done += it })) }
        press("Write a note", "Meeting")
        checkEverything()
        compose.onNodeWithContentDescription("With").performTextInput("Ann")
        pass()
        press("Begin the note", "Save note")
        assertTrue(done.toString(), "**With:** Ann\n**About:** \n" in done.single())
    }

    @Test fun splitsANote() {
        open { MemoryScreen(MemoryState(NoteMap(listOf(Note("s", "# Trip\n\n## Flights\nAt nine\n\n## Hotel\nNear the sea", 1, 1)))), MemoryCalls(split = { note, parts -> done += "${note.id} ${parts.map { it.title }}" }), opened = "s") }
        press("Change", "Split into several notes")
        checkEverything()
        press("Hotel", "Make one note")
        assertEquals(listOf("s [Flights]"), done)
    }

    /** Two pages. The first has two lines of words, and the second is only a picture. */
    private val leaves = object : Leaves {
        override val count = 2
        override suspend fun picture(page: Int, width: Int): Bitmap = Bitmap.createBitmap(width, width, Bitmap.Config.ARGB_8888)
        override suspend fun words(page: Int) = if (page == 1) emptyList() else listOf(PageWord("Limits", Spot(0.1f, 0.4f, 0.4f, 0.45f)), PageWord("are", Spot(0.5f, 0.4f, 0.8f, 0.45f)), PageWord("unique", Spot(0.1f, 0.5f, 0.5f, 0.55f)))
        override suspend fun read(page: Int, box: Spot, fetch: Boolean, fetched: (Float) -> Unit) = if (fetch) "Read" else null
        override fun close() { done += "closed" }
    }

    @Test fun marksAPassageInAPdf() {
        val paper = Note("p", "Limits are unique. ".repeat(20), 1, 1, title = "Paper", file = NoteFile.PDF)
        open { MemoryScreen(MemoryState(NoteMap(listOf(paper))), MemoryCalls(pdf = PdfCalls({ leaves }) { pdf, place, passage, thought -> done += "${pdf.id} ${place.page} $passage $thought" }), opened = "p") }
        press("Read and mark it")
        checkEverything()
        compose.onNodeWithContentDescription("Page 1 of 2").performTouchInput {
            // The page is as wide as the screen, and lies in the middle.
            val top = (height - width) / 2f
            down(Offset(width * 0.55f, top + width * 0.42f)); moveTo(Offset(width * 0.45f, top + width * 0.48f)); moveTo(Offset(width * 0.3f, top + width * 0.52f)); up()
        }
        settle()
        compose.onNodeWithText("are unique").assertExists()
        checkEverything()
        compose.onNodeWithContentDescription("What you think of it").performTextInput("True")
        pass()
        press("Keep this passage", "Next page")
        compose.onNodeWithContentDescription("Page 2 of 2").performTouchInput { swipe(Offset(width * 0.2f, height * 0.4f), Offset(width * 0.8f, height * 0.6f)) }
        settle()
        compose.onNodeWithText("Read the words in it", substring = true).performSemanticsAction(SemanticsActions.OnClick)
        await("Read")
        press("Keep this passage", "Back")
        assertEquals(listOf("p 1 are unique True", "p 2 Read ", "closed"), done)
    }

    @Test fun drawsASketchInANote() {
        val kept = HashMap<String, Sketch>()
        val calls = MemoryCalls(add = { done += it }, sketches = SketchCalls({ kept[it] }) { id, sketch -> kept[id] = sketch })
        open { MemoryScreen(MemoryState(this.kept, view = MemoryView.List), calls) }
        press("Write a note", "Sketch")
        checkEverything()
        fun draw(from: Offset, to: Offset) { compose.onNodeWithContentDescription("Drawing area").performTouchInput { swipe(Offset(width * from.x, height * from.y), Offset(width * to.x, height * to.y)) }; settle() }
        draw(Offset(0.1f, 0.1f), Offset(0.5f, 0.3f))
        press("Arrow"); draw(Offset(0.2f, 0.5f), Offset(0.8f, 0.5f))
        press("Box"); draw(Offset(0.2f, 0.6f), Offset(0.8f, 0.9f))
        press("Undo", "Text")
        compose.onNodeWithContentDescription("Drawing area").performTouchInput { down(Offset(width * 0.3f, height * 0.2f)); up() }
        settle()
        compose.onNodeWithContentDescription("What to write").performTextInput("Supply")
        pass()
        press("Write it", "Eraser")
        checkEverything()
        draw(Offset(0.5f, 0.4f), Offset(0.5f, 0.6f))
        press("Save sketch")
        checkEverything()
        press("Save note")
        val sketch = kept.values.single()
        assertEquals(sketch.toString(), listOf(SketchMark.Pen::class, SketchMark.Words::class), sketch.marks.map { it::class })
        assertEquals(listOf("![Supply](sketch:${kept.keys.single()})\n"), done)
    }

    @Test fun talksAtLength() {
        var scribe by mutableStateOf(Scribing())
        val calls = ScribeCalls({ on -> scribe = if (on) scribe.copy(listens = true) else scribe.copy(listens = false, said = "I need to call Ann") }, { scribe = scribe.copy(said = it, tidy = null) }, { scribe = scribe.copy(tidy = "# Ann\n\n## To do\n- [ ] Call Ann") }, {}, {}) { done += it }
        open { MemoryScreen(MemoryState(kept, view = MemoryView.List, scribe = scribe), MemoryCalls(scribe = calls)) }
        press("Write a note", "Talk, and let it be tidied up")
        checkEverything()
        press("Start talking")
        checkEverything()
        press("Stop listening", "Tidy it up")
        checkEverything()
        press("Save note")
        assertEquals(listOf("# Ann\n\n## To do\n- [ ] Call Ann"), done)
    }

    @Test fun foldsAList() {
        open { MemoryScreen(MemoryState(NoteMap(listOf(Note("s", "Plan\n- Shed\n  - Roof\n  - Door\n- Pond", 1, 1)))), MemoryCalls(), opened = "s") }
        checkEverything()
        compose.onNodeWithContentDescription("Fold Shed").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        pass()
        compose.onNodeWithText("Roof").assertDoesNotExist()
        compose.onNodeWithText("Pond").assertExists()
        compose.onNodeWithContentDescription("Show the 2 under Shed").assertExists()
    }

    @Test fun asksWhatToDoWhenNotesDisagree() {
        val against = Disputed("Limits are not unique", listOf(LinkedNotes.Against(kept.notes[0], "Limits are unique")))
        var disputed by mutableStateOf<Disputed?>(against)
        open { MemoryScreen(MemoryState(kept, view = MemoryView.List, disputed = disputed), MemoryCalls(settle = { save, replace -> done += "$save $replace"; disputed = null })) }
        checkEverything()
        for (name in listOf("Save it anyway", "Replace the old", "Don’t save it", "Change the new")) {
            disputed = against
            Snapshot.sendApplyNotifications()
            pass(900)
            press(name)
        }
        assertEquals(listOf("true false", "true true", "false false", "false false"), done)
        assertEquals("It can be changed at once", "Limits are not unique", compose.onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    @Test fun writesANoteFromATemplate() {
        memory(MemoryView.List)
        for (name in listOf("Write a note", "Meeting", "Begin the note", "Table", "Save note")) {
            compose.onNodeWithText(name).performSemanticsAction(SemanticsActions.OnClick)
            Snapshot.sendApplyNotifications()
            pass(900)
        }
        assertTrue(done.toString(), done.single().let { it.startsWith("add # Meeting on") && "| Name | Notes |" in it })
    }

    @Test fun ticksABoxInANote() {
        val ticked = mutableListOf<Int>()
        open { MemoryScreen(MemoryState(NoteMap(listOf(Note("s", "Shop\n- [ ] tea\n- [x] milk", 1, 1)))), MemoryCalls(tick = { _, line -> ticked += line }), opened = "s") }
        for (box in listOf("tea", "milk")) compose.onNodeWithText(box).performClick()
        checkEverything()
        assertEquals(listOf(1, 2), ticked)
    }

    private val woven = NoteMap(
        listOf(Note("r", "# Rome\nIn May", 1, 1), Note("p", "Pack for [[rome|the trip]] and [[Oslo]]", 2, 2), Note("f", "We fly to Rome at nine", 3, 3)), listOf("p" to "r"),
    )

    @Test fun linksInsideANoteLeadToItOrBeginIt() {
        val linked = mutableListOf<String>()
        val state = MemoryState(woven, view = MemoryView.List)
        open { MemoryScreen(state.copy(mentions = "r" to woven.mentionsOf(woven.notes[0])), MemoryCalls(add = { done += it }, linkMention = { note, other -> linked += "${note.id} ${other.id}" }), opened = "p") }
        checkEverything()
        fun press(link: String) {
            compose.onNodeWithText("Pack for", substring = true).performFirstLinkClick { (it.item as LinkAnnotation.Clickable).tag == link }
            Snapshot.sendApplyNotifications()
            pass(900)
        }
        press("rome")
        compose.onNodeWithText("Rome").assertIsDisplayed()
        for (name in listOf("Mentioned in 1 more", "Link it")) {
            compose.onNodeWithText(name).performSemanticsAction(SemanticsActions.OnClick)
            Snapshot.sendApplyNotifications()
            pass(900)
        }
        assertEquals(listOf("r f"), linked)
    }

    @Test fun aLinkToNothingBeginsThatNote() {
        open { MemoryScreen(MemoryState(woven, view = MemoryView.List), MemoryCalls(add = { done += it }), opened = "p") }
        compose.onNodeWithText("Pack for", substring = true).performFirstLinkClick { (it.item as LinkAnnotation.Clickable).tag == "Oslo" }
        Snapshot.sendApplyNotifications()
        pass(900)
        compose.onNodeWithText("Save note").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("# Oslo\n"), done)
    }

    @Test fun followsALinkAndGoesBack() {
        memory(MemoryView.Brain, "a")
        compose.onNodeWithText("Series are limits").performClick()
        pass()
        compose.onNodeWithText("Limits are unique").assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        Snapshot.sendApplyNotifications()
        pass()
        for (count in listOf("1 memory", "2 notes", "1 link")) compose.onNodeWithText(count).assertIsDisplayed()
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
