package dev.jarvis.astra63.core.visual

private const val HIMSELF = """(?:yourself|(?:all )?(?:of )?your (?:self|face|eye|head|body|shape|dots|fibres|fibers|particles|points))"""

/** "Turn into a cube", "make yourself a rose" and "reassemble your dots into the Eiffel Tower". */
private val shapes = listOf(
    """(?:turn|transform|morph|shape ?-?shift|reassemble|assemble|rearrange|re-?form|dissolve)(?: $HIMSELF)? into (.+)""",
    """(?:turn|transform|morph|change|shift|make|arrange|rearrange|re-?form|reassemble|assemble|shape|mould|mold|form) $HIMSELF (?:in)?to (.+)""",
    """(?:make|form) $HIMSELF (?:look like )?((?:an?|the) .+)""",
    """(?:make|form|build|draw|show me) (.+) (?:with|using|out of|from) (?:all )?(?:of )?your (?:dots|fibres|fibers|particles|points|face|eye|body)""",
    """use your (?:dots|fibres|fibers|particles|points|face|eye|body) to (?:make|form|build|draw|show)(?: me)? (.+)""",
    """become ((?:an?|the) .+)""",
    """take (?:on )?the (?:shape|form) of (.+)""",
).map { Regex("^$it$", RegexOption.IGNORE_CASE) }

/** What he can't become: someone else, or nothing in particular. */
private val noShape = Regex(
    """^(?:(?:the )?(?:real |other )?(?:iris|plato|brahma|jarvis)|you|yourself|your .*|me|my .*|it|that|this|them|something(?: else)?|anything|someone.*|(?:a |an )?(?:better|good|new|different|real) .*|(?:the |a )?(?:left|right|driveway|car park|side road|next .*))$""",
    RegexOption.IGNORE_CASE,
)
private val flat = Regex("""\b(?:3-?d|2-?d|flat|chart|graph|plot|diagram|histogram|timeline|table|map)\b""", RegexOption.IGNORE_CASE)

/** What to draw when [request] asks a character to turn into something, or null. He does it in three dimensions unless it is something flat. */
fun shapeAskedFor(request: String): String? {
    val asked = request.asked()
    if (asked.length > 120) return null
    val thing = shapes.firstNotNullOfOrNull { it.matchEntire(asked)?.groupValues?.get(1) }?.trim()?.removeSuffix(" again") ?: return null
    if (thing.isEmpty() || noShape.matches(thing)) return null
    return if (flat.containsMatchIn(thing)) "draw $thing" else "draw $thing in 3D"
}

private val back = Regex(
    """^(?:(?:turn|change|transform|morph|go|come|shift|switch) back(?: (?:in)?to (?:yourself|you|being (?:you|yourself)|your (?:face|eye|normal self|old self|normal shape)|normal|iris|plato|brahma))?|(?:be|become|turn into) (?:yourself|you)(?: again)?|(?:put|pull) yourself (?:back )?together(?: again)?|reassemble(?: yourself| your face)?|""" +
        """(?:show me|let me see) (?:you|yourself|your (?:face|eye))(?: again)?|come back(?: now)?)$""",
    RegexOption.IGNORE_CASE,
)

/** Whether [request] asks him to stop being a picture. */
fun asksHimBack(request: String): Boolean = back.matches(request.asked().replace(Regex("""(?: now| again)$"""), ""))
