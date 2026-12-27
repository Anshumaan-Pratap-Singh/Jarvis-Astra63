package dev.jarvis.astra63.core.visual

/** What the owner wants from a picture. */
enum class Wish {
    New,

    /** A picture of what was just said, as in "draw that". */
    NewFromChat,
    Change,
}

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

/**
 * Whether [request] asks for a picture, judged by its words alone. Null means an ordinary reply.
 *
 * @param showing The source of the picture in the latest reply. Only then can a request be a change to it.
 */
fun pictureWish(request: String, showing: String? = null): Wish? {
    val asked = request.asked()
    if (asked.none { it.isLetterOrDigit() } || notForUs.containsMatchIn(asked)) return null
    if (showing != null && changes(asked, showing)) return Wish.Change
    return when {
        draws(asked) -> if (aboutTheChat.containsMatchIn(asked)) Wish.NewFromChat else Wish.New
        showing != null && exactPicture(asked) != null -> Wish.New
        sampleChart(asked) != null -> Wish.New
        else -> null
    }
}

// ---- Tidying ----

private val opening = pattern(
    """^(?:\W+|(?:(?:hey|hi|hello|ok|okay|so|now|right|well|um|uh|er|oh|and then|then|alright|great|nice|cool|good|perfect|thanks|thank you|saraswati|jarvis|please|kindly|quickly|just|actually|maybe|perhaps|no|yes|yeah|but)\b(?!['’])[\s,.!:]*)|""" +
        """(?:(?:can|could|would|will) (?:you|u|we)(?: please| kindly| just| quickly| maybe| also| now)*(?: help me)?(?: to)?\s+)|""" +
        """(?:(?:i(?:['’]?d| would) (?:like|love)|i want|i need|i wanna|i wish)\s+(?:for\s+)?(?:you to\s+|to (?=see|draw|make|have|get|plot))?)|""" +
        """(?:(?:let['’]?s|go ahead and|try to|try and|i was wondering if you could|do me a favour and|help me)\s+))""",
)
private val closing = pattern("""[\s,]*(?:\b(?:please|for me|for us|(?<=, )saraswati|jarvis|thanks|thank you|if you can|if you could|if possible|mate|would you|could you|can you|will you|right now|quickly)\b[\s.!?]*|[.!?]+)$""")

/** Only as the first word, where nothing but an order to draw makes sense. */
private val misheard = listOf(
    pattern("""^(?:drew|drawer|draws|drawn|drawl|dror|draught|drore|drone)(?= (?!(?:is|was|were|are|has|had|did|does|he|she|they|barrymore|carey|a blank)\b))""") to "draw",
    pattern("""^(?:plotted|plop|plots|plod|blot|plough|flot|plut)(?= )""") to "plot",
    pattern("""^(?:shown|shore|shall|sure|showed|so) me\b""") to "show me",
)

/** Without greetings and politeness, so that every rule can start with the word that matters. */
internal fun String.asked(): String {
    var text = trim().replace('’', '\'').replace('‘', '\'').replace(Regex("""\s+"""), " ")
    while (true) text = opening.find(text)?.let { text.substring(it.range.last + 1) } ?: break
    text = misheard.fold(text) { fixed, (heard, meant) -> fixed.replaceFirst(heard, meant) }
    while (true) text = closing.find(text)?.takeIf { it.value.isNotEmpty() }?.let { text.substring(0, it.range.first) } ?: break
    return text
}

// ---- Something new ----

private const val VISUALISE = """visuali[sz]e|visuali[sz]ed|visuali[sz]ing|visual eyes|visual ise|vizualize|visualise"""

/** Things that hold a picture. A "plot" or a "table" on its own is something else. */
private const val PICTURE = """(?:(?:bar|pie|line|column|flow|donut|doughnut|area|gantt|scatter|radar|bubble) ?(?:chart|graph|plot|diagram)|flow ?chart|pie|graph|chart|diagram|""" +
    """time ?line|animation|simulation|sketch|drawing|picture|illustration|visuali[sz]ation|visual|histogram|scatter ?plot|box ?plot|mind ?map|spider diagram|family tree|decision tree|tree diagram|""" +
    """venn(?: diagram)?|number line|infographic|cartoon|doodle|graphic|curve|schematic)s?"""
