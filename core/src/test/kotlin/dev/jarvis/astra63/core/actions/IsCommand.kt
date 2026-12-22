package dev.jarvis.astra63.core.actions

import java.time.ZonedDateTime

/** Whether the phone would take these words as a command. For tests of what runs after the phone commands. */
fun isCommand(request: String): Boolean = understand(request, ZonedDateTime.parse("2026-12-22T12:00:00Z")).let {
    // Opening an app only goes ahead when one with that name is installed.
    it != null && !(it is Command.OpenApp && !it.sure)
}
