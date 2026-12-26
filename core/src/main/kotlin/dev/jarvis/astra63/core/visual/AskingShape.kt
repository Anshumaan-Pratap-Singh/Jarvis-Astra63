package dev.jarvis.astra63.core.visual

private const val HIMSELF = """(?:yourself|(?:all )?(?:of )?your (?:self|face|eye|head|body|shape|dots|fibres|fibers|particles|points))"""

/** "Turn into a cube", "make yourself a rose" and "reassemble your dots into the Eiffel Tower". */
private val shapes = listOf(
    """(?:turn|change|transform|morph|shape ?-?shift|reassemble|assemble|rearrange|re-?form|dissolve)(?: $HIMSELF)? into (.+)""",
    """(?:turn|transform|morph|change|shift|make|arrange|rearrange|re-?form|reassemble|assemble|shape|mould|mold|form) $HIMSELF (?:in)?to (.+)""",
    """(?:make|form) $HIMSELF ((?:an?|the) .+)""",
    """(?:make|form|build|draw|show me) (.+) (?:with|using|out of|from) (?:all )?(?:of )?your (?:dots|fibres|fibers|particles|points|face|eye|body)""",
    """use your (?:dots|fibres|fibers|particles|points|face|eye|body) to (?:make|form|build|draw|show)(?: me)? (.+)""",
    """become ((?:an?|the) .+)""",
    """take (?:on )?the (?:shape|form) of (.+)""",
).map { Regex("^$it$", RegexOption.IGNORE_CASE) }

/** What he can't become: someone else, or nothing in particular. */
private val noShape = Regex(
    """^(?:(?:the )?(?:real |other )?(?:iris|plato|brahma|jarvis)|you|yourself|your .*|me|my .*|it|that|this|them|something(?: else)?|anything|someone.*|(?:the )?(?:face|likeness|portrait|appearance) of .*|.*['’]s? (?:face|likeness)|(?:dark|light|night|day|silent|quiet|voice|text) mode|(?:a |an )?(?:better|good|new|different|real) .*|(?:the |a )?(?:left|right|driveway|car park|side road|next .*))$""",
    RegexOption.IGNORE_CASE,
)
private val flat = Regex("""\b(?:3-?d|2-?d|flat|chart|graph|plot|diagram|histogram|timeline|table|map)\b""", RegexOption.IGNORE_CASE)

/** What [request] asks a character to turn into, such as "a dragon", or null. */
internal fun thingAskedFor(request: String): String? {
    val asked = request.asked()
    if (asked.length > 120) return null
    val thing = shapes.firstNotNullOfOrNull { it.matchEntire(asked)?.groupValues?.get(1) }?.trim()?.removeSuffix(" again") ?: return null
    return thing.takeIf { it.isNotEmpty() && !noShape.matches(it) }
}

/** What to draw when [request] asks a character to turn into something, or null. He does it in three dimensions unless it is something flat. */
fun shapeAskedFor(request: String): String? = thingAskedFor(request)?.let { if (flat.containsMatchIn(it)) "draw $it" else "draw $it in 3D" }

private val likeness = Regex("""^(?:make yourself |try to )?(?:look|be|dress(?: up)?|appear|pose)(?: just)?(?: like| as)? ((?:an?|the) .+)$""", RegexOption.IGNORE_CASE)
private val pictured = Regex("""^(?:draw|show|make|create|build|render|sketch|give|form|model)(?: (?:me|us))? (?:(?:an? )?(?:3-?d )?(?:picture|drawing|model|image|sketch|sculpture|hologram|illustration|version|shape) of )?(.+)$""", RegexOption.IGNORE_CASE)

/** What he should look like, when [request] says that instead of what to turn into. */
internal fun likenessAskedFor(request: String): String? = likeness.matchEntire(request.asked())?.groupValues?.get(1)

/** What a picture should show, when [request] names nothing else. */
internal fun pictureOf(request: String): String? = pictured.matchEntire(request.asked())?.groupValues?.get(1)?.takeIf { !flat.containsMatchIn(it.replace(Regex("""\b3-?d\b""", RegexOption.IGNORE_CASE), "")) }

private val back = Regex(
    """^(?:(?:turn|change|transform|morph|go|come|shift|switch) back(?: (?:in)?to (?:yourself|you|being (?:you|yourself)|your (?:face|eye|normal self|old self|normal shape)|normal|iris|plato|brahma))?|(?:be|become|turn into) (?:yourself|you)(?: again)?|(?:put|pull) yourself (?:back )?together(?: again)?|reassemble(?: yourself| your face)?|""" +
        """(?:show me|let me see) (?:you|yourself|your (?:face|eye))(?: again)?|come back(?: now)?)$""",
    RegexOption.IGNORE_CASE,
)

/** Whether [request] asks him to stop being a picture. */
fun asksHimBack(request: String): Boolean = back.matches(request.asked().replace(Regex("""(?: now| again)$"""), ""))