private const val DESCRIBED = """(?:(?:quick|simple|little|small|big|nice|clear|good|basic|rough|detailed|animated|moving|interactive|labelled|labeled|coloured|colorful|colourful|live|3d|2d|cool|pretty|beautiful|another|new|full|short|whole|proper|\w+ing)[ ,]+)*"""

private val notForUs = pattern(
    """^(?:remind|remember|forget|don't|do not|never|stop|cancel|text|message|email|call (?!it|the|this)|ring|phone|play|open|launch|write|read|translate|spell|define|teach me|search|google|navigate|""" +
        """how (?:do|can|could|should|would|to|did) (?:i|you|we|one|people)?\b|how to|how come|who|whom|whose|when|where|why (?!equals?\b|is (?:x|minus|two|three|four|five|sine)\b)|is|are|was|were|do|does|did|should|shall|has|have|had|am|if|""" +
        """which|what (?:is|are|was|were) (?:a|an|your)\b|what's (?:a|an|your)\b|what (?:kind|type|sort|colou?r|time|day|did|do|can|if you)\b|(?:i|we|you|he|she|they|my|our) )\b""",
)

private val drawIt = pattern("""^(?:draw|drawer|sketch|doodle|paint|illustrate|animate|simulate|diagram|graph|chart|plot|map out|$VISUALISE)\b""")
private val notDrawing = pattern(
    """^(?:(?:draw|sketch) (?:(?:a|any|some|your own|the|no|my) (?:conclusions?|comparisons?|distinctions?|parallels?|lesson|blanks?|line (?:under|at|between)|curtains?|blinds?|bath|crowd|card|breath|winner|name|raffle|inspiration|strength|attention|short straw|bow|sword|gun|lottery numbers?)|""" +
        """conclusions?|attention|lots|straws|blood|breath|inspiration|parallels|comparisons|level|near|nearer|closer|back|up\b|on\b|for\b|out\b|from\b|to a close|in\b|his|her|their|down\b|cash|money|water|fire|a tenner|£)|""" +
        """draw$|drawer (?:is|was|in|of|with)|drawers|""" +
        """plot (?:twists?|holes?|summar(?:y|ies)|to\b(?! (?:x|scale|ex)\b)|against|revenge|devices?|points? (?:in|of|from)|of (?!y\b|x\b|sin|cos|a graph|the (?:graph|function|equation|curve))|(?:my|his|her|our|a|an|the) (?:revenge|escape|murder|course|route|downfall|novel|story|book|film|next move|plan))|plot$|plots? (?:is|was|for)|""" +
        """graph (?:paper|theory|databases?|calculators?|isomorphism)|graph$|""" +
        """chart (?:music|hits?|toppers?|topping|positions?|a (?:new |different |better )?(?:course|path|route)|my course|show)|chart$|""" +
        """simulate (?:a |an |the |my )?(?:[\w-]+ ){0,2}(?:conversations?|interviews?|interviewer|arguments?|calls?|debates?|chats?|exams?|discussions?|negotiations?|dialogues?|customer|patient|therapist|teacher|person|role ?play|personality|human|friend|accent|linux|terminal|console|text adventure)|""" +
        """illustrate (?:your|the|this|that|his|her) (?:point|argument|idea)|illustrate (?:with|by) (?:an? )?examples?|illustrate$|animate$|simulate$|paint (?:my|the|our) (?:room|house|bedroom|kitchen|wall|walls|fence|door|nails|car)|paint$|""" +
        """diagram$|map out (?:my|a|the) (?:day|week|route|trip|journey|life|career)|visuali[sz]e (?:success|yourself|myself|winning))\b""",
)

