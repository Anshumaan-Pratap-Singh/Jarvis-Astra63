package dev.jarvis.astra63

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.lifecycleScope
import dev.jarvis.astra63.actions.AlarmsRoute
import dev.jarvis.astra63.actions.detail
import dev.jarvis.astra63.chat.ChatRoute
import dev.jarvis.astra63.chat.MenuCalls
import dev.jarvis.astra63.chat.MenuScreen
import dev.jarvis.astra63.chat.PicturesScreen
import dev.jarvis.astra63.core.learning.Learned
import dev.jarvis.astra63.core.visual.readPicture
import dev.jarvis.astra63.hearing.CallService
import dev.jarvis.astra63.images.PhoneKeeping
import dev.jarvis.astra63.look.VoiceCalls
import dev.jarvis.astra63.look.VoiceScreen
import dev.jarvis.astra63.look.FaceStage
import dev.jarvis.astra63.look.FrameCount
import dev.jarvis.astra63.look.JarvisTheme
import dev.jarvis.astra63.look.Journey
import dev.jarvis.astra63.look.Living
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.Room
import dev.jarvis.astra63.look.World
import dev.jarvis.astra63.look.calm
import dev.jarvis.astra63.look.figure.light
import dev.jarvis.astra63.look.his
import dev.jarvis.astra63.look.room
import dev.jarvis.astra63.opening.Opening
import dev.jarvis.astra63.settings.LearnedRoute
import dev.jarvis.astra63.settings.LearnedViewModel
import dev.jarvis.astra63.settings.MemoryRoute
import dev.jarvis.astra63.settings.MemoryViewModel
import dev.jarvis.astra63.settings.ModelCalls
import dev.jarvis.astra63.settings.ModelsScreen
import dev.jarvis.astra63.settings.SettingsRoute
import dev.jarvis.astra63.speed.SpeedLog
import dev.jarvis.astra63.speed.SpeedScreen
import dev.jarvis.astra63.speed.SpeedState
import dev.jarvis.astra63.speed.SpeedTest
import dev.jarvis.astra63.speed.Stop
import dev.jarvis.astra63.speed.Testing
import dev.jarvis.astra63.visual.LocalCinema
import dev.jarvis.astra63.visual.LocalKeeping
import dev.jarvis.astra63.visual.watch
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The places that the owner can be in. */
private enum class Screen { Chat, Menu, Models, Settings, Memories, Learned, Pictures, Alarms, Voice, Speed }

/** The second name of [MainActivity] in the manifest, for what the owner shares to keep it. */
private const val KEEPS = ".SaveToMemories"

/** The third, for files that the owner shares to upload them. */
private const val UPLOADS = ".UploadFiles"

class MainActivity : ComponentActivity() {
    private val setup by lazy { (application as JarvisApp).setup }
    private val chat by lazy { (application as JarvisApp).chat }
    private val settings by lazy { (application as JarvisApp).settings }
    private val memories by viewModels<MemoryViewModel>()
    private val learned by viewModels<LearnedViewModel>()

    /** He keeps everything that he is made of while the owner visits other screens. */
    private val stage by lazy { FaceStage(this, { maxOf(chat.loudness(it), tester?.loudness ?: 0f) }, chat::mouth) }

    /** What the owner wanted when he opened Jarvis, until the main screen has done it. */
    private var wanted by mutableStateOf<Opening?>(null)

    /** How far the speed test is, and what it found. */
    private var speed by mutableStateOf(SpeedState())
    private var testing: Job? = null

    /** The speed test while it runs. */
    @Volatile private var tester: SpeedTest? = null
    private val speedLog by lazy { SpeedLog(File(filesDir, "speed.json")) }

    /** Shows the memories, where a page that was shared is being saved. */
    private var keeps by mutableIntStateOf(0)

