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
    val male get() = "male" in parts || parts.any { it in GOOGLE_BRITISH_MEN }
    val female get() = "female" in parts || parts.any { it in GOOGLE_BRITISH_WOMEN }

    private val parts get() = name.lowercase().split(Regex("[^a-z0-9]+"))

    /** Google's name for the person, such as "gbb". */
    internal fun isGoogle(person: String) = person in parts
}

/** Google's British voices, in the order that https://github.com/readium/speech lists them (json/en.json). */
private val GOOGLE_BRITISH_MEN = listOf("rjs", "gbb", "gbd")
private val GOOGLE_BRITISH_WOMEN = listOf("gba", "gbc", "gbg")

/** Which of Google's voices each speaker tries first, so that two of them don't sound the same. */
private fun Speaker.order() = when (this) {
    Speaker.Iris -> GOOGLE_BRITISH_WOMEN
    Speaker.Clara -> GOOGLE_BRITISH_WOMEN.reversed()
    Speaker.Jarvis, Speaker.Arthur -> GOOGLE_BRITISH_MEN
    Speaker.Marcus -> GOOGLE_BRITISH_MEN.reversed()
    Speaker.Theo -> listOf("gbb", "rjs", "gbd")
}

/**
 * The installed offline English voice that suits [speaker] best: a British man or woman as the speaker is, then anyone
 * British, then any other English speaker so that a new phone can still talk. Null when every English voice needs a network.
 */
fun chooseVoice(voices: Collection<PhoneVoice>, speaker: Speaker = Speaker.Jarvis): PhoneVoice? {
    val order = speaker.order()
    val woman = order.first() in GOOGLE_BRITISH_WOMEN
    return voices
        .filter { it.installed && !it.needsNetwork && it.language.lowercase() in setOf("en", "eng") }
        .minWithOrNull(
            compareByDescending<PhoneVoice> { it.british }
                .thenByDescending { if (woman) it.female else it.male }
                // One that says nothing is more likely to fit than one that is known not to.
                .thenBy { if (woman) it.male else it.female }
                .thenByDescending { it.quality }
                .thenBy { voice -> order.indexOfFirst(voice::isGoogle).let { if (it < 0) order.size else it } }
                .thenBy { it.name },
        )
}
