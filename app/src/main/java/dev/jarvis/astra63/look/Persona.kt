package dev.jarvis.astra63.look

/** Jarvis as he is until the owner asks for something else: a blue ball of dots in the deep sea. */
internal object Persona {
    const val NAME = "Saraswati"

    /** What is behind him, and the colours of the app. */
    val room = nerves(0x3CC0FF, 0x9FE4FF, 0xFFA233)
    val field get() = room.field
}