private val makeOne = pattern(
    """^(?:(?:show me|show|give me|get me|make|make me|create|generate|build|produce|put together|prepare|design|do|do me|see|have|get|knock up|put|turn (?:it|this|that) into|let me see|can i (?:see|have|get)|what's|what is|here's) )?(?:me )?(?:a|an|the|some|one|two|another|as a|in a)? ?$DESCRIBED$PICTURE(?=$| ?:|,| (?:of|for|showing|that|about|with|comparing|to|explaining|on|from|between|where|which|illustrating|describing|covering|please))""",
)
private val aFormatFor = pattern("""\b(?:with|using|as|in|on|into) (?:a |an |some |the |two |one )?$DESCRIBED(?<!the big )(?<!the bigger )$PICTURE\b(?! (?:frame|library|theory|book|house|perfect))|\bvisually\b|\b(?:in|as|into) (?:a )?table\b(?= (?:comparing|of)|$)|^compare .+ side by side$""")
private val notAFormat = pattern("""\b(?:in|on) (?:the|this|that|my) (?:big |bigger )?pictures?\b|\bthe big(?:ger)? picture\b|\bin the charts?\b|\bon (?:a|the) timeline of (?:my|our)\b|\bin excel\b|\bpublished|\bas a graph (?:theorist|theory)""")
private val compareTable = pattern("""^(?:make|draw|show me|give me|create|build)(?: me)? (?:a |an )?(?:comparison )?table (?:comparing|of|for|with|showing|that)\b""")

private val looksLike = pattern("""^(?:show me |tell me |see )?what (?:does|do|did|would|might|will) (.+?) look like\b""")
private val howItLooks = pattern("""^(?:show me |see )?how (?:does |do |would )?(.+?) looks?(?: like)?$""")
private val looksUnseen = pattern("""^(?:he|she|it|they|you|that|this|these|those|we|i|my\b.*|your\b.*|our\b.*|(?:a|an|the) (?:good|typical|bad|healthy|normal|great|perfect|average|weather|forecast|future|week|day|month|year|rest|plan|week ahead|day ahead)\b.*|success|today|tomorrow|this week|next week|the week)$""")

private val showMe = pattern("""^(?:show me|show us|show|let me see|see|can i see|demonstrate|watch) (.+)$""")

/** What "show me" can mean when it is words or a phone that he wants. */
private val notShown = pattern(
    """^(?:(?:my|your|our|his|her|their|you|that|this|it|them|more|again|around|off|up|out|some (?!examples of shapes|circles|shapes|dots|squares|triangles)|any|everything|nothing|something|who|when|why|which|where|one\b(?! (?:circle|square|dot|plus|over))|mercy|respect|love|directions?|recipes?|photos?|photographs?|images?|videos?|films?|movies?|restaurants?|flights?|hotels?|news|tickets?|texts?|emails?|messages?|notifications?|settings|maps?|websites?|jokes?)\b|""" +
        """to\b|what (?:you|i|to|we|happened (?:today|yesterday|in the news)|time|day)\b|how to (?!draw)|how (?:i|you|we|much|many|old|long|far|tall) (?!.*(?:compar|over time|change|grow|each|every|against))|the (?:way|route|quickest|fastest|time|date|day|news|weather|forecast|score|scores|results?|list|settings?|menu|map|directions?|nearest|closest|best|worst|latest|newest|cheapest|""" +
        """code|answers?|working|workings|recipe|lyrics|exit|door|money|ropes|text|words?|spelling|definition|meaning|quote|sentence|formula|proof|rules|instructions|website|link|page|book|full|rest|next|last|first|previous|original|bill|evidence|receipts?|photos?|video|film|trailer|menu|price|cost)\b(?! (?:of .* (?:over time|since|by|per|each|every)|law))|""" +
        """(?:a|an) (?:recipe|joke|list|way|photo|photograph|video|clip|map|website|web page|film|movie|summary|poem|word|quote|sentence|synonym|link|book|song|formula|proof|good|nice|better|cheap|cheaper|decent|restaurant|hotel|flight|trick|sign|email|essay|letter|cover letter|cv|story|code|function in|python|example|(?:good|quick|simple|worked) example)\b|examples? of\b|(?:good|cheap|nearby|local)\b|all (?:my|the|your)\b)""",
)
private val oneFact = pattern("""^(?:the |its )?(?:population|height|age|capital|price|cost|distance|name|date|weight|temperature|speed|currency|flag code|postcode|address|phone number|number|time zone|size|depth|length|area|president|author|owner) (?:of|in|to|between|from) (?!.*\b(?:over|since|by|each|every|per|and|compared|changes?|grow|months?|years|against|from .* to)\b)""")
private val onAMap = pattern("""\bon (?:a|the|google) maps?\b|\bin (?:french|spanish|german|italian|latin|japanese|words|english|python|java|kotlin|code|chinese|hindi|arabic)$|\bnear (?:me|here|us)\b|\bfor (?:sale|dinner tonight|tonight)\b|\bon (?:youtube|netflix|amazon|the web|google)\b""")

