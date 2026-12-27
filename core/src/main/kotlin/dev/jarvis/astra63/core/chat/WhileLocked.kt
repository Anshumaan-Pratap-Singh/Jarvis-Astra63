package dev.jarvis.astra63.core.chat

import dev.jarvis.astra63.core.Actions
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.actions.AlertKind
import dev.jarvis.astra63.core.actions.Command
import dev.jarvis.astra63.core.actions.asksToUndo
import dev.jarvis.astra63.core.actions.understand
import dev.jarvis.astra63.core.diary.diaryAsked
import dev.jarvis.astra63.core.mail.mailAsked
import dev.jarvis.astra63.core.memory.asksWidely
import dev.jarvis.astra63.core.memory.memoryCommand
import dev.jarvis.astra63.core.memory.onlyOwnerKnows
import dev.jarvis.astra63.core.notes.noteCommand
import java.time.ZonedDateTime

/**
 * What the phone does for whoever calls Jarvis while it is locked, which may not be the owner. What belongs to the owner
 * alone waits until the phone is unlocked: memories, notes, the calendar, emails and what the reminders say.
 */
class WhileLocked(private val actions: Actions, private val clock: () -> ZonedDateTime = ZonedDateTime::now) : Actions {
    override suspend fun handle(ownerText: String): Outcome? =
        if (isPrivate(ownerText, clock())) Outcome.Failed("That’s private. Unlock your phone, then ask me again.") else actions.handle(ownerText)

    override suspend fun movedOn() = actions.movedOn()
}

/** Asks in the same order as [Assistant] does, because "read the latest email" could also be an order to the phone. */
internal fun isPrivate(request: String, now: ZonedDateTime): Boolean {
    if (memoryCommand(request) != null || noteCommand(request) != null || diaryAsked(request, now) != null || mailAsked(request, now) != null || asksToUndo(request)) return true
    val order = understand(request, now) ?: return asksWidely(request) || onlyOwnerKnows(request)
    return order is Command.Show && order.kind.let { it == null || it == AlertKind.Reminder }
}
