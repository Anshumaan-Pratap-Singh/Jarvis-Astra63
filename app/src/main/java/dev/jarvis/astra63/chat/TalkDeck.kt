package dev.jarvis.astra63.chat

import android.widget.Button
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jarvis.astra63.look.Field
import dev.jarvis.astra63.look.Label
import dev.jarvis.astra63.look.LocalHere
import dev.jarvis.astra63.look.LocalRoomWidth
import dev.jarvis.astra63.look.LocalStage
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Mood
import dev.jarvis.astra63.look.Opening
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Plates
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.Word
import dev.jarvis.astra63.look.lastOf
import dev.jarvis.astra63.look.rememberGlass
import dev.jarvis.astra63.look.rises
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.map

/**
 * What lies under the thumb: the drop to talk to him, with a way to write and the menu beside it. While someone can be
 * heard, the drop is wider and their voice runs through it. What the moment asks for besides, such as the way back from a
 * dragon, lies above it.
 */
@Composable
internal fun TalkDeck(
    now: Now, state: ChatState, calls: ChatCalls, who: Persona, typing: Boolean, setTyping: (Boolean) -> Unit, draft: String, setDraft: (String) -> Unit,
) = Column(Modifier.fillMaxWidth().rises(1), horizontalAlignment = Alignment.CenterHorizontally) {
    Extra(now.step?.label.takeUnless { typing }) { Plate(it, { if (now.step == Step.GotIt) calls.dismissMissed() else calls.tryAgain() }) }
    Extra("Back to ${who.name}".takeIf { state.form != null }) { Plate(it, calls.comeBack) }
    Extra(state.attached?.name ?: "Opening…".takeIf { state.attaching }) { name ->
        if (state.attached == null) Label(name)
        else Plate(name, calls.detach, says = "Remove $name", apart = true) { Text("Remove", color = Look.palette.second, style = MaterialTheme.typography.titleSmall) }
    }
    // Only when there is something to say. The names and the drop say the rest.
    val standing = now.standing.takeUnless { typing || it == "Ready" || now.main == Main.Begin }
    Extra(standing, apart = 2.dp) {
        Quiet(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, MaterialTheme.typography.bodySmall)
    }
    val still = Look.still
    AnimatedContent(
        typing, contentAlignment = Alignment.BottomCenter, label = "deck",
        transitionSpec = {
            if (still) fadeIn(tween(120)) togetherWith fadeOut(tween(120))
            else (slideInVertically(tween(380, easing = Look.easeOut)) { it / 2 } + scaleIn(tween(380, easing = Look.easeOut), 0.86f) + fadeIn(tween(160))) togetherWith fadeOut(tween(100)) using SizeTransform(false) { _, _ -> tween(320, easing = Look.easeOut) }
        },
    ) { composing ->
        if (composing) Writing(state, calls, draft, setDraft) { setTyping(false) }
        else TalkRow(
            { TalkDrop(now, calls, if (standing == null) 0.dp else 15.dp) },
            before = when (now.main) {
                Main.Begin -> null
                Main.StopAlert -> "Snooze" to calls.snoozeAlerts
                else -> "Write" to { setTyping(true) }
            },
            after = ("Menu" to calls.openMenu).takeUnless { now.main == Main.StopAlert },
        )
    }
}

/** Something that is only there while it has a [name]. */
@Composable
private fun Extra(name: String?, apart: Dp = Look.gap, content: @Composable (String) -> Unit) {
    val last = lastOf(name)
    Opening(name != null) { Box(Modifier.fillMaxWidth().padding(horizontal = Look.rim).padding(bottom = apart), Alignment.Center) { if (last != null) content(last) } }
}

/** The drop in the middle, with a word to press on each side. */
@Composable
internal fun TalkRow(drop: @Composable () -> Unit, before: Pair<String, () -> Unit>?, after: Pair<String, () -> Unit>?) = Lettered(MOST_LARGE) { TalkRowOf(drop, before, after) }

