package dev.jarvis.astra63

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.jarvis.astra63.chat.ChatRoute
import dev.jarvis.astra63.chat.ChatViewModel
import dev.jarvis.astra63.look.FrameCount
import dev.jarvis.astra63.look.JarvisTheme
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.settings.MemoryRoute
import dev.jarvis.astra63.settings.MemoryViewModel
import dev.jarvis.astra63.settings.ModelCalls
import dev.jarvis.astra63.settings.ModelsScreen
import dev.jarvis.astra63.settings.SettingsRoute
import dev.jarvis.astra63.settings.SettingsViewModel
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/** The screens, with how deep each one lies. */
private enum class Screen(val depth: Int) { Chat(0), Models(1), Settings(1), Memories(2) }

class MainActivity : ComponentActivity() {
    private val setup by viewModels<SetupViewModel>()
    private val chat by viewModels<ChatViewModel>()
    private val settings by viewModels<SettingsViewModel>()
    private val memories by viewModels<MemoryViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        FrameCount.watch(window) { chat.state.value.busy }
        setContent {
            val state by setup.state.collectAsState()
            val talk by chat.state.collectAsState()
            val extras by settings.state.collectAsState()
            // Where the owner came through, with the screen that is showing last.
            var path by rememberSaveable { mutableStateOf(listOf(Screen.Chat)) }
            val screen = path.last()
            LifecycleStartEffect(screen) {
                if (screen == Screen.Chat) chat.open()
                onStopOrDispose { chat.leave() }
            }
            val export = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri -> if (uri != null) setup.export(uri) }
            val working = state.operation != null || talk.busy || extras.busy
            DisposableEffect(working) {
                if (working) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }
            val open = { next: Screen -> path = path + next }
            val back = { path = path.dropLast(1).ifEmpty { listOf(Screen.Chat) } }

            JarvisTheme {
                Pages(path, canLeave = state.operation == null, back) { shown ->
                    when (shown) {
                        Screen.Chat -> ChatRoute(talk, chat, { open(Screen.Models) }, { open(Screen.Memories) }, { open(Screen.Settings) })
                        Screen.Models -> ModelsScreen(
                            state,
                            ModelCalls(
                                setup::select, setup::download, setup::downloadAll, setup::delete, setup::cancel,
                                setup::quickTest, setup::compare, setup::sustainedTest, { export.launch("jarvis-comparison.json") }, back,
                            ),
                        )
                        Screen.Settings -> SettingsRoute(settings, { open(Screen.Memories) }, back)
                        Screen.Memories -> MemoryRoute(memories, back)
                    }
                }
            }
        }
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
    rememberTransition(seek, "screens").AnimatedContent(
        Modifier.fillMaxSize().background(Look.ground),
        transitionSpec = {
            val way = if (targetState.depth > initialState.depth) 1 else -1
            ContentTransform(
                slideInHorizontally(tween(280, easing = Look.easeOut)) { way * it / if (way > 0) 4 else 8 } + fadeIn(tween(200)),
                slideOutHorizontally(tween(280, easing = Look.easeOut)) { -way * it / if (way > 0) 8 else 4 } + fadeOut(tween(140)),
                targetContentZIndex = targetState.depth.toFloat(), sizeTransform = null,
            )
        },
    ) { shown -> content(shown) }
}
