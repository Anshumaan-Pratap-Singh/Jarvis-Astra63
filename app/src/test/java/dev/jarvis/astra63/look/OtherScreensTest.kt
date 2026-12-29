package dev.jarvis.astra63.look

import dev.jarvis.astra63.settings.SketchPad
import dev.jarvis.astra63.settings.SketchCalls
import dev.jarvis.astra63.core.notes.sketchMark
import dev.jarvis.astra63.core.notes.Dot
import dev.jarvis.astra63.core.notes.Form
import dev.jarvis.astra63.core.notes.SketchMark
import dev.jarvis.astra63.core.notes.Sketch
import dev.jarvis.astra63.settings.Viewing
import dev.jarvis.astra63.settings.PdfCalls
import dev.jarvis.astra63.memory.Leaves
import dev.jarvis.astra63.core.notes.highlight
import dev.jarvis.astra63.core.notes.PdfPlace
import dev.jarvis.astra63.core.notes.Spot
import dev.jarvis.astra63.core.notes.PageWord
import android.graphics.Bitmap
import android.content.res.Configuration
import android.net.Uri
import android.widget.ImageView
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.viewinterop.AndroidView
import dev.jarvis.astra63.core.notes.TEMPLATES
import dev.jarvis.astra63.settings.Scribing
import dev.jarvis.astra63.settings.LongSheet
import dev.jarvis.astra63.ModelState
import dev.jarvis.astra63.Operation
import dev.jarvis.astra63.R
import dev.jarvis.astra63.SetupState
import dev.jarvis.astra63.actions.AlarmsScreen
import dev.jarvis.astra63.actions.AlertView
import dev.jarvis.astra63.actions.SetupNeed
import dev.jarvis.astra63.actions.XiaomiStep
import dev.jarvis.astra63.chat.MenuCalls
import dev.jarvis.astra63.chat.MenuScreen
import dev.jarvis.astra63.chat.PicturesScreen
import dev.jarvis.astra63.core.link.Pc
import dev.jarvis.astra63.core.Ears
import dev.jarvis.astra63.core.GemmaE2B
import dev.jarvis.astra63.core.JarvisModels
import dev.jarvis.astra63.core.Lfm3
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.notes.LinkedNotes
import dev.jarvis.astra63.core.notes.EDUCATION
import dev.jarvis.astra63.core.notes.PEOPLE
import dev.jarvis.astra63.core.notes.PLACES
import dev.jarvis.astra63.core.notes.PROJECTS
import dev.jarvis.astra63.settings.Disputed
import dev.jarvis.astra63.settings.NumberSheet
import dev.jarvis.astra63.settings.ShelfSheet
import dev.jarvis.astra63.settings.TaskSheet
import dev.jarvis.astra63.settings.TaskView
import dev.jarvis.astra63.core.notes.tasks
import dev.jarvis.astra63.core.notes.mentionsOf
import dev.jarvis.astra63.core.Topic as MemoryTopic
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.actions.AlertKind
import dev.jarvis.astra63.core.backup.Earlier
import dev.jarvis.astra63.core.notes.LookBack
import dev.jarvis.astra63.core.notes.lookBack
import dev.jarvis.astra63.core.backup.Snapshot as Kept
import dev.jarvis.astra63.core.hearing.Callee
import dev.jarvis.astra63.core.learning.LearnedPage
import dev.jarvis.astra63.core.learning.Progress
import dev.jarvis.astra63.core.notes.Template
import dev.jarvis.astra63.core.sharing.Asked
import dev.jarvis.astra63.core.sharing.Guest
import dev.jarvis.astra63.core.sharing.Request
import dev.jarvis.astra63.core.sharing.Sharing
import dev.jarvis.astra63.core.speaking.ChosenVoice
import dev.jarvis.astra63.core.visual.exactPicture
import dev.jarvis.astra63.core.visual.readPicture
import dev.jarvis.astra63.hearing.CallChoices
import dev.jarvis.astra63.knowledge.Learning
import dev.jarvis.astra63.settings.AlarmNeeds
import dev.jarvis.astra63.settings.CallCalls
import dev.jarvis.astra63.settings.Backup
import dev.jarvis.astra63.settings.LearnedScreen
import dev.jarvis.astra63.settings.LearnedState
import dev.jarvis.astra63.core.sharing.OwnFile
import dev.jarvis.astra63.core.sharing.OwnFiles
import dev.jarvis.astra63.settings.FileSheet
import dev.jarvis.astra63.settings.FilesState
import dev.jarvis.astra63.settings.MovingFile
import dev.jarvis.astra63.settings.PickedFile
import dev.jarvis.astra63.settings.MemoryCalls
import dev.jarvis.astra63.settings.MemoryScreen
import dev.jarvis.astra63.settings.MemorySheet
import dev.jarvis.astra63.settings.MemoryState
import dev.jarvis.astra63.settings.MemoryView
import dev.jarvis.astra63.settings.ModelCalls
import dev.jarvis.astra63.settings.ModelsScreen
import dev.jarvis.astra63.settings.NewKey
import dev.jarvis.astra63.settings.NewPicture
import dev.jarvis.astra63.settings.SettingsCalls
import dev.jarvis.astra63.settings.SettingsScreen
import dev.jarvis.astra63.settings.SettingsState
import dev.jarvis.astra63.settings.SharingState
import dev.jarvis.astra63.settings.Topic
import org.junit.Test
import org.robolectric.annotation.Config

private const val SMALL = "w320dp-h568dp-320dpi"
private const val WIDE = "w873dp-h393dp-440dpi"

/** Long enough to see a whole page at once. */
private const val TALL = "w393dp-h3300dp-320dpi"

class OtherScreensTest : LookTest() {
    private fun models(vararg here: Pair<Int, Long>) = JarvisModels.mapIndexed { i, model ->
        val bytes = here.find { it.first == i }?.second ?: 0
        ModelState(model, bytes == model.file.bytes, bytes)
    }

