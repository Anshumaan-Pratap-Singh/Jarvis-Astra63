package dev.jarvis.astra63.core.speaking

/** A voice that the phone's speech engine offers. [language] and [country] are ISO codes such as "en" and "GB". */
data class PhoneVoice(
    val name: String,
    val language: String,
    val country: String,
    val quality: Int,
    val needsNetwork: Boolean,
    val installed: Boolean,
) {
    val british get() = language.lowercase() in setOf("en", "eng") && country.uppercase() in setOf("GB", "GBR", "UK")

    /** Android does not report gender, so only names that are known or say so count. */
    val male: Boolean
        get() {
            val parts = name.lowercase().split(Regex("[^a-z0-9]+"))
            return "female" !in parts && ("male" in parts || parts.any { it in GOOGLE_BRITISH_MEN })
        }
}

/** Google's British male voices, in the order that https://github.com/readium/speech lists them (json/en.json). */
private val GOOGLE_BRITISH_MEN = listOf("rjs", "gbb", "gbd")

/**
 * The installed offline English voice that suits Jarvis best: a British man, then anyone British, then any
 * other English speaker so that a new phone can still talk. Null when every English voice needs a network.
 */
fun chooseVoice(voices: Collection<PhoneVoice>): PhoneVoice? = voices
    .filter { it.installed && !it.needsNetwork && it.language.lowercase() in setOf("en", "eng") }
    .minWithOrNull(
        compareByDescending<PhoneVoice> { it.british }
            .thenByDescending { it.male }
            .thenByDescending { it.quality }
            .thenBy { voice -> GOOGLE_BRITISH_MEN.indexOfFirst { "-$it-" in voice.name.lowercase() } }
            .thenBy { it.name },
    )
