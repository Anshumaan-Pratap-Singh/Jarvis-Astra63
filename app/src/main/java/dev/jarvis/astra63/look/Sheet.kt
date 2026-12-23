package dev.jarvis.astra63.look

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * A sheet of the same field turned inside out, within reach of the thumb. It follows the finger, can be caught on its
 * way in or out, and leaves the way it came. Put it last in a box that fills the screen.
 */
@Composable
internal fun BoxScope.Sheet(shown: Boolean, title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val scope = rememberCoroutineScope()
    val motion = remember { SheetMotion(scope) }
    motion.close = close
    LaunchedEffect(shown) { if (shown) motion.open() else motion.leave() }
    val present by remember { derivedStateOf { motion.gone < 1f } }
    if (!shown && !present) return

    PredictiveBackHandler(shown) { back ->
        try {
            back.collect { motion.peek(it.progress) }
            close()
        } catch (cancelled: CancellationException) {
            motion.open()
            throw cancelled
        }
    }
    val shade = MaterialTheme.colorScheme.scrim
    Spacer(
        Modifier.fillMaxSize().drawBehind { drawRect(shade, alpha = 0.42f * (1 - motion.gone).coerceIn(0f, 1f)) }
            // Once it is on its way out, touches reach what is underneath.
            .then(if (shown) Modifier.pointerInput(Unit) { detectTapGestures { motion.close() } } else Modifier)
            .clearAndSetSemantics {}
    )
    TurnedOver {
        val ground = Look.ground
        Column(
            Modifier.align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(top = 12.dp)
                .widthIn(max = 640.dp).fillMaxWidth()
                .onSizeChanged { motion.height = it.height.toFloat() }
                .graphicsLayer { translationY = motion.gone * size.height }
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(ground)
                // Without this, touches between the rows would reach the shade.
                .pointerInput(Unit) { detectTapGestures {} }
                .nestedScroll(motion)
                .draggable(
                    rememberDraggableState { motion.drag(it) }, Orientation.Vertical,
                    onDragStopped = { motion.release(it) },
                )
                .semantics {
                    paneTitle = title
                    isTraversalGroup = true
                    dismiss { motion.close(); true }
                }
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
        ) {
            val line = Look.line
            Spacer(
                Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).size(36.dp, 14.dp)
                    .drawBehind { rule(line, 5.dp.toPx(), 4.dp.toPx(), alpha = 0.35f) }
            )
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(start = Look.edge, end = Look.edge, top = 10.dp, bottom = 20.dp),
                content = content,
            )
        }
    }
}

/** How far a sheet is from its place: 0 when open and 1 when gone. */
private class SheetMotion(private val scope: CoroutineScope) : NestedScrollConnection {
    var gone by mutableFloatStateOf(1f)
        private set
    var height by mutableFloatStateOf(1f)
    var close: () -> Unit = {}
    private var job: Job? = null

    private fun go(to: Float, speed: Float = 0f) {
        job?.cancel()
        job = scope.launch {
            animate(gone, to, speed, spring(Spring.DampingRatioNoBouncy, if (to == 0f) 420f else 620f, 0.001f)) { value, _ -> gone = value.coerceAtLeast(0f) }
        }
    }

    fun open() = go(0f)
    fun leave() = go(1f)

    fun peek(progress: Float) {
        job?.cancel()
        gone = progress * 0.2f
    }

    /** Moves with the finger, and returns how much of the movement it used. */
    fun drag(by: Float): Float {
        job?.cancel()
        val before = gone
        gone = (gone + by / height).coerceIn(0f, 1f)
        return (gone - before) * height
    }

    fun release(speed: Float) {
        val pace = speed / height
        if (pace > 1.2f || (gone > 0.4f && pace > -0.4f)) {
            go(1f, pace)
            close()
        } else go(0f, pace)
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource) =
        if (available.y < 0 && gone > 0f) Offset(0f, drag(available.y)) else Offset.Zero

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        if (available.y > 0 && source == NestedScrollSource.UserInput) Offset(0f, drag(available.y)) else Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (gone == 0f) return Velocity.Zero
        release(available.y)
        return available
    }
}

/** Something to press in a sheet, with room for a detail. */
@Composable
internal fun SheetRow(text: String, onClick: () -> Unit, detail: String? = null, enabled: Boolean = true, chosen: Boolean? = null) {
    val source = remember { MutableInteractionSource() }
    val press = Modifier.fillMaxWidth().gives(source, 0.985f).graphicsLayer { alpha = if (enabled) 1f else 0.4f }
    Row(
        (if (chosen == null) press.clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
        else press.selectable(chosen, source, null, enabled = enabled, role = Role.RadioButton, onClick = onClick))
            .heightIn(min = 56.dp).padding(vertical = 9.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.titleLarge)
            if (detail != null) Quiet(detail, style = MaterialTheme.typography.bodySmall)
        }
        if (chosen == true) Drawn(Glyph.Tick, weight = 2.4f)
    }
}

/** Asks before something that can't be undone. */
@Composable
internal fun BoxScope.Ask(shown: Boolean, title: String, text: String, action: String, close: () -> Unit, confirm: () -> Unit) {
    Sheet(shown, title, close) {
        Heading(title, Modifier.padding(top = 6.dp))
        Quiet(text, Modifier.padding(top = 10.dp, bottom = 24.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Pill("Keep", close, Modifier.weight(1f), filled = false)
            Pill(action, { close(); confirm() }, Modifier.weight(1.4f))
        }
    }
}

/** The newest value that wasn't null, so that a sheet keeps its words while it leaves. */
@Composable
internal fun <T : Any> lastOf(value: T?): T? {
    var last by remember { mutableStateOf(value) }
    if (value != null && value != last) last = value
    return value ?: last
}