    private val first = SetupState(models(), GemmaE2B.id)
    private val some = SetupState(models(0 to GemmaE2B.file.bytes, 1 to 445_000_000L), Lfm3.id)

    @Test fun firstRun() = both("models-first") { ModelsScreen(first, ModelCalls()) }
    @Test fun downloading() = both("models-downloading") {
        ModelsScreen(some.copy(operation = Operation.Download, busyId = Lfm3.id, status = "Downloading LFM3 1.7B…"), ModelCalls())
    }
    @Test @Config(qualifiers = TALL) fun allModels() = both("models-tall", alsoLight = false) {
        ModelsScreen(some.copy(selectedId = GemmaE2B.id, status = "Ready for offline use."), ModelCalls())
    }
    @Test fun testing() = both("models-testing", alsoLight = false) {
        ModelsScreen(some.copy(selectedId = GemmaE2B.id, operation = Operation.Benchmark, busyId = GemmaE2B.id, status = "Testing Gemma 4 E2B on the GPU, run 2 of 5…"), ModelCalls())
    }
    @Test fun downloadFailed() = both("models-failed", textScale = 2f, alsoLight = false) {
        ModelsScreen(some.copy(error = "The download stopped. Check your connection, then resume."), ModelCalls())
    }

    private val settled = SettingsState(
        hearing = true, moreVoices = true, chosen = ChosenVoice.Plato, webSearch = true, hasKey = true, mail = true, voice = "Using Plato, in 8 steps.",
        learning = true, learned = Progress(1_284, 96_000_000, 0),
        meaningBytes = 98_000_000, busy = true, message = "Downloading better memory search…",
    )

    private fun topic(topic: Topic, state: SettingsState = settled, alarms: AlarmNeeds = AlarmNeeds(), name: String = topic.name.lowercase(), light: Boolean = false) =
        both("settings-$name", alsoLight = light) { SettingsScreen(state, alarms, SettingsCalls(), topic) }

    private val quiet = settled.copy(busy = false, message = null, meaningBytes = null)
    private val fresh = SettingsState()

    @Test fun settings() = both("settings") { SettingsScreen(settled, AlarmNeeds(), SettingsCalls()) }
    @Test @Config(qualifiers = TALL) fun wholeSettings() = both("settings-tall") { SettingsScreen(quiet, AlarmNeeds(), SettingsCalls()) }
    @Test @Config(qualifiers = TALL) fun newSettings() = both("settings-new-tall", alsoLight = false) {
        SettingsScreen(fresh, AlarmNeeds(SetupNeed.entries.take(2), XiaomiStep.entries), SettingsCalls())
    }

    @Test fun imageFiles() = topic(Topic.Images, quiet.copy(imageFileBytes = 1_270_000_000))
    @Test fun ears() = topic(Topic.Ears, fresh, light = true)
    @Test fun silence() = topic(Topic.Wait, quiet, light = true)
    @Test fun twice() = topic(Topic.Twice, settled.copy(sharpBytes = 139_000_000, meaningBytes = null, message = "Downloading sharper hearing…"))
    @Test fun checked() = topic(Topic.Checked, quiet.copy(sharpHearing = true), light = true)
    @Test fun ownerBefore() = topic(Topic.Owner, quiet.copy(sharpHearing = true), name = "owner-before")
    @Test fun ownerSpeaks() = topic(Topic.Owner, quiet.copy(sharpHearing = true, filters = true, learningVoice = 0.6f, busy = true), name = "owner-speaks", light = true)
    @Test fun ownerKnown() = topic(Topic.Owner, quiet.copy(sharpHearing = true, filters = true, knowsVoice = true), name = "owner-known")
    @Test fun callsBefore() = topic(Topic.Calls, quiet, name = "calls-before", light = true)
    @Test @Config(qualifiers = TALL) fun calls() = topic(
        Topic.Calls, quiet.copy(callsHere = true, calls = CallChoices(on = true, own = mapOf(Callee.Saraswati to listOf("▁HE Y ▁JA R V"))), callsOpenMs = 7_500_000, callsWorkMs = 190_000),
        AlarmNeeds(xiaomi = XiaomiStep.entries, opensAnywhere = false), light = true,
    )
    @Test fun voices() = topic(Topic.Voice, quiet, light = true)
    @Test fun phoneVoice() = topic(Topic.Voice, quiet.copy(chosen = ChosenVoice.System), name = "voice-phone")
    @Test fun noVoices() = topic(Topic.Voice, fresh, name = "voice-before")
    @Test fun opening() = topic(Topic.Opening, quiet)
    @Test fun speed() = topic(Topic.Speed, quiet)
    @Test fun memory() = topic(Topic.Memory)
    @Test fun wikipedia() = topic(Topic.Wikipedia, quiet)
    @Test fun web() = topic(Topic.Web, quiet)
    @Test @Config(qualifiers = TALL) fun learning() = topic(Topic.Learning, quiet, light = true)
    @Test @Config(qualifiers = TALL) fun email() = topic(Topic.Email, fresh)
    @Test fun emailSignedIn() = topic(Topic.Email, quiet, name = "email-in")
    @Test @Config(qualifiers = TALL) fun ringing() = topic(Topic.Ringing, fresh, AlarmNeeds(SetupNeed.entries.take(2), XiaomiStep.entries))
    @Test fun quick() = topic(Topic.Quick, fresh)
    @Test fun detail() = topic(Topic.Detail, quiet.copy(detail = 70))
    @Test fun drawing() = topic(Topic.Drawing, quiet.copy(report = listOf("Characters: 58 pictures a second, 6.2 ms each", "Language model: graphics chip")), light = true)
    @Test fun thinking() = topic(Topic.Thinking, quiet)
    @Test fun speedTest() = topic(Topic.Test, quiet, name = "speed-test")
    @Test fun noPc() = topic(Topic.Pc, quiet, name = "pc-none")
    @Test fun pcThere() = topic(Topic.Pc, quiet.copy(sharing = shared, pc = Pc.Here("STUDY-PC", "Gemma 4 E4B", true, "key")), name = "pc-here", light = true)
    @Test fun pcAway() = topic(Topic.Pc, quiet.copy(pc = Pc.Away("STUDY-PC")), name = "pc-away")
    @Test fun backup() = topic(Topic.Backup, fresh)