@Composable
private fun TalkRowOf(drop: @Composable () -> Unit, before: Pair<String, () -> Unit>?, after: Pair<String, () -> Unit>?) = Layout(
    {
        Box { drop() }
        Box { if (before != null) Word(before.first, before.second) }
        Box { if (after != null) Word(after.first, after.second) }
    },
    Modifier.fillMaxWidth(),
) { all, limits ->
    val free = limits.copy(minWidth = 0, minHeight = 0)
    val words = all.drop(1).map { it.measure(free) }
    // The drop leaves room for the longer one on both sides, because it stays in the middle.
    val placed = listOf(all[0].measure(free.copy(maxWidth = (limits.maxWidth - words.maxOf { it.width } * 2).coerceAtLeast(limits.maxWidth / 3)))) + words
    val tall = maxOf(placed.maxOf { it.height }, 76.dp.roundToPx()) + 22.dp.roundToPx()
    layout(limits.maxWidth, tall) {
        placed.forEachIndexed { i, each ->
            // Words that are too long to stand in the middle of their side move out until they fit beside the drop.
            val room = (limits.maxWidth - placed[0].width) / 2
            val middle = when (i) {
                0 -> limits.maxWidth / 2
                1 -> minOf((limits.maxWidth * SIDE).roundToInt(), room - each.width / 2)
                else -> limits.maxWidth - minOf((limits.maxWidth * SIDE).roundToInt(), room - each.width / 2)
            }
            each.place(middle - each.width / 2, (tall - 12.dp.roundToPx() - each.height) / 2)
        }
    }
}

/** Letters grow no larger than this in here, because three things have to fit beside each other. They are large already. */
@Composable
private fun Lettered(most: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    if (density.fontScale <= most) content() else CompositionLocalProvider(LocalDensity provides Density(density.density, most), content = content)
}

private const val MOST_LARGE = 1.3f

/** So far from the side of the screen the words beside the drop have their middle. */
private const val SIDE = 0.165f

@Composable
private fun TalkDrop(now: Now, calls: ChatCalls, words: Dp) {
    val feel = LocalHapticFeedback.current
    val heard = now.main == Main.Mute && now.mood == Mood.Listening
    val speaks = now.main == Main.Stop && now.mood == Mood.Speaking
    Drop(
        now.main.label, live = heard || speaks || now.main == Main.StopAlert, voice = calls.loudness.takeIf { heard || speaks }, words = words,
        onClick = {
            when (now.main) {
                Main.Begin -> calls.openModels()
                Main.Talk -> {
                    feel.performHapticFeedback(HapticFeedbackType.ToggleOn)
                    calls.talk()
                }
                Main.Mute -> {
                    feel.performHapticFeedback(HapticFeedbackType.ToggleOff)
                    calls.mute()
                }
                Main.Stop -> calls.stop()
                Main.StopAlert -> calls.stopAlerts()
            }
        },
    )
}

/** What tests call the drop to talk. */
internal const val THE_DROP = "the drop"

/**
 * The large drop at the bottom. The lines of the room part around it.
 *
 * @param voice What can be heard right now, which runs through it.
 * @param words So high are the words right above it, which the lines part round as well.
 */