    /** Goes back to the main screen, whatever was open. */
    private var home by mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent) {
        // Opened again from the list of recent apps, which repeats the last request.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (intent.component?.className?.endsWith(UPLOADS) == true) {
            val files = if (intent.action == Intent.ACTION_SEND_MULTIPLE) IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            // They only wait there for the owner's yes.
            if (files.isNotEmpty()) {
                memories.files.pick(files)
                keeps++
            }
            return
        }
        if (intent.action == Intent.ACTION_SEND) {
            val file = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (intent.component?.className?.endsWith(KEEPS) == true) {
                if (!text.isNullOrBlank()) {
                    memories.save(text, intent.getStringExtra(Intent.EXTRA_SUBJECT))
                    keeps++
                }
                return
            }
            if (file != null) chat.attach(file) else if (!text.isNullOrBlank()) chat.attach(text)
            wanted = Opening.Type
            home++
        }
        Opening.from(intent)?.let {
            wanted = it
            home++
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val parts = (application as JarvisApp).parts
        chat.wake()
        val saved = parts.settings
        val asked = parts.looks.now
        dress(Persona.room(asked.value.his()))
        stage.looks(asked.value)
        if (savedInstanceState == null) take(intent)
        FrameCount.watch(window) { chat.state.value.busy }
        lifecycleScope.launch { chat.moves.collect(stage::perform) }
        setContent {
            val talk by chat.state.collectAsState()
            val looks by asked.collectAsState()
            val his = looks.his()
            val room = remember(his) { Persona.room(his) }
            LaunchedEffect(looks) { stage.looks(looks) }
            val state by setup.state.collectAsState()
            val extras by settings.state.collectAsState()
            // Where the owner came through, with the screen that is showing last.
            var path by rememberSaveable { mutableStateOf(listOf(Screen.Chat)) }
            val screen = path.last()
            // The memories have colours of their own while they are drawn as a brain.
            var theirs by remember { mutableStateOf<Room?>(null) }
            // There is less light where there is much to read.
            val here = theirs ?: if (screen == Screen.Chat) room else remember(room) { room.calm() }
            LaunchedEffect(here) { dress(here) }
            // The owner wants to see what was said before.
            var earlier by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(home) { if (home > 0) path = listOf(Screen.Chat) }
            LaunchedEffect(keeps) { if (keeps > 0) path = listOf(Screen.Chat, Screen.Memories) }
            // Whoever was called comes on, whatever the owner was looking at.
            LaunchedEffect(talk.called) { if (talk.called) path = listOf(Screen.Chat) }
            val tested = speed.doing != null
            LifecycleStartEffect(screen, tested) {
                // Nobody talks to him meanwhile, and a sound in the room mustn't make him answer.
                if (screen == Screen.Chat && !tested) chat.open()
                onStopOrDispose { chat.leave() }
            }
            val export = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri -> if (uri != null) setup.export(uri) }
            val draws = talk.tuning?.draws ?: extras.drawsOn
            LaunchedEffect(draws) { stage.drawsOn(draws) }
            LaunchedEffect(extras.detail) { stage.detail(extras.detail / 100f) }
            LaunchedEffect(extras.thinksOn) { chat.reload() }
            val working = state.operation != null || talk.busy || talk.tries || extras.busy || tested
            DisposableEffect(working) {
                if (working) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }
            val open = { next: Screen -> path = path + next }
            val back = { path = path.dropLast(1).ifEmpty { listOf(Screen.Chat) } }

            val findFastest = {
                chat.findFastest { draws, thinks ->
                    settings.setDrawsOn(draws)
                    if (thinks != null) settings.setThinksOn(thinks)
                }
                path = listOf(Screen.Chat)
            }
            val test = {
                testing?.cancel()
                testing = lifecycleScope.launch {
                    val runner = SpeedTest(this@MainActivity, stage, parts, speedLog, { extras.drawsOn }) { stop ->
                        path = when (stop) {
                            Stop.Home -> listOf(Screen.Chat)
                            Stop.Menu -> listOf(Screen.Chat, Screen.Menu)
                            Stop.Page -> listOf(Screen.Chat, Screen.Menu, Screen.Voice)
                            Stop.List -> listOf(Screen.Chat, Screen.Menu, Screen.Settings)
                            Stop.Memories -> listOf(Screen.Chat, Screen.Menu, Screen.Memories)
                        }
                    }
                    try {
                        tester = runner
                        speed = SpeedState(result = runner.run { speed = it })
                    } finally {
                        tester = null
                        if (speed.doing != null) speed = SpeedState()
                        path = listOf(Screen.Chat, Screen.Settings, Screen.Speed)
                    }
                }
            }
            val talkTo = { path = listOf(Screen.Chat) }

            val keeping = remember { PhoneKeeping(this, parts.images, lifecycleScope) }
            JarvisTheme(his = his) {
                CompositionLocalProvider(LocalKeeping provides keeping, LocalCinema provides parts.cinema) {
                    World(stage, here, watches = screen != Screen.Chat && !tested) {
                        Journey(path, canLeave = state.operation == null && !tested, back) { shown ->
                            when (shown) {
                                Screen.Chat -> ChatRoute(talk, chat, { open(Screen.Models) }, { open(Screen.Menu) }, { open(Screen.Settings) }, earlier, { earlier = false }, wanted) { wanted = null }
                                Screen.Menu -> {
                                    LaunchedEffect(Unit) { memories.open() }
                                    val kept by memories.state.collectAsState()
                                    val stands = buildMap {
                                        if (kept.map != null) put(Living.Memories, kept.notes.size.toString())
                                        if (talk.entries.isNotEmpty()) put(Living.Earlier, talk.entries.size.toString())
                                        put(Living.Models, talk.chosen?.name ?: "none yet")
                                    }
                                    MenuScreen(
                                        stands,
                                        MenuCalls(
                                            back,
                                            open = {
                                                when (it) {
                                                    Living.Memories -> open(Screen.Memories)
                                                    Living.Pictures -> open(Screen.Pictures)
                                                    Living.Earlier -> { earlier = true; talkTo() }
                                                    Living.Alarms -> open(Screen.Alarms)
                                                    Living.Voice -> open(Screen.Voice)
                                                    Living.Models -> open(Screen.Models)
                                                    Living.Settings -> open(Screen.Settings)
                                                }
                                            },
                                            talk = { wanted = Opening.Talk; talkTo() }, write = { wanted = Opening.Type; talkTo() },
                                        ),
                                    )
                                }
                                Screen.Models -> ModelsScreen(
                                    state,
                                    ModelCalls(
                                        setup::select, setup::download, setup::downloadAll, setup::delete, setup::cancel,
                                        setup::quickTest, setup::compare, setup::sustainedTest, { export.launch("jarvis-comparison.json") }, back, talkTo,
                                    ),
                                )
                                Screen.Settings -> SettingsRoute(settings, talk, chat::setSpeaks, chat::clear, { open(Screen.Memories) }, { open(Screen.Learned) }, findFastest, { open(Screen.Speed) }, back)
                                Screen.Speed -> {
                                    LaunchedEffect(tested) { if (!tested && speed.result == null) withContext(Dispatchers.IO) { speedLog.read() }?.let { speed = SpeedState(result = it) } }
                                    SpeedScreen(speed.result, test, back)
                                }
                                Screen.Pictures -> PicturesScreen(talk.entries, { it.picture?.let(::readPicture) }, back)
                                Screen.Alarms -> AlarmsRoute(back)
                                Screen.Voice -> VoiceScreen(
                                    extras.chosen, extras.moreVoices, extras.voice, extras.busy,
                                    VoiceCalls(back, settings::choose, settings::tryVoice, { parts.looks.reset(Persona.NAME) }, settings::installVoices),
                                )
                                Screen.Learned -> LearnedRoute(learned, back)
                                Screen.Memories -> MemoryRoute(memories, back, { file -> chat.attach(file); wanted = Opening.Type; home++ }) { theirs = it }
                            }
                        }
                        if (tested) Box(Modifier.fillMaxSize()) { Testing(speed) { testing?.cancel() } }
                        BackHandler(tested) { testing?.cancel() }
                    }
                }
            }
        }
    }

    /** What lies behind everything, and bars that can be read on it. */
    private fun dress(room: Room) {
        window.setBackgroundDrawable(ColorDrawable(room.field.ground.toArgb()))
        val clear = Color.TRANSPARENT
        val bars = if (room.field.dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
        enableEdgeToEdge(bars, bars)
    }

    override fun onStart() {
        super.onStart()
        (application as JarvisApp).visible = true
        AwayNotes.clear(this)
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { (application as JarvisApp).downloads.carryOn() }
        // Android only lets him begin to listen for his name while he can be seen.
        CallService.start(this)
    }

    override fun onStop() {
        testing?.cancel()
        (application as JarvisApp).run {
            visible = false
            AwayService.start(this)
        }
        super.onStop()
    }

    override fun onDestroy() {
        if (isFinishing) {
            setup.leave()
            chat.close()
        }
        super.onDestroy()
        stage.close()
    }
}
