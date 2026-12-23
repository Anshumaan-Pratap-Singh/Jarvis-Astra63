package dev.jarvis.astra63.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.look.High
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Mood
import dev.jarvis.astra63.look.Opening
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Plates
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.WritingPlate
import dev.jarvis.astra63.look.lastOf
import dev.jarvis.astra63.look.rises

/**
 * The plates under the thumb. The widest one is what there is to do now, and while someone can be heard it shows that.
 * What the moment asks for besides, such as the way back from a dragon, lies on top of them.
 */
@Composable
internal fun TalkDeck(
    now: Now, state: ChatState, calls: ChatCalls, who: Persona, typing: Boolean, setTyping: (Boolean) -> Unit, draft: String, setDraft: (String) -> Unit,
) = Column(Modifier.fillMaxWidth().padding(horizontal = Look.rim).padding(bottom = Look.rim).rises(1), Arrangement.spacedBy(Look.gap)) {
    Extra(now.step?.label.takeUnless { typing }) { Plate(it, { if (now.step == Step.GotIt) calls.dismissMissed() else calls.tryAgain() }, Modifier.fillMaxWidth(), Stuff.Solid) }
    Extra("Back to ${who.name}".takeIf { state.form != null }) { Plate(it, calls.comeBack, Modifier.fillMaxWidth(), Stuff.Solid) }
    Extra(state.attached?.name ?: "Opening…".takeIf { state.attaching }) { name ->
        if (state.attached == null) ReadingPlate { Text(name, style = MaterialTheme.typography.titleMedium) }
        else Plate(name, calls.detach, Modifier.fillMaxWidth(), says = "Remove $name", apart = true) { Text("Remove", color = Look.quiet, style = MaterialTheme.typography.titleSmall) }
    }
    val still = Look.still
    AnimatedContent(
        typing, contentAlignment = Alignment.BottomCenter, label = "deck",
        transitionSpec = {
            if (still) fadeIn(tween(120)) togetherWith fadeOut(tween(120))
            else (slideInVertically(tween(380, easing = Look.easeOut)) { it } + fadeIn(tween(120))) togetherWith fadeOut(tween(100)) using SizeTransform(false) { _, _ -> tween(320, easing = Look.easeOut) }
        },
    ) { composing -> if (composing) Writing(state, calls, draft, setDraft) { setTyping(false) } else Talking(now, calls) { setTyping(true) } }
}

/** Something that is only there while it has a [name]. */
@Composable
private fun Extra(name: String?, content: @Composable (String) -> Unit) {
    val last = lastOf(name)
    Opening(name != null) { if (last != null) content(last) }
}

@Composable
private fun Talking(now: Now, calls: ChatCalls, type: () -> Unit) {
    val feel = LocalHapticFeedback.current
    Plates {
        when (now.main) {
            Main.Begin -> Unit
            Main.StopAlert -> Plate("Snooze", calls.snoozeAlerts, tall = High)
            else -> Plate("Write", type, tall = High)
        }
        val heard = now.main == Main.Mute && now.mood == Mood.Listening
        val speaks = now.main == Main.Stop && now.mood == Mood.Speaking
        Plate(
            now.main.label,
            {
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
            share = 2.1f, stuff = if (heard || speaks || now.main == Main.StopAlert) Stuff.Live else Stuff.Solid, tall = High,
            more = if (heard || speaks) ({ Wave(calls.loudness, Look.on, Modifier.weight(1f).height(36.dp)) }) else null,
        )
        if (now.main != Main.StopAlert) Plate("Menu", calls.openMenu, tall = High)
    }
}

@Composable
private fun Writing(state: ChatState, calls: ChatCalls, draft: String, setDraft: (String) -> Unit, close: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val ready = draft.isNotBlank() && !state.busy && !state.tries && state.chosen != null
    fun send() {
        if (!ready) return
        calls.send(draft)
        setDraft("")
        close()
    }
    Column(verticalArrangement = Arrangement.spacedBy(Look.gap)) {
        WritingPlate(
            draft, setDraft, "Message", hint = "Ask me anything", tall = High, focus = focus,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), actions = KeyboardActions(onSend = { send() }),
        )
        Plates {
            Plate("Camera", calls.takePhoto, says = "Take a photo")
            Plate("Photo", calls.attachPhoto, says = "Choose a photo")
            Plate("File", calls.attachFile, says = "Choose a file. PDF, text or Markdown")
            if (draft.isBlank()) Plate("Close", close, share = 1.1f, says = "Stop writing")
            else Plate("Send", ::send, share = 1.1f, stuff = Stuff.Live, enabled = ready)
        }
    }
}