@Composable
internal fun Drop(label: String, onClick: () -> Unit, live: Boolean = false, voice: (() -> Float)? = null, words: Dp = 0.dp) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    val glass = rememberGlass()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.titleMedium
    val measurer = rememberTextMeasurer()
    val long = remember(label, style, density) { with(density) { measurer.measure(label, style, maxLines = 1).size.width.toDp() } }
    val r = 38.dp * density.fontScale.coerceIn(1f, 1.4f)
    val half by animateDpAsState(maxOf(r, long / 2 + 24.dp) + if (voice != null) 34.dp else 0.dp, if (Look.still) snap() else Look.roll(), label = "half")
    val hot by animateFloatAsState(if (live) 1f else 0f, tween(320), label = "hot")
    val light by animateFloatAsState(if (pressed) 1f else if (focused) 0.6f else 0f, tween(if (pressed) 60 else 360), label = "light")
    val gives by animateFloatAsState(if (pressed && !Look.still) 1f else 0f, Look.settle(), label = "gives")
    val stage = LocalStage.current
    val here = LocalHere.current
    val room = LocalRoomWidth.current
    var place by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(stage, here, place, half, words) {
        val at = place ?: return@LaunchedEffect
        // The lines only know of a drop in the middle of the screen.
        if (stage != null && here) if (room == null || abs(at.x - room / 2) > 4) stage.noTalk() else stage.talk(at.y, half.value + 9, r.value + 9 + words.value)
    }
    Box(
        Modifier.testTag(THE_DROP).onGloballyPositioned { with(density) { place = (it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f)).let { at -> Offset(at.x.toDp().value, at.y.toDp().value) } } }
            .layout { inside, limits ->
                val wide = (half * 2).roundToPx().coerceAtMost(limits.maxWidth)
                val tall = (r * 2).roundToPx()
                val placed = inside.measure(Constraints.fixed(wide, tall))
                layout(wide, tall) { placed.place(0, 0) }
            }.drawBehind {
                val k = 1 - 0.05f * gives
                glass?.run {
                    if (hot < 1f) drop(center, size.width / 2 * k, size.height / 2 * k, light = light)
                    if (hot > 0f) drop(center, size.width / 2 * k, size.height / 2 * k, hot, heated = true, light = light)
                }
            }.clickable(touch, null, role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) {
        Row(Modifier.padding(horizontal = 19.dp), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            val colour = glass?.words(live) ?: Look.on
            if (voice != null) Wave(voice, colour, Modifier.weight(1f).height(34.dp))
            // Smaller only where long words, large letters and a small screen come together.
            Text(label, color = colour, style = style, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(12.sp, style.fontSize, 0.5.sp))
        }
    }
}

@Composable
private fun Writing(state: ChatState, calls: ChatCalls, draft: String, setDraft: (String) -> Unit, close: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val ready = draft.isNotBlank() && !state.busy && !state.tries && state.thinks
    fun send() {
        if (!ready) return
        calls.send(draft)
        setDraft("")
        close()
    }
    LaunchedEffect(draft) { calls.writes(draft, false) }
    DisposableEffect(Unit) { onDispose { calls.writes("", false) } }
    // The finger stays on the button for a tenth of a second, which the answer can have.
    val touch = remember { MutableInteractionSource() }
    val now by rememberUpdatedState(draft)
    LaunchedEffect(touch) { touch.interactions.collect { if (it is PressInteraction.Press) calls.writes(now, true) } }
    val stage = LocalStage.current
    LaunchedEffect(stage) { stage?.noTalk() }
    val glass = rememberGlass()
    Column(Modifier.padding(horizontal = Look.rim).padding(bottom = Look.rim).drawBehind { glass?.run { sheet(corner = Look.round.toPx(), light = 0.3f) } }) {
        Field(
            draft, setDraft, "Message", "Ask me anything", Modifier.padding(horizontal = Look.inset + 2.dp).padding(top = 18.dp, bottom = 8.dp), focus = focus,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), actions = KeyboardActions(onSend = { send() }),
        )
        Plates(Modifier.padding(6.dp)) {
            Word("Camera", calls.takePhoto, says = "Take a photo")
            Word("Photo", calls.attachPhoto, says = "Choose a photo")
            Word("File", calls.attachFile, says = "Choose a file. PDF, text or Markdown")
            if (draft.isBlank()) Word("Close", close, share = 1.1f, says = "Stop writing")
            else Plate("Send", ::send, share = 1.1f, stuff = Stuff.Live, enabled = ready, touch = touch)
        }
    }
}
