package dev.jarvis.astra63.core.films

import dev.jarvis.astra63.core.images.ImageWish
import dev.jarvis.astra63.core.images.VERB
import dev.jarvis.astra63.core.images.exact
import dev.jarvis.astra63.core.images.followUp
import dev.jarvis.astra63.core.images.fromChat
import dev.jarvis.astra63.core.images.pattern
import dev.jarvis.astra63.core.images.wantsNothing
import dev.jarvis.astra63.core.visual.asked
import dev.jarvis.astra63.core.visual.drawnIn
import dev.jarvis.astra63.core.visual.exactPicture
import dev.jarvis.astra63.core.visual.filmIn
import dev.jarvis.astra63.core.visual.hasNumbers
import dev.jarvis.astra63.core.visual.paintingIn
import dev.jarvis.astra63.core.visual.readyPicture

/** What the owner wants from the part that makes films. */
internal sealed interface FilmWish {
    /** It has nothing to do with the picture on the screen. */
    val isNew get() = this is New || this is FromChat || this is Spoken || this is Drawn && of != null

    /**
     * @property of What it should show, or nothing when that wasn't said.
     * @property told It has a story, so somebody tells it.
     * @property seconds How long it should be, if the owner said so.
     * @property sure Only a film will do, and not a drawing that moves.
     */
    data class New(val of: String, val told: Boolean, val seconds: Int? = null, val sure: Boolean = true) : FilmWish

    /** A film about what was just talked about, in the owner's words. */
    data class FromChat(val words: String, val seconds: Int?) : FilmWish

    /** The image on the screen begins to move. */
    data object Alive : FilmWish

    /** Something about the film on the screen should be different. */
    data class Change(val words: String) : FilmWish

    /** The film on the screen, but this long. */
    data class Lasting(val seconds: Int) : FilmWish

    /** The same description once more. */
    data object Again : FilmWish

    /**
     * A drawing as a film.
     *
     * @property of What is drawn for it, or null for the drawing on the screen.
     */
    data class Drawn(val of: String?, val seconds: Int?) : FilmWish

    /**
     * A character says something in a film.
     *
     * @property who His name, or null for the one who is on the screen.
     * @property words What he says, word for word, if the owner wants that.
     * @property about Otherwise what he should do, such as "telling a joke".
     * @property debate Everybody says again what they said in the debate just now.
     */
    data class Spoken(val who: String?, val words: String?, val about: String, val seconds: Int?, val debate: Boolean = false) : FilmWish
}

/** What Jarvis asks when nobody said what a film should show. The next thing that the owner says is taken for it. */
internal const val WHAT_TO_FILM = "What should the film show?"

/** What Jarvis says to a wish that he won't fulfil. */
internal const val NO_SUCH_FILM = "I don’t make films like that. Ask me for something else."

/** These always have a story. */
private const val STORY = """(?:(?:short )?movies?|short films?|(?:movie |film )?trailers?|(?:short |bedtime |animated |video )*(?:story|stories)|music videos?|cartoon (?:film|movie|episode)s?|documentar(?:y|ies))"""
private const val FILM = """(?:(?:short |little |quick |ai )*(?:videos?(?: ?clips?)?|clips?|films?|film clips?|reels?|gifs?)|time ?-?lapses?(?: videos?)?)"""

/** A drawing made of lines can move as well, and is better for anything that has to be exact. */
private const val EITHER = """(?:(?:short |little |quick )*(?:animations?|animated (?:videos?|films?|clips?|pictures?|images?|movies?|shorts?)))"""
private const val HOW = """((?:(?!(?:of|for|with|that|and|my|our|your|his|her|their|the|this|these|those|any|all|about|how|what|why)\b)[\w-]+(?: and [\w-]+)?[ ,]+){0,4}?)"""
private const val TELLS = """(?: ?[:,-]? ?(about|where|in which|that tells|telling|that explains|explaining)\b ?(.+))"""
private const val SHOWS = """(?:(?: ?[:,-]? ?(?:of|showing|that shows?|depicting)\b| ?:) (.+)| ((?:with|for|in|on|at)\b.+))"""

private val making = pattern("""^(?:$VERB|film|shoot|record)(?: (?:me|us))? (?:(?:a|an|another|one|some|new|the)\b ?)*$HOW($STORY|$FILM|$EITHER)(?:$TELLS|$SHOWS)?$""")
private val naming = pattern("""^(?:a|an|another) $HOW($STORY|$FILM|$EITHER)(?:$TELLS|$SHOWS)$""")
private val filming = pattern("""^film ((?:a|an|the|some|two|three)\b.+)$""")
private const val IT = """(?:it|this|that|him|her|them|(?:the|this|that) (?:image|picture|painting|photo|scene))"""
private const val ANY = """(?:video|film|clip|movie|gif|animation)"""
private val alive = pattern(
    """^(?:(?:animate|bring to life|film) $IT|bring $IT (?:to life|alive|into life)|""" +
        """(?:make|let|have) $IT (?:move|alive|come alive|come to life|into an? .*|an? $ANY)|(?:turn|make|change|convert) $IT in ?to an? (?:\w+ )?$ANY|""" +
        """(?:now |and )?(?:as )?an? $ANY(?: (?:of|from) $IT)?|$VERB (?:me )?an? (?:\w+ )?$ANY (?:of|from|out of|with) $IT)$""",
)

