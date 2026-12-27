package dev.jarvis.astra63.core.actions

import java.text.Normalizer
import java.util.Locale

/** Which installed apps fit a spoken name. */
internal sealed interface AppMatch {
    data class One(val app: InstalledApp) : AppMatch

    /** Too close to call, or not close enough to open without asking. */
    data class Ask(val apps: List<InstalledApp>) : AppMatch
    data object None : AppMatch
}

private const val CERTAIN = 0.85
private const val POSSIBLE = 0.65

internal fun matchApp(spoken: String, apps: List<InstalledApp>): AppMatch {
    val query = appWords(spoken)
    if (query.isEmpty()) return AppMatch.None
    val scored = apps.distinctBy { it.id }.map { it to score(query, appWords(it.name)) }
        .filter { it.second >= POSSIBLE }.sortedWith(compareBy({ -it.second }, { it.first.name.length }))
    val best = scored.firstOrNull()?.second ?: return AppMatch.None
    val close = scored.filter { if (best == 1.0) it.second == 1.0 else best - it.second < 0.1 }.map { it.first }
    return if (best >= CERTAIN && close.size == 1) AppMatch.One(close.single()) else AppMatch.Ask(close.take(3))
}

private val makers = setOf("google", "microsoft", "samsung", "mi", "xiaomi", "amazon", "adobe")

private fun appWords(name: String): List<String> = Spoken.of(
    Normalizer.normalize(name, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase(Locale.ROOT)
).tokens.filterNot { it == "app" }

private fun score(query: List<String>, label: List<String>): Double {
    if (label.isEmpty()) return 0.0
    val asked = query.joinToString("").replace("whatsup", "whatsapp")
    val name = label.joinToString("")
    if (asked == name) return 1.0
    // "Maps" is Google Maps, and "Google Chrome" is Chrome.
    val plainQuery = query.withoutMaker()
    val plainLabel = label.withoutMaker()
    if (plainQuery == plainLabel && (plainQuery == query || plainLabel == label)) return 0.95
    if (soundOf(asked) == soundOf(name) && name.length > 3) return 0.95
    // "YouTube" must not open YouTube Music without asking.
    val partial = label.containsRun(query) || query.containsRun(label) && name.length > 2
    if (minOf(asked.length, name.length) < 4) return if (partial) 0.7 else 0.0
    val longest = maxOf(asked.length, name.length)
    val alike = 1.0 - editDistance(asked, name).toDouble() / longest
    return maxOf(if (partial) 0.7 else 0.0, if (longest < 6) minOf(alike, 0.8) else alike)
}

private fun List<String>.withoutMaker() = if (size > 1 && first() in makers) drop(1) else this

private fun List<String>.containsRun(part: List<String>) = windowed(part.size).any { it == part }

/** Spellings that sound the same: "tick tock" and "TikTok", "net flicks" and "Netflix". */
private fun soundOf(word: String) = word.replace("x", "ks").replace("ck", "k").replace("ph", "f").replace("cs", "ks")
    .replace("c", "k").replace("q", "k").replace("z", "s").replace("ie", "y").replace("ee", "i").replace("i", "y")
    .replace(Regex("(.)\\1+"), "$1")

internal fun editDistance(a: String, b: String): Int {
    var previous = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val current = IntArray(b.length + 1)
        current[0] = i
        for (j in 1..b.length) {
            current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        }
        previous = current
    }
    return previous[b.length]
}