private val mine = pattern("""\b(?:my|our)\b""")
private val questionAboutOne = pattern("""^(?:what's|what is) """)

private val equation = pattern("""^(?:graft|graf|plod|blot|y|f\s*\(\s*x\s*\)|why)\s*(?:=|equals?\b|is\b|\w)""")

private fun draws(asked: String): Boolean {
    if (drawIt.containsMatchIn(asked)) return !notDrawing.containsMatchIn(asked)
    if (notAFormat.containsMatchIn(asked)) return false
    if (makeOne.containsMatchIn(asked) || compareTable.containsMatchIn(asked)) {
        // Jarvis cannot chart his week without being told about it, so "what's the graph of my week" is just talk.
        return !(questionAboutOne.containsMatchIn(asked) && mine.containsMatchIn(asked)) && !pattern("""\bpictures? (?:of|from|with) (?:my|our|me|us)\b""").containsMatchIn(asked)
    }
    if (aFormatFor.containsMatchIn(asked)) return true
    (looksLike.find(asked) ?: howItLooks.find(asked))?.let { return !looksUnseen.containsMatchIn(it.groupValues[1]) }
    if (equation.containsMatchIn(asked)) return exactPicture(asked) != null
    if (questionAboutOne.containsMatchIn(asked)) return false
    val shown = showMe.find(asked)?.groupValues?.get(1) ?: return false
    return !notShown.containsMatchIn(shown) && !oneFact.containsMatchIn(shown) && !onAMap.containsMatchIn(shown)
}

/** "Draw that" and "show me it as a graph" need the reply before. */
private val aboutTheChat = pattern(
    """^(?:draw|sketch|illustrate|animate|simulate|graph|chart|plot|visuali[sz]e|diagram|show me|show|put|turn|make)(?: me)? (?:it|that|this|those|these|them|the same|what you (?:just )?said|your answer|those numbers|the (?:above|numbers|answer|results?|data))\b|""" +
        """^(?:make|draw|give me|show me|create)(?: me)? (?:a|an) $DESCRIBED$PICTURE(?: (?:of|for|from|with|about) (?:it|that|this|those|these|them|those numbers|the above|your answer|what you (?:just )?said))?$""",
)

// ---- A change to the picture on the screen ----

private const val COLOUR = """(?:dark |light |bright |pale |deep )?(?:red|orange|yellow|green|teal|blue|purple|pink|brown|grey|gray|white|black|violet|gold|navy|cyan|turquoise|magenta|colou?rs?)"""
private const val COMPARED = """(?:bigger|larger|smaller|faster|slower|quicker|wider|narrower|taller|shorter|longer|thicker|thinner|brighter|darker|lighter|higher|lower|closer|steeper|flatter|rounder|simpler|clearer|heavier|louder colours|neater|fatter|skinnier|fancier|prettier|nicer|better|colou?rful|detailed|realistic)"""
private const val THING = """(?:it|this|that|them|these|those|both|all|everything|each|every|the|one of|a)"""