private const val NUMBER = """(\d{1,3}|one|two|three|four|five|six|seven|eight|nine|ten|twelve|fifteen|twenty|thirty|forty|forty-five|sixty|half a|a|an)"""
private val length = pattern("""[ ,]*(?:\b(?:for|of|lasting|that lasts|that is|that's|about|around|in|with a length of) )?\b$NUMBER(?:[ -](second|sec|minute|min)s?)\b(?:[ -]long)?""")
private val longer = pattern("""^(?:(?:make|have|let) (?:it|this|that|the (?:film|video|clip|movie)) (?:last )?)?(?:a (?:bit|little|lot) |much |even )?(longer|shorter)$""")
private val lasting = pattern("""^(?:(?:make|have|let|it should|should) ?(?:it|this|that|the (?:film|video|clip|movie))? ?(?:be |last |go on )?|the same (?:for|in) |but )?$""")
private val numbers = mapOf("a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "twelve" to 12, "fifteen" to 15, "twenty" to 20, "thirty" to 30, "forty" to 40, "forty-five" to 45, "sixty" to 60)

/**
 * What [request] wants from the part that makes films, or null when it wants something else.
 *
 * @param showing The source of the picture in the latest reply.
 * @param before What Jarvis said last.
 */
internal fun filmWish(request: String, showing: String? = null, before: String? = null): FilmWish? {
    val asked = request.asked()
    if (asked.none { it.isLetterOrDigit() } || asked.length > 900) return null
    val seconds = secondsIn(asked)
    val rest = if (seconds == null) asked else length.replaceFirst(asked, " ").replace(Regex(" +"), " ").trim()
    spokenWish(rest, seconds, before)?.let { return it }
    if (filmsDrawing(rest, showing)) return FilmWish.Drawn(null, seconds)
    if (before == WHAT_TO_FILM && !wantsNothing(asked)) return newIn(rest) ?: if (mustBeDrawn(rest)) FilmWish.Drawn(rest, seconds) else FilmWish.New(rest, told = false, seconds)
    if (paintingIn(showing) != null && alive.matches(rest)) return FilmWish.Alive
    if (filmIn(showing) != null) {
        longer.matchEntire(asked)?.let { return FilmWish.Lasting(if (it.groupValues[1].startsWith("l", true)) LONG else SHORT) }
        if (seconds != null && lasting.matches(rest)) return FilmWish.Lasting(seconds)
        if (newIn(rest) == null) when (val wish = followUp(request, drawnIn(showing) ?: showing)) {
            ImageWish.Again -> return FilmWish.Again
            is ImageWish.Change -> return FilmWish.Change(wish.words)
            else -> Unit
        }
    }
    val new = newIn(rest) ?: return null
    if (new.sure && mustBeDrawn(new.of)) return FilmWish.Drawn(new.of, seconds)
    return if (fromChat.containsMatchIn(new.of)) FilmWish.FromChat(asked, seconds) else new.copy(seconds = seconds)
}

private fun secondsIn(asked: String): Int? = length.find(asked)?.let { found ->
    val number = found.groupValues[1].lowercase()
    val minutes = found.groupValues[2].startsWith("m", true)
    (if (number == "half a") 30 else (number.toIntOrNull() ?: numbers[number] ?: return null) * if (minutes) 60 else 1).coerceIn(3, LONGEST)
}

private val moving = pattern(EITHER)
private val telling = pattern(STORY)
private val tale = pattern("""^(?:the |a )?(?:\w+ )?(?:story|tale|history|life|adventures?)\b""")

private fun newIn(asked: String): FilmWish.New? {
    filming.matchEntire(asked)?.let { return FilmWish.New(it.groupValues[1], told = false) }
    val (how, kind, tells, told, shown, joined) = (making.matchEntire(asked) ?: naming.matchEntire(asked) ?: return null).destructured
    val about = told.ifEmpty { shown }.ifEmpty { joined }.trim()
    val either = moving.matches(kind)
    // What has to be right is drawn, and moves as well.
    if (either && (exact.containsMatchIn(about) || hasNumbers(about) || exactPicture(asked) != null || readyPicture(asked) != null || readyPicture("draw $about") != null)) return null
    val story = telling.matches(kind) || tells.isNotEmpty() || tale.containsMatchIn(about)
    val manner = how.trim().trimEnd(',').let { if (it.isEmpty() || about.isEmpty()) "" else ", $it" }
    val style = if (either || "cartoon" in kind.lowercase()) ", animated film" else ""
    return FilmWish.New(about.removePrefix("with ").removePrefix("for ") + manner + if (about.isEmpty()) "" else style, story, sure = !either)
}

/** A film is never longer than this, because each place in it takes a phone about a minute to make. */
internal const val LONGEST = 60
private const val LONG = 30
private const val SHORT = 6