    /** Where a backup is saved, shared and restored is further down. */
    @Test fun backupButtons() {
        backup()
        compose.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 3_000f) }
        save("settings-backup-buttons", 1_500)
        for (name in listOf("Save a backup", "Share a backup", "Restore a backup")) compose.onNodeWithText(name).assertIsDisplayed()
    }
    @Test fun snapshots() = topic(Topic.Backup, fresh.copy(snapshots = listOf(Kept(1_797_900_000_000, 41, 128), Kept(1_795_300_000_000, 1, 96))), name = "backup-snapshots")
    @Test fun licences() = topic(Topic.Licences, fresh)

    /** A sentence opens in its place and closes again, and can turn round on the way. */
    @Test fun aSentenceOpens() {
        shoot("sentence-0") { JarvisTheme { InTheRoom { SettingsScreen(quiet, AlarmNeeds(), SettingsCalls()) } } }
        compose.onNodeWithContentDescription("I don’t listen for my name.").performClick()
        for (i in 1..5) save("sentence-$i", 80)
        save("sentence-6", 700)
        compose.onNodeWithText("Listen for my name (6\u00A0MB)").assertIsDisplayed()
        compose.onNodeWithText("Back").performClick()
        for (i in 1..3) save("sentence-back-$i", 80)
        save("sentence-back-4", 600)
        compose.onNodeWithText("Listen for my name (6\u00A0MB)").assertDoesNotExist()
    }

    /** Being called can be switched off again, also on a phone that follows the website. */
    @Test fun listeningForTheNameCanBeSwitchedOff() {
        val changed = mutableListOf<CallChoices>()
        val state = quiet.copy(callsHere = true, calls = CallChoices(on = true), sharing = shared.copy(onSite = true))
        shoot("calls-on") { JarvisTheme { InTheRoom { SettingsScreen(state, AlarmNeeds(), SettingsCalls(call = CallCalls(change = { changed += it }))) } } }
        compose.onNodeWithContentDescription("I listen for my name.").assertIsDisplayed().performClick()
        save("calls-on-open", 700)
        // The other one is about the locked phone.
        compose.onAllNodesWithText("Don’t listen")[0].performClick()
        org.junit.Assert.assertEquals(listOf(false), changed.map { it.on })
    }

    /** The word that is touched in the menu goes along and becomes the name of the place. */
    @Test fun aWordTravels() {
        var path by mutableStateOf(listOf("menu"))
        shoot("journey-0") {
            JarvisTheme {
                InTheRoom {
                    Journey(path, true, {}) { place ->
                        if (place == "menu") MenuScreen(emptyMap(), MenuCalls(open = { path = path + it.name }))
                        else SettingsScreen(quiet, AlarmNeeds(), SettingsCalls(back = { path = listOf("menu") }))
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("Settings").performClick()
        for (i in 1..6) save("journey-$i", 90)
        save("journey-7", 900)
        compose.onNodeWithText("Back").performClick()
        for (i in 1..3) save("journey-back-$i", 90)
        save("journey-back-4", 900)
        compose.onNodeWithText("Memories").assertIsDisplayed()
    }

    private val pictured = listOf(
        Examples.entry("Show me the slope of x³ − 3x", "Here it is.", 1), Examples.entry("Plot x squared minus 3", "Here it is.", 2).copy(picture = exactPicture("Plot x squared minus 3")),
        Examples.entry("Plot arcsin x", "Here it is.", 3).copy(picture = exactPicture("Plot arcsin x")),
    )
    @Test fun pictures() = both("pictures") { PicturesScreen(pictured, { it.picture?.let(::readPicture) }, {}, opened = 2) }
    @Test fun noPictures() = both("pictures-none", alsoLight = false) { PicturesScreen(emptyList(), { null }, {}) }

    private val hour = 3_600_000L
    @Test fun alarms() = both("alarms") {
        val at = Examples.now
        AlarmsScreen(
            listOf(
                Examples.alert(AlertKind.Timer, "Pasta").copy(dueMs = at + 252_000), Examples.alert(AlertKind.Reminder, "Take the bins out", 2).copy(dueMs = at + 3 * hour),
                Examples.alert(AlertKind.Alarm, id = 3).copy(dueMs = at + 17 * hour), Examples.alert(AlertKind.Reminder, "Call Sam about the tickets for the concert on Saturday", 4).copy(dueMs = at + 70 * hour),
            ), null, {}, {}, { at },
        )
    }
    @Test fun noAlarms() = both("alarms-none", alsoLight = false) { AlarmsScreen(emptyList(), null, {}, {}) }
    @Test fun voiceToChoose() = both("voice") { VoiceScreen(ChosenVoice.Plato, true, "Speaking 5 times as fast as it talks.", false, VoiceCalls()) }
    @Test fun voiceBefore() = both("voice-before-download", alsoLight = false) { VoiceScreen(ChosenVoice.Brahma, false, null, false, VoiceCalls()) }
    @Test @Config(qualifiers = SMALL) fun smallVoice() = both("voice-small-large-text", textScale = 2f, alsoLight = false) { VoiceScreen(ChosenVoice.Iris, false, null, false, VoiceCalls()) }

    private val shared = SharingState(
        "https://jarvis-memory.vercel.app/mcp",
        guests = listOf(Guest("a", "Claude", true, System.currentTimeMillis() - 7_200_000), Guest("b", "A reader", false)),
    )
    @Test @Config(qualifiers = TALL) fun sharingOff() = topic(Topic.Sharing, fresh, name = "sharing-off", light = true)
    @Test @Config(qualifiers = TALL) fun sharingOn() = topic(Topic.Sharing, quiet.copy(sharing = shared), name = "sharing-on", light = true)
    @Test @Config(qualifiers = TALL) fun sharingOnSite() = topic(Topic.Sharing, quiet.copy(sharing = shared.copy(onSite = true)), name = "sharing-on-site", light = true)
    @Test @Config(qualifiers = TALL) fun sharingAsked() = topic(
        Topic.Sharing,
        quiet.copy(
            sharing = shared.copy(
                asked = listOf(
                    Asked(Request("1", "a", null, "", "Claude", 1), Note("a", "The party is on 4 March", 1, 1)),
                    Asked(Request("2", "b", "My sister Priya is allergic to peanuts", "", "Claude", 2), Note("b", "My sister Priya is allergic to nuts", 1, 1, fact = true)),
                ),
            ),
        ),
        name = "sharing-asked", light = true,
    )
    @Test @Config(qualifiers = TALL) fun sharingMany() = topic(
        Topic.Sharing, quiet.copy(sharing = shared.copy(asked = listOf("The party is on 4 March", "Buy candles", "Order a lemon cake", "Ask Maya about music", "Book the hall", "Send the invitations")
            .mapIndexed { index, text -> Asked(Request("$index", "$index", null, "", "Claude", 1), Note("$index", text, 1, 1)) })),
        name = "sharing-many", light = true,
    )
    @Test @Config(qualifiers = TALL) fun sharingKey() = topic(Topic.Sharing, fresh.copy(sharing = shared.copy(newKey = NewKey("Claude", "made-up"))), name = "sharing-key")

    @Test fun settingsMessage() {
        var state by mutableStateOf(SettingsState(hearing = true))
        both("settings-before", alsoLight = false) { SettingsScreen(state, AlarmNeeds(), SettingsCalls()) }
        state = state.copy(message = "Saraswati can listen now. Tap Talk in the chat.")
        Snapshot.sendApplyNotifications()
        save("settings-message", 600)
    }
    @Test @Config(qualifiers = SMALL) fun smallSettings() = both("settings-small-large-text", textScale = 2f, alsoLight = false) {
        SettingsScreen(SettingsState(hearing = true), AlarmNeeds(), SettingsCalls())
    }

    @Test fun learnedPages() = both("learned") {
        val at = 1_798_000_000_000
        LearnedScreen(
            LearnedState(
                listOf(
                    LearnedPage(1, "Quantum computing", "Wikipedia", "https://en.wikipedia.org/wiki/Quantum_computing", at),
                    LearnedPage(2, "Asthma", "MedlinePlus.gov", "https://medlineplus.gov/asthma.html", at),
                    LearnedPage(3, "Get help with your student loan repayments if you live abroad", "GOV.UK", "https://www.gov.uk/student-loan", at),
                ),
            ), {}, {}, {}, {},
        )
    }

    private val kept = NoteMap(
        listOf(
            Note("0", "Your cat is called Biscuit.", 0, 0, fact = true), Note("1", "You are allergic to penicillin.", 0, 0, fact = true),
            Note("2", "Your sister Maya lives in Leeds, and her birthday is on 4 March.", 0, 0, fact = true),
            Note("3", "Ideas for Maya’s birthday: a day at the Royal Armouries, then supper by the canal.", 0, 0),
            Note("4", "Bayes’ theorem turns P(B|A) into P(A|B). The starting odds matter as much as the evidence.", 0, 0),
            Note("5", "A tide has two bulges, because the Moon pulls harder on the near side than on the far side.", 0, 0, byJarvis = true),
        ),
        listOf("2" to "3"),
    )
    private val brain = MemoryState(kept, found = kept.notes.asReversed())
    private val list = brain.copy(view = MemoryView.List)

    /** The brain hangs in the dark. */
    private fun dark(name: String, textScale: Float = 1f, content: @Composable () -> Unit) =
        shoot(name, textScale = textScale) { JarvisTheme { InTheRoom(content = content) } }

    @Test fun memoryBrain() = dark("memory-brain") { MemoryScreen(brain, MemoryCalls()) }
    @Test fun memoryBrainOpen() = dark("memory-brain-open") { MemoryScreen(brain, MemoryCalls(), opened = "2") }
    @Test fun noMemories() = dark("memory-none") { MemoryScreen(MemoryState(NoteMap()), MemoryCalls()) }
    @Test fun memoryList() = both("memory-list") { MemoryScreen(list, MemoryCalls()) }
    @Test fun memoryListOpen() = both("memory-list-open") { MemoryScreen(list, MemoryCalls(), opened = "3") }

    /** With what Jarvis sorts by himself, a tag and a file. */
    private val sorted = kept.copy(
        notes = kept.notes + Note("6", "Supply falls when a price ceiling lies below the market price. #revision", 0, 0) +
            Note("7", "Inflation is a rise in what things cost. ".repeat(120), 0, 0, title = "Economics lecture 3", file = NoteFile.PDF),
        links = kept.links + listOf("6" to "7"), made = setOf("6" to "7"),
        topics = listOf(
            MemoryTopic("t", "Maya’s birthday", "Your sister Maya lives in Leeds. You have ideas for the Royal Armouries and supper by the canal.", listOf("2", "3")),
            MemoryTopic("u", "Prices and inflation", "", listOf("6", "7")),
        ),
    )
    private val full = MemoryState(sorted, found = sorted.notes.asReversed())
    @Test fun memorySorted() = both("memory-sorted") { MemoryScreen(full.copy(view = MemoryView.List), MemoryCalls()) }
    @Test fun memoryFile() = dark("memory-file") { MemoryScreen(full, MemoryCalls(), opened = "7") }
    @Test fun memoryTopics() = dark("memory-topics") { MemoryScreen(full, MemoryCalls(), sheet = MemorySheet.Topics()) }
    @Test fun memoryTopic() = dark("memory-topic") { MemoryScreen(full, MemoryCalls(), sheet = MemorySheet.Topics("t")) }
    private val shelved = full.copy(map = sorted.copy(shelves = listOf(
        Shelf("p", PEOPLE, members = emptyList(), kind = ShelfKind.PEOPLE), Shelf("m", "Maya", "p", true, listOf("2", "3"), kind = ShelfKind.PEOPLE),
        Shelf("j", PROJECTS, kind = ShelfKind.PROJECTS), Shelf("e", "Economics essay", "j", false, listOf("6", "7"), setOf("6"), ShelfKind.PROJECTS),
        Shelf("r", "Recipes"),
    )))
    @Test fun memoryBrainSorted() = dark("memory-brain-sorted") { MemoryScreen(shelved, MemoryCalls()) }
    @Test fun memoryShelves() = both("memory-shelves") { MemoryScreen(shelved, MemoryCalls(), sheet = ShelfSheet.Open()) }
    private val travelled = shelved.copy(map = shelved.map!!.let { map -> map.copy(
        notes = map.notes + listOf(
            Note("l1", "British Museum is in London, United Kingdom.", ago(3), ago(3), byJarvis = true, title = "British Museum"), Note("l2", "I don’t know yet where Dishoom is.", ago(2), ago(2), byJarvis = true, title = "Dishoom"),
            Note("l3", "Price elasticity of demand compares two percentages", ago(1), ago(1)),
        ),
        shelves = map.shelves + listOf(
            Shelf("u", EDUCATION, kind = ShelfKind.EDUCATION), Shelf("mi", "Microeconomics", "u", true, kind = ShelfKind.EDUCATION), Shelf("el", "Elasticity", "mi", true, listOf("l3"), kind = ShelfKind.EDUCATION),
            Shelf("pl", PLACES, members = listOf("l2"), kind = ShelfKind.PLACES), Shelf("uk", "United Kingdom", "pl", true, kind = ShelfKind.PLACES), Shelf("lo", "London", "uk", true, listOf("l1"), kind = ShelfKind.PLACES),
        ),
    ) })
    @Test fun memoryDeciding() = both("memory-deciding") {
        val map = travelled.map!!
        MemoryScreen(travelled.copy(map = map.copy(shelves = map.shelves + Shelf("st", "Statistics", "u", kind = ShelfKind.EDUCATION), undecided = mapOf("l3" to listOf("mi", "st")))), MemoryCalls(), sheet = ShelfSheet.Open())
    }
    @Test fun memoryAllShelves() = both("memory-all-shelves") { MemoryScreen(travelled, MemoryCalls(), sheet = ShelfSheet.Open()) }
    @Test fun memoryPlaces() = both("memory-places") { MemoryScreen(travelled, MemoryCalls(), sheet = ShelfSheet.Open("pl")) }
    @Test fun memoryCity() = dark("memory-city") { MemoryScreen(travelled, MemoryCalls(), sheet = ShelfSheet.Open("lo")) }
    @Test fun memoryModule() = dark("memory-module") { MemoryScreen(travelled, MemoryCalls(), sheet = ShelfSheet.Open("mi")) }
    @Test fun memoryShelf() = dark("memory-shelf") { MemoryScreen(shelved, MemoryCalls(), sheet = ShelfSheet.Open("e")) }
    @Test fun memoryPlacing() = dark("memory-placing") { MemoryScreen(shelved, MemoryCalls(), sheet = ShelfSheet.Placing("6")) }
    @Test fun memoryNewShelf() = dark("memory-new-shelf") { MemoryScreen(shelved, MemoryCalls(), sheet = ShelfSheet.New("j")) }
    @Test fun memoryMovingShelf() = dark("memory-move-shelf") { MemoryScreen(shelved, MemoryCalls(), sheet = ShelfSheet.Moving("e")) }
    @Test fun memoryFillingShelf() = dark("memory-fill-shelf") { MemoryScreen(shelved, MemoryCalls(), sheet = ShelfSheet.Filling("r")) }
    private val busy = java.time.LocalDate.now().let { day ->
        shelved.map!!.let { map ->
            shelved.copy(map = map.copy(
                notes = map.notes + Note("8", "- [ ] Read chapter two 📅 ${day.minusDays(1)}\n- [ ] Call the dentist 📅 $day 17:00\n- [/] Write the introduction\n- [ ] Water the plants 🔁 every week 📅 ${day.plusDays(3)}\n- [ ] Find three sources\n- [x] Choose a title", ago(1), ago(1), title = "Economics essay: to do") +
                    Note("9", "Maya's birthday is on ${day.plusDays(5).let { "${it.dayOfMonth} ${it.month.name.lowercase()}" }} 2001. Tom's birthday is on 3 may.", ago(2), ago(2)),
                shelves = map.shelves.map { if (it.id == "e") it.copy(members = it.members + "8", goal = "Hand in 2,000 words on price ceilings", due = day.plusDays(20).toString()) else it },
            ))
        }
    }
    private val uploads = FilesState(all = OwnFiles(listOf(
        OwnFile("a", "Spending 2026.csv", "text/csv", 48_200, ago(0)), OwnFile("b", "Tenancy agreement.pdf", "application/pdf", 2_300_000, ago(2)), OwnFile("c", "Summer in Lisbon.mp4", "video/mp4", 74_000_000, ago(9)),
    ), 76_348_200, 3_000_000_000, 100_000_000))
    private fun files(name: String, state: FilesState) = both(name) { MemoryScreen(shelved, MemoryCalls(), sheet = FileSheet, files = state) }
    @Test fun memoryFiles() = files("memory-files", uploads)
    @Test fun memoryFilesAsked() = files("memory-files-asked", uploads.copy(picked = listOf(PickedFile(android.net.Uri.EMPTY, "Payslip March.pdf", 180_000), PickedFile(android.net.Uri.EMPTY, "Holiday.jpg", 3_400_000))))
    @Test fun memoryFilesMoving() = files("memory-files-moving", uploads.copy(moving = MovingFile("Holiday.jpg", true, 0.4f, 2, 2)))
    @Test fun memoryTasks() = both("memory-tasks") { MemoryScreen(busy, MemoryCalls(), sheet = TaskSheet.All()) }
    @Test fun memoryBoard() = both("memory-board") { MemoryScreen(busy, MemoryCalls(), sheet = TaskSheet.All(TaskView.Board)) }
    @Test fun memoryCalendar() = both("memory-calendar") { MemoryScreen(busy, MemoryCalls(), sheet = TaskSheet.All(TaskView.Calendar)) }
    @Test fun memoryDay() = dark("memory-day") { MemoryScreen(busy, MemoryCalls(), sheet = TaskSheet.Day(java.time.LocalDate.now())) }
    @Test fun memoryTask() = dark("memory-task") { MemoryScreen(busy, MemoryCalls(), sheet = TaskSheet.One(busy.map!!.tasks()[1], TaskSheet.All())) }
    @Test fun memoryProjects() = dark("memory-projects") { MemoryScreen(busy, MemoryCalls(), sheet = TaskSheet.Projects) }
    @Test fun memoryProject() = dark("memory-project") { MemoryScreen(busy, MemoryCalls(), sheet = ShelfSheet.Open("e")) }
    @Test fun memoryPlan() = dark("memory-plan") { MemoryScreen(busy, MemoryCalls(), sheet = TaskSheet.Planning("e")) }
    @Test fun memoryPeople() = dark("memory-people") { MemoryScreen(busy, MemoryCalls(), sheet = ShelfSheet.Open("p")) }
    @Test @Config(qualifiers = SMALL) fun smallBoard() = dark("memory-board-small-large-text", textScale = 2f) { MemoryScreen(busy, MemoryCalls(), sheet = TaskSheet.All(TaskView.Board)) }
    @Test @Config(qualifiers = SMALL) fun smallCalendar() = dark("memory-calendar-small-large-text", textScale = 2f) { MemoryScreen(busy, MemoryCalls(), sheet = TaskSheet.All(TaskView.Calendar)) }
    private val measured = NoteMap(listOf(
        Note("w", (1..12).joinToString("\n") { "- 2026-11-%02d: %.1f kg".format(java.util.Locale.ROOT, it * 2, 74.6 - it * 0.2) }, 1, 1, title = "Tracking: weight"), Note("s", "- 2026-12-01: 7 hours", 2, 2, title = "Tracking: sleep"),
        Note("d", "# Book: The Dispossessed\n\n**By:** Ursula Le Guin\n**Rating:** 9", 3, 3), Note("e", "# Book: Emma\n\n**By:** Jane Austen\n**Rating:** 7", 4, 4),
        Note("t", "# What I read\n\n```table\nmy books with by and rating sorted by rating highest first\n```", 5, 5),
    ))
    @Test fun memoryNumbers() = both("memory-numbers") { MemoryScreen(MemoryState(measured), MemoryCalls(), sheet = NumberSheet()) }
    @Test fun memoryNumber() = both("memory-number") { MemoryScreen(MemoryState(measured), MemoryCalls(), sheet = NumberSheet("Weight")) }
    @Test fun memoryLiveTable() = both("memory-live-table") { MemoryScreen(MemoryState(measured), MemoryCalls(), opened = "t") }
    private val told = "So I went to see the flat on Mill Road today. It has two bedrooms and a balcony, and the rent is 1,150 a month."
    @Test fun memoryScribe() = both("memory-scribe") { MemoryScreen(full.copy(scribe = Scribing(told)), MemoryCalls(), sheet = LongSheet.Scribe) }
    @Test fun memoryScribeListens() = dark("memory-scribe-listens") { MemoryScreen(full.copy(scribe = Scribing(told, "And the agent said", listens = true)), MemoryCalls(), sheet = LongSheet.Scribe) }
    @Test fun memoryScribeTidies() = dark("memory-scribe-tidies") { MemoryScreen(full.copy(scribe = Scribing(told, done = 0.4f)), MemoryCalls(), sheet = LongSheet.Scribe) }
    @Test fun memoryScribed() = dark("memory-scribed") { MemoryScreen(full.copy(scribe = Scribing(told, tidy = "# The flat on Mill Road\n\n- Two bedrooms and a balcony\n- The rent is 1,150 a month\n\n## To do\n- [ ] Call Priya")), MemoryCalls(), sheet = LongSheet.Scribe) }
    @Test fun memoryBlanks() = both("memory-blanks") { MemoryScreen(full, MemoryCalls(), sheet = LongSheet.Blanks(TEMPLATES.first())) }
    private val long = Note("l", "# Camping\n\n## What to pack\nTent, stove, map\n\n## The way\nTake the B4391 past the lake", 9, 9)
    @Test fun memorySplitting() = both("memory-splitting") { MemoryScreen(MemoryState(NoteMap(listOf(long))), MemoryCalls(), sheet = LongSheet.Splitting("l")) }
    private val paper = Note("pdf", "Limits are unique. ".repeat(20), 9, 9, title = "Paper", file = NoteFile.PDF)
    private val pages = object : Leaves {
        override val count = 12
        override suspend fun picture(page: Int, width: Int): Bitmap = Bitmap.createBitmap(width, width * 14 / 10, Bitmap.Config.ARGB_8888).also { sheet ->
            sheet.eraseColor(android.graphics.Color.WHITE)
            for (word in words(page)) android.graphics.Canvas(sheet).drawText(word.text, word.spot.left * sheet.width, word.spot.bottom * sheet.height - 8, android.graphics.Paint().apply { textSize = width / 24f })
        }
        override suspend fun words(page: Int) = "A sequence has at most one limit . If it had two , its later terms would lie near both .".split(' ').mapIndexed { at, word -> PageWord(word, Spot(0.1f + at % 5 * 0.16f, 0.2f + at / 5 * 0.05f, 0.24f + at % 5 * 0.16f, 0.24f + at / 5 * 0.05f)) }
        override suspend fun read(page: Int, box: Spot, fetch: Boolean, fetched: (Float) -> Unit) = ""
        override fun close() = Unit
    }
    @Test fun memoryPdf() = both("memory-pdf") {
        val place = PdfPlace(1, listOf(Spot(0.1f, 0.2f, 0.88f, 0.24f)))
        MemoryScreen(MemoryState(NoteMap(listOf(paper, Note("m", highlight(paper, place, "A sequence has at most"), 10, 10)))), MemoryCalls(pdf = PdfCalls({ pages })), sheet = Viewing("pdf", PdfPlace(1, listOf(Spot(0.1f, 0.3f, 0.5f, 0.34f)))))
    }
    private val drawn = Sketch(
        listOf(
            SketchMark.Figure(Form.Arrow, Dot(0.12f, 0.6f), Dot(0.12f, 0.08f), 0, 0.006f), SketchMark.Figure(Form.Arrow, Dot(0.12f, 0.6f), Dot(0.9f, 0.6f), 0, 0.006f),
            SketchMark.Pen((0..20).map { Dot(0.2f + it * 0.03f, 0.5f - it * it * 0.0009f) }, 1, 0.01f), SketchMark.Figure(Form.Line, Dot(0.2f, 0.15f), Dot(0.8f, 0.52f), 2, 0.01f),
            SketchMark.Figure(Form.Oval, Dot(0.47f, 0.28f), Dot(0.57f, 0.38f), 4, 0.006f), SketchMark.Words("Supply", Dot(0.7f, 0.06f), 0.05f, 1), SketchMark.Words("Demand", Dot(0.66f, 0.42f), 0.05f, 2),
        ), 0.7f,
    )
    private val sketching = MemoryCalls(sketches = SketchCalls({ drawn }))
    @Test fun memorySketch() = both("memory-sketch") { MemoryScreen(MemoryState(NoteMap(listOf(Note("s", "# Prices\n${sketchMark("0a1b2c3d", "Supply, Demand")}\nWhere they cross", 1, 1)))), sketching, opened = "s") }
    @Test fun memorySketchPad() = both("memory-sketch-pad") { SketchPad(drawn, {}, {}) }
    @Test fun memoryPictureReader() = dark("memory-picture-reader") { MemoryScreen(full.copy(picture = NewPicture(Uri.EMPTY, "Receipt", "", canRead = true)), MemoryCalls()) }
    @Test fun memoryPictureFetching() = dark("memory-picture-fetching") { MemoryScreen(full.copy(picture = NewPicture(Uri.EMPTY, "Receipt", "", canRead = true, fetched = 0.6f)), MemoryCalls()) }
    @Test fun memoryDisputed() = both("memory-disputed") {
        MemoryScreen(shelved.copy(disputed = Disputed("The dentist is on Tuesday", listOf(LinkedNotes.Against(Note("x", "The dentist is on Friday", ago(12), ago(12)), "The dentist is on Friday")))), MemoryCalls())
    }
    @Test @Config(qualifiers = SMALL) fun smallShelf() = dark("memory-shelf-small-large-text", textScale = 2f) { MemoryScreen(shelved, MemoryCalls(), sheet = ShelfSheet.Open("e")) }

    private val looked = NoteMap(
        listOf(
            Note("a", "Sketch for a garden bench made of the old floorboards", ago(7), ago(7)), Note("b", "Bees find home by the sun and by landmarks", ago(3), ago(3)),
            Note("c", "Why do I sleep badly on Sundays?", ago(2), ago(2)), Note("d", "I've decided to give up coffee after noon", ago(40), ago(40)),
            Note("e", "The dentist is on 3 May at the clinic", ago(12), ago(12)), Note("f", "The dentist is on 5 May at the clinic", ago(1), ago(1)),
            Note("g", "I work at the library", ago(300), ago(300), fact = true), Note("h", "My sister Maya is allergic to nuts", ago(80), ago(80), fact = true),
        ),
        links = listOf("c" to "d", "e" to "f"),
    ).let { map -> MemoryState(map, found = map.notes.asReversed(), back = map.lookBack(java.time.ZonedDateTime.now())) }
    private fun ago(days: Long) = System.currentTimeMillis() - days * 86_400_000

    @Test fun memoryWays() = both("memory-ways") { MemoryScreen(looked.copy(view = MemoryView.List), MemoryCalls()) }
    @Test fun memoryLookBack() = both("memory-look-back") { MemoryScreen(looked, MemoryCalls(), sheet = MemorySheet.LookingBack) }
    @Test fun memoryLookBackEmpty() = dark("memory-look-back-none") { MemoryScreen(MemoryState(NoteMap(), back = LookBack()), MemoryCalls(), sheet = MemorySheet.LookingBack) }
    @Test fun memoryLookBackWhole() = dark("memory-look-back-whole") { Column(Modifier.verticalScroll(rememberScrollState(900))) { LookingBack(looked.back!!, LookCalls()) } }
    @Test @Config(qualifiers = SMALL) fun smallLookBack() = dark("memory-look-back-small-large-text", textScale = 2f) { MemoryScreen(looked, MemoryCalls(), sheet = MemorySheet.LookingBack) }
    @Test fun memoryUndo() = dark("memory-undo") { MemoryScreen(full, MemoryCalls(), sheet = MemorySheet.Linking("7")) }
    @Test fun memoryPicture() = dark("memory-picture") { MemoryScreen(full.copy(picture = NewPicture(Uri.EMPTY, "Notes", "Board: supply and demand. A graph with two crossing lines.")), MemoryCalls()) }
    @Test @Config(qualifiers = SMALL) fun smallSorted() = dark("memory-file-small-large-text", textScale = 2f) { MemoryScreen(full, MemoryCalls(), opened = "7") }

    private val written = Note(
        "9", "# Camping in June\nWe leave **early** on *Friday*, before the traffic.\n\n## To pack\n- [x] tent\n- [ ] sleeping bags for everyone, and the two spare ones from the loft\n- [ ] stove\n\n## What it costs\n" +
            "| What | Who pays | Cost |\n| --- | --- | --- |\n| Pitch | Sam | £48 |\n| Food | everyone | **£60** |\n\n1. Book the pitch\n2. Ask about dogs\n  - and about fires\n\n> Bring a coat, even in June.", 0, 0,
    )
    private val shaped = brain.copy(map = kept.copy(notes = kept.notes + written), found = (kept.notes + written).asReversed(), templates = listOf(Template("Recipe", "# {date}\n- [ ] Flour")), earlier = "9" to listOf(Earlier(1_796_000_000_000, null, "# Camping in May\nWe leave late.")))

    private val woven = NoteMap(
        listOf(
            Note("1", "# Rome\nFour days in May.", 0, 0), Note("2", "# Packing\nFor [[Rome]] and later [[Oslo]]:\n- [ ] the **[[Rome|guide book]]**\n- [x] tickets", 0, 0), Note("3", "Ask Priya whether she has been to Rome", 0, 0),
            Note("4", "https://example.com/rome\n\n## What to see\nThe hills, on foot.\n\n- The Forum\n- The Pantheon", 0, 0, title = "Three days in Rome", file = NoteFile.TEXT),
        ),
        listOf("1" to "2"),
    )
    @Test fun memoryInnerLinks() = both("memory-inner-links") { MemoryScreen(MemoryState(woven, view = MemoryView.List, found = woven.notes), MemoryCalls(), opened = "2") }
    @Test fun memoryWebPage() = dark("memory-web-page") { MemoryScreen(MemoryState(woven), MemoryCalls(), opened = "4") }
    @Test fun memoryMentions() = dark("memory-mentions") { MemoryScreen(MemoryState(woven, mentions = "1" to woven.mentionsOf(woven.notes[0])), MemoryCalls(), sheet = MemorySheet.Mentions("1")) }

    @Test fun memoryShaped() = dark("memory-shaped") { MemoryScreen(shaped, MemoryCalls(), opened = "9") }
    @Test fun memoryShapedList() = both("memory-shaped-list") { MemoryScreen(shaped.copy(view = MemoryView.List), MemoryCalls(), opened = "9") }
    @Test fun memoryWriting() = dark("memory-writing") { MemoryScreen(shaped, MemoryCalls(), sheet = MemorySheet.Writing) }
    @Test fun memoryChangingShaped() = dark("memory-change-shaped") { MemoryScreen(shaped, MemoryCalls(), opened = "9", sheet = MemorySheet.Changing(written)) }
    @Test fun memoryReading() = dark("memory-reading") { MemoryScreen(shaped, MemoryCalls(), opened = "9", sheet = MemorySheet.Reading("9")) }
    @Test fun memoryBefore() = dark("memory-before") { MemoryScreen(shaped, MemoryCalls(), opened = "9", sheet = MemorySheet.Before("9")) }
    @Test fun memoryNewTemplate() = dark("memory-template") { MemoryScreen(shaped, MemoryCalls(), sheet = MemorySheet.NewTemplate(written.text, "Camping")) }
    @Test fun memoryTemplates() = dark("memory-templates") { MemoryScreen(shaped, MemoryCalls(), sheet = MemorySheet.OwnTemplates) }
    @Test @Config(qualifiers = SMALL) fun smallShaped() = dark("memory-shaped-small-large-text", textScale = 2f) { MemoryScreen(shaped, MemoryCalls(), opened = "9") }
    @Test fun memoryLinks() = dark("memory-links") { MemoryScreen(brain, MemoryCalls(), opened = "3", sheet = MemorySheet.Linking("3")) }
    @Test fun memoryChanging() = dark("memory-change") { MemoryScreen(brain, MemoryCalls(), opened = "4", sheet = MemorySheet.Changing(kept.notes[4])) }
    @Test @Config(qualifiers = SMALL) fun smallMemory() = dark("memory-small-large-text", textScale = 2f) { MemoryScreen(brain, MemoryCalls(), opened = "4") }
    @Test @Config(qualifiers = WIDE) fun wideMemory() = dark("memory-wide") { MemoryScreen(brain, MemoryCalls(), opened = "3") }

    private fun alarm(name: String, dark: Boolean, vararg alerts: Alert) = shoot(name, dark, afterMs = 200) {
        AndroidView(
            { context ->
                val night = Configuration(context.resources.configuration).apply {
                    uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                }
                AlertView(context.createConfigurationContext(night)).apply { show(alerts.toList()) }
            },
            Modifier.fillMaxSize(),
        )
    }

    private val four = arrayOf(
        Examples.alert(AlertKind.Reminder, "Take the bins out", 1), Examples.alert(AlertKind.Timer, "Pasta", 2),
        Examples.alert(AlertKind.Alarm, "Leave for the station", 3), Examples.alert(AlertKind.Reminder, "Ring the dentist about Thursday", 4),
    )

    @Test fun alarmTimer() = alarm("alarm", false, Examples.alert(AlertKind.Timer))
    @Test fun alarmReminder() = alarm("alarm-reminder-dark", true, Examples.alert(AlertKind.Reminder, "Take the bins out"))
    @Test fun alarmFour() = alarm("alarm-four", false, *four)
    @Test @Config(qualifiers = WIDE) fun alarmWide() = alarm("alarm-wide", true, four[2])
    @Test @Config(qualifiers = SMALL) fun alarmSmall() = alarm("alarm-small", false, four[2])

    @Test fun icon() = both("icon", alsoLight = false) {
        AndroidView({ context ->
            ImageView(context).apply { setImageDrawable(context.getDrawable(R.drawable.jarvis_icon)); setPadding(200, 200, 200, 200) }
        }, Modifier.fillMaxSize())
    }
}