private val changeIt = pattern(
    """^(?:also |now |instead )?(?:""" +
        """make (?:it|this|that|them|these|those|both|each|every|all|everything|the|one|another)\b(?! (?:up|a rule|tea|bed|call|coffee|dinner|happen|snappy|stop|so)\b).*|""" +
        """(?:add|insert|include|put|give it|give (?:the|them|each|both)|stick|pop|throw in|bring in|bring back|put in|put back) .+|""" +
        """(?:remove|delete|take away|take out|take off|get rid of|lose|drop|hide|erase|rub out|clear) (?:$THING|labels?|numbers?|axes|sliders?|title|grid|lines?)\b.*|""" +
        """(?:change|swap|replace|switch) (?!the (?:subject|topic|channel|station|song|lights?|bed)|my\b|of\b|places|languages?|to (?:french|spanish|german)|on\b|off\b|your\b).+|""" +
        """turn (?:it|the .+?|them|that|this) (?:$COLOUR|into .+|upside down|round|around|over|clockwise|sideways|by .+|\d+ .+|the other way.*)|""" +
        """(?:move|shift|slide|push|nudge|rotate|flip|spin|tilt|reverse|mirror|stretch|shrink|enlarge|scale|double|halve|extend|shorten|increase|decrease|raise|lower|reduce|lengthen|widen|thicken|colou?r|shade|highlight|fill|label|name|rename|bold|centre|center|align|join|connect|link|sort|order|animate|simplify|speed up|slow down|speed|slow|zoom|pause|mark|show|use|set|start|crop|squash|merge|split|round|number|circle|underline|separate|spread|shuffle|swirl|bounce|fade) (?:$THING|out|in|up|down|left|right|only|more|fewer|less|just|two|three|$COLOUR|radians|degrees|from|labels?|numbers?|by|to|with|as|\d)\b.*|""" +
        """(?:zoom|zoom in|zoom out|speed up|slow down|try again|redo|redraw|undo|flip|reverse|rotate|bigger|undo that|do it again|have another go|start (?:it )?again|start over)|""" +
        """call (?:it|the|this) .+|title it .+|""" +
        """(?:a (?:bit|little|lot|touch|tad) |much |even |way |slightly |far |twice as |half as |not so |less |more |too |it's too |that's too |it is too |that's a bit |it's a bit |it's )?(?:$COMPARED|fast|slow|big|small|high|low|thick|thin|bright|dark|long|short|crowded|messy)(?: (?:please|than that|and .+|as well|on the .+))?|""" +
        """(?:twice|half|double|three times|ten times) (?:as |the )?.+|""" +
        """in $COLOUR(?: (?:and|instead|please|this time|for) ?.*)?|in (?:two|three|different|lots of|more|black and white|greyscale|degrees|radians|centimetres|metres|miles|kilometres|percentages?|pounds|3d)\b.*|$COLOUR(?: (?:instead|please|this time))?|""" +
        """with (?:out |no )?(?!that\b|respect|regards?|it\b|who\b|me\b|you\b).+|without .+|as (?:a |an |two |some )?$DESCRIBED(?:$PICTURE|table|steps|cycle|bars|dots|lines?)\b.*|""" +
        """(?:look at (?:it|that|this) |seen |viewed )?from (?:the )?(?:above|top|below|bottom|underneath|side|front|back|behind|other side)|(?:in )?(?:2|3|two|three)-?d|stop (?:it )?(?:turning|spinning|rotating)|(?:hold|keep) it still|keep (?:it )?(?:turning|spinning|rotating)|""" +
        """(?:from|between) .*(?:\d|zero|one|two|three|four|five|six|seven|eight|nine|ten|hundred|pi)\b.*(?:to|and|until) .+|start(?:ing)? (?:from|at) .+|up to .+|over \d.+|""" +
        """(?:and|plus) (?:a|an|another|one|two|three|some|make|add|in|with|label|colour|put|remove|draw) .+|another .+|""" +
        """(?:fewer|less|more) (?!about\b|on\b|than\b|info|information|detail\b.*about|help|importantly).+|""" +
        """it (?:should|needs?|ought|must|has to|is (?:too|the wrong)|looks? (?:wrong|odd|too)|to be|in|as|going|bit|a bit|$COMPARED)\b.*|let me (?:change|control|adjust|slide|set|move|drag|vary)\b.+|it'?s (?:too|the wrong|going the wrong|upside|back).+|""" +
        """.+ (?:instead|as well|too)$""" +
        """)$""",
)

private val notAChange = pattern(
    """^(?:(?:add|put|include|stick|pop) .*\b(?:to|on|in|into) (?:my|the|our) (?:\w+ )?(?:list|basket|calendar|diary|notes?|playlist|cart|trolley|memory)\b|add up\b|add \d+(?:\.\d+)? (?:and|to|plus) \d+(?:\.\d+)?$|""" +
        """(?:add|set|start|show|change|delete|make|put) (?:a|an|my|the|all|another) (?:\w+ )?(?:timers?|alarms?|reminders?|appointments?|events?|meetings?|volume|brightness|stopwatch|music|radio|kettle|lights?|torch|telly|tv|heating|call|bed)\b|""" +
        """(?:put|turn|switch) (?:the |some |my )?(?:\w+ )?(?:on|off)$|(?:put|turn|switch) (?:on|off)\b|show me\b|use (?:fewer|simpler|shorter|plain|plainer|different) (?:words?|english|language)|""" +
        """(?:order|move|call|mark|round|set|start) (?:me|us|on\b(?! the)|house|my|a pizza|some food)\b|make (?:the|a) (?:tea|bed|dinner|most|call|coffee|list|decision|difference)\b|""" +
        """(?:that|this|it)'s (?:too )?(?:good|great|nice|cool|fine|wrong|right|not)\b.*|it's (?:late|cold|hot|raining|my|a|the \w+ (?:day|week))\b|(?:me|you|i|we) too$|not .* too$|(?:much|a lot|a bit|even|way|far)? ?better$|with .*\?$|""" +
        """.*\b(?:mean|means|stand for|represent)$|more or less|less is more|clear (?:the |this |my )?(?:chat|conversation|history|screen)|start again tomorrow|split the bill|spread the word|double check|link (?:me|up)|show (?:us|off)|name (?:a|an|one|two|three|some|five|ten)\b.*|number of .*|try (?:it )?(?:later|tomorrow)|circle back|fill me in|the .+ of (?:france|spain).*)""",
)

