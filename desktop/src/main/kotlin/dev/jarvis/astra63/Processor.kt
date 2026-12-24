package dev.jarvis.astra63

/** How a PC shares out its processor. */
internal object Processor {
    private val all = Runtime.getRuntime().availableProcessors()

    /** Two of these are usually one real core, and a language model gains nothing from the second. */
    val threads = (all / 2).coerceIn(2, 12)

    /** Besides the one that asks for the picture. */
    val drawers = (all / 2 - 1).coerceIn(1, 7)

    /** Only a phone, with its few fast cores, has to keep the voice and the character apart. */
    @Volatile var voiceWorks = false
    fun takeForVoice() = Unit
}
