package dev.jarvis.astra63

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.lifecycleScope
import dev.jarvis.astra63.chat.ChatRoute
import dev.jarvis.astra63.chat.ChatViewModel
import dev.jarvis.astra63.look.FaceStage
import dev.jarvis.astra63.look.FrameCount
import dev.jarvis.astra63.look.JarvisTheme
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.Room
import dev.jarvis.astra63.look.his
import dev.jarvis.astra63.look.room
import dev.jarvis.astra63.opening.JarvisWidget
import dev.jarvis.astra63.opening.Opening
import dev.jarvis.astra63.settings.LearnedRoute
import dev.jarvis.astra63.settings.LearnedViewModel
import dev.jarvis.astra63.settings.MemoryRoute
import dev.jarvis.astra63.settings.MemoryViewModel
import dev.jarvis.astra63.settings.ModelCalls
import dev.jarvis.astra63.settings.ModelsScreen
import dev.jarvis.astra63.settings.SettingsRoute
import dev.jarvis.astra63.settings.SettingsViewModel
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/** The screens, with how deep each one lies. */
private enum class Screen(val depth: Int) { Chat(0), Models(1), Settings(1), Memories(2), Learned(2) }

class MainActivity : ComponentActivity() {
    private val setup by lazy { (application as JarvisApp).setup }
    private val chat by viewModels<ChatViewModel>()
    private val settings by lazy { (application as JarvisApp).settings }
    private val memories by viewModels<MemoryViewModel>()
    private val learned by viewModels<LearnedViewModel>()

    /** He keeps everything that he is made of while the owner visits other screens. */
    private val stage by lazy { FaceStage(this, chat::loudness, chat::mouth) }

    /** What the owner wanted when he opened Jarvis, until the main screen has done it. */
    private var wanted by mutableStateOf<Opening?>(null)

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
        if (intent.action == Intent.ACTION_SEND) {
            val file = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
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
        val saved = parts.settings
        val asked = parts.looks.now
        dress(Persona.saved(saved).let { it.room(asked.value.his(it)) })
        stage.looks(asked.value)
        if (savedInstanceState == null) take(intent)
        FrameCount.watch(window) { chat.state.value.busy }
        lifecycleScope.launch { chat.moves.collect(stage::perform) }
        setContent {
            var who by remember { mutableStateOf(Persona.saved(saved)) }
            val looks by asked.collectAsState()
            val his = looks.his(who)
            val room = remember(who, his) { who.room(his) }
            LaunchedEffect(looks) { stage.looks(looks) }
            LaunchedEffect(room) { dress(room) }
            val state by setup.state.collectAsState()
            val talk by chat.state.collectAsState()
            val extras by settings.state.collectAsState()
            // Where the owner came through, with the screen that is showing last.
            var path by rememberSaveable { mutableStateOf(listOf(Screen.Chat)) }
            val screen = path.last()
            LaunchedEffect(home) { if (home > 0) path = listOf(Screen.Chat) }
            LifecycleStartEffect(screen) {
                if (screen == Screen.Chat) chat.open()
                onStopOrDispose { chat.leave() }
            }
            val export = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri -> if (uri != null) setup.export(uri) }
            val draws = talk.tuning?.draws ?: extras.drawsOn
            LaunchedEffect(draws) { stage.drawsOn(draws) }
            LaunchedEffect(extras.detail) { stage.detail(extras.detail / 100f) }
            LaunchedEffect(extras.thinksOn) { chat.reload() }
            val working = state.operation != null || talk.busy || talk.tries || extras.busy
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

            val become = { next: Persona ->
                who = next
                next.save(saved)
                JarvisWidget.refresh(applicationContext)
                chat.renamed()
            }

            JarvisTheme(who, his = his) {
                Pages(path, canLeave = state.operation == null, back) { shown ->
                    when (shown) {
                        Screen.Chat -> ChatRoute(talk, chat, become, stage, { open(Screen.Models) }, { open(Screen.Memories) }, { open(Screen.Settings) }, wanted) { wanted = null }
                        Screen.Models -> ModelsScreen(
                            state,
                            ModelCalls(
                                setup::select, setup::download, setup::downloadAll, setup::delete, setup::cancel,
                                setup::quickTest, setup::compare, setup::sustainedTest, { export.launch("jarvis-comparison.json") }, back,
                            ),
                        )
                        Screen.Settings -> SettingsRoute(settings, { open(Screen.Memories) }, { open(Screen.Learned) }, findFastest, back)
                        Screen.Learned -> LearnedRoute(learned, back)
                        Screen.Memories -> MemoryRoute(memories, back) { dress(it ?: room) }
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
        (application as JarvisApp).share()
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { (application as JarvisApp).downloads.carryOn() }
    }

    override fun onStop() {
        (application as JarvisApp).visible = false
        (application as JarvisApp).share()
        super.onStop()
    }

    override fun onDestroy() {
        if (isFinishing) setup.leave()
        super.onDestroy()
        stage.close()
    }
}

/** Shows the last screen of [path]. A back gesture drags it away under the finger, and can be taken back. */
@Composable
private fun Pages(path: List<Screen>, canLeave: Boolean, back: () -> Unit, content: @Composable (Screen) -> Unit) {
    val screen = path.last()
    val scope = rememberCoroutineScope()
    val seek = remember { SeekableTransitionState(screen) }
    LaunchedEffect(screen) { seek.animateTo(screen) }
    PredictiveBackHandler(path.size > 1 && canLeave) { gesture ->
        val before = path[path.size - 2]
        try {
            gesture.collect { seek.seekTo(it.progress * 0.4f, before) }
            back()
        } catch (cancelled: CancellationException) {
            scope.launch { seek.animateTo(screen) }
            throw cancelled
        }
    }
    // The character lies on a layer of the screen of his own, which can move but not fade. So the main screen only moves,
    // and the others come and go in front of it.
    rememberTransition(seek, "screens").AnimatedContent(
        Modifier.fillMaxSize().background(Look.ground),
        transitionSpec = {
            val way = if (targetState.depth > initialState.depth) 1 else -1
            ContentTransform(
                slideInHorizontally(tween(280, easing = Look.easeOut)) { way * it / if (way > 0) 4 else 8 } + if (targetState == Screen.Chat) EnterTransition.None else fadeIn(tween(200)),
                slideOutHorizontally(tween(280, easing = Look.easeOut)) { -way * it / if (way > 0) 8 else 4 } + if (initialState == Screen.Chat) ExitTransition.None else fadeOut(tween(140)),
                targetContentZIndex = targetState.depth.toFloat(), sizeTransform = null,
            )
        },
    ) { shown -> if (shown == Screen.Chat) content(shown) else Box(Modifier.fillMaxSize().background(Look.ground)) { content(shown) } }
}
