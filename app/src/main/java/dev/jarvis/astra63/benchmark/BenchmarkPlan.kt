package dev.jarvis.astra63.benchmark

/** Synthetic prompts. No real person or conversation appears in them. */
internal enum class Prompt(val label: String, val text: String) {
    SHORT("Short prompt", "Explain how a rainbow forms in 120 words for a school science class."),

    // Imitates a voice request that carries a profile, a session summary, recent turns and memories.
    LONG(
        "Long prompt",
        """
        You are a voice assistant. Reply in two or three short spoken sentences. Use only the notes that help with the question.

        Profile
        The user is called Sam. Sam works at a garden centre, lives in a small flat with a housemate called Priya, and prefers short answers in British English. Sam uses kilometres and Celsius.

        Session summary
        Earlier today Sam asked how long to boil an egg, set a timer for eight minutes, and asked for a film to watch with Priya. Sam chose a comedy and said that the last suggestion was too long. Sam then asked about the weather for the weekend. You said that you could not check the forecast without web search, and Sam said that the radio had promised rain on Saturday morning and a dry, windy afternoon.

        Recent turns
        Sam: I might go walking on Saturday instead of staying in.
        Assistant: That sounds good. A coastal route would suit a windy afternoon if you stay back from the edge.
        Sam: Priya wants to come too, but she has never done a long walk.
        Assistant: Pick something under ten kilometres with a café near the halfway point.
        Sam: We found one that is nine kilometres and starts at the harbour.
        Assistant: Nine kilometres is a steady three hours with a stop for lunch.

        Saved memories
        1. Sam's walking boots leak at the left heel, and the new pair arrives next month.
        2. Sam gets cold hands and keeps spare gloves in the hall cupboard.
        3. Priya does not eat meat and likes cheese and pickle sandwiches.
        4. Sam's phone battery drains quickly in cold weather, and the power bank is in the desk drawer.
        5. The bus from the flat to the harbour leaves at twenty past each hour and only takes contactless payment.

        Rules
        Do not list every note. Do not mention that you were given notes. If something could spoil the day, say it first. Do not invent a forecast, a shop or a price. If the question is unclear, ask one short question.

        Question
        Sam: We are leaving at about nine on Saturday. What are the most important things for us to pack?
        """.trimIndent(),
    ),
}

/** One run inside a benchmark. A warm-up run is reported but left out of every median. */
internal data class Step(val prompt: Prompt, val drafting: Boolean, val warmUp: Boolean = false)

/** How to start the engine. Later attempts are fallbacks for earlier ones. */
internal data class Attempt(val backend: String, val drafting: Boolean) {
    val label get() = if (drafting) "$backend with drafting" else backend
}

/** With [chip] off only the processor is tried. */
internal fun attempts(drafts: Boolean, chip: Boolean = true): List<Attempt> = listOfNotNull(
    Attempt("GPU", drafting = true).takeIf { drafts && chip },
    Attempt("GPU", drafting = false).takeIf { chip },
    Attempt("CPU", drafting = false),
)

// Plain decoding runs first, so a drafting fault cannot hide the baseline.
internal fun quickSteps(drafting: Boolean): List<Step> = listOfNotNull(
    Step(Prompt.SHORT, drafting = false, warmUp = true),
    Step(Prompt.SHORT, drafting = false),
    Step(Prompt.SHORT, drafting = true).takeIf { drafting },
    Step(Prompt.LONG, drafting),
)

private val sentenceEnd = Regex("""[.!?]["”’)]*\s""")

/** Whether streamed text holds a whole first sentence, which is when a voice could start speaking. */
internal fun hasFirstSentence(text: CharSequence, finished: Boolean = false): Boolean {
    val reply = text.trimStart()
    if (sentenceEnd.containsMatchIn(reply)) return true
    return finished && reply.trimEnd().trimEnd('"', '”', '’', ')').lastOrNull() in setOf('.', '!', '?')
}