/** "The sun should be yellow", "what if the string were longer?" and "Monday is 5 now" name something in the picture. */
private val aboutAPart = pattern("""^(?:what if |what about if |suppose |imagine )?(?:the |each |every |both |all the )?(.+?) (?:should|shouldn't|needs?|must|ought|is (?:too|now|the wrong|supposed|meant|actually|-?\d)|are (?:too|now|the wrong)|looks? (?:too|wrong|odd)|has to|was|were|had|goes|could|becomes?|gets?|doubled|halved|stopped|=)\b.*$""")
private val takeOut = pattern("""^(?:remove|delete|take (?:out|away|off)|get rid of|hide|drop|lose|erase|make|move|without) (?:the |every |all the )?(.+?)(?: (?:$COLOUR|$COMPARED|up|down|left|right|away))?$""")
private val lookInstead = pattern("""^(?:what about|how about|try) (?:it |making it |a |an )?(?:in $COLOUR|$COLOUR|$COMPARED|with .+|as a .+|$DESCRIBED$PICTURE)$""")
private val onItself = pattern("""^(?:draw|show me|show|see|plot|graph|chart|visuali[sz]e|put) (?:me )?(?:it|that|this|them|the same(?: thing)?|the (?:graph|chart|picture|diagram|plot|curve|drawing|animation|timeline))\b.*\b(?:in|as|from|with|without|bigger|smaller|faster|slower|on|again|between|upside|for|zoomed|instead)\b.*$""")
private val alsoPlot = pattern("""^(?:also |and )?(?:draw|plot|graph|add|put|show(?: me)?) (.+?)(?: (?:as well|too|also|on (?:it|the same (?:graph|axes|chart|plot|picture))|on top|with it|over it|next to it|instead))$""")
private val beside = pattern("""^(?:draw|plot|graph|put|place|show(?: me)?) .+ (?:next to|beside|on|in|under|above|over|behind|around|inside|below|to the (?:left|right) of|through|across) (?:it|them|the (?:same|sky|background|corner|middle|top|bottom|left|right|other side))$""")
private val alsoFirst = pattern("""^also (?:draw|plot|graph|add|put|show|make|label|colou?r)\b""")

private fun changes(asked: String, showing: String): Boolean {
    if (onItself.matches(asked) || lookInstead.matches(asked) || alsoPlot.matches(asked) || beside.matches(asked) || alsoFirst.containsMatchIn(asked)) return true
    if (notAChange.containsMatchIn(asked)) return false
    if (changeIt.matches(asked)) return true
    if (pattern("""^(?:and |now |with )*\W*""").replace(asked, "").let { Maths.read(it) }?.let { "x" in it.letters && it !is Maths.Letter } == true) return true
    val part = (aboutAPart.matchEntire(asked) ?: takeOut.matchEntire(asked))?.groupValues?.get(1)?.lowercase() ?: return false
    val known = Regex("""[\p{L}\d]+""").findAll(showing.lowercase()).map { it.value }.toSet() - setOf("the", "a", "an", "and", "of", "to", "from", "is", "it")
    return Regex("""[\p{L}\d]+""").findAll(part).map { it.value }.filter { it !in setOf("the", "a", "an", "my", "of") }.toList().let { words -> words.isNotEmpty() && words.last().let { it in known || it.removeSuffix("s") in known } }
}
