package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.chat.LiteRtBrain
import dev.jarvis.astra63.core.ComputerModels
import dev.jarvis.astra63.core.HearingEvent
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.hearing.HearingModels
import dev.jarvis.astra63.core.hearing.SAMPLE_RATE
import dev.jarvis.astra63.core.hearing.echoes
import dev.jarvis.astra63.core.speaking.ChosenVoice
import dev.jarvis.astra63.core.speaking.Utterance
import dev.jarvis.astra63.core.speaking.VoiceModels
import dev.jarvis.astra63.droid.content.Context
import dev.jarvis.astra63.hearing.SherpaEars
import dev.jarvis.astra63.hearing.Sound
import dev.jarvis.astra63.speaking.OwnTalker
import dev.jarvis.astra63.speaking.PcSpeaker
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield

/**
 * Tries out a language model without any window: `Jarvis check <id> <file> [Processor|Chip] [photo]`. For the build, and for finding out
 * why a model doesn't start on some PC. With a photo it is asked what is in that instead. Returns 0 when it answered.
 */
internal fun check(arguments: List<String>): Int = runBlocking {
    if (arguments.firstOrNull() == "voice") return@runBlocking checkVoice(File(arguments.getOrNull(1) ?: return@runBlocking 2), aloud = arguments.getOrNull(2) == "aloud")
    val model = ComputerModels.find { it.id == arguments.getOrNull(0) } ?: return@runBlocking 2.also { println("Models: ${ComputerModels.joinToString { it.id }}") }
    val file = File(arguments.getOrNull(1) ?: return@runBlocking 2)
    useOwnLibraries()
    println("Shader compiler: ${if (loadShaderCompiler()) "loaded" else "not here"}")
    val brain = LiteRtBrain(File(System.getProperty("java.io.tmpdir"), "jarvis-check"), Jarvis::contextOf) { println("Nonsense on the graphics card") }
    brain.load(model, file, Jarvis.placeFor(model, WorksOn.named(arguments.getOrNull(2))))
    println(brain.state.value)
    if (brain.state.value !is BrainState.Ready) return@runBlocking 1
    val photo = arguments.getOrNull(3)?.let { File(it).readBytes() }
    val question = if (photo == null) "What is the capital of France?" else "What is in this photo?"
    val answer = try {
        brain.reply(Prompt(1, "You are a helpful assistant. Answer in one short sentence.", emptyList(), question, photo = photo)).toList().joinToString("")
    } catch (failure: PartFailure) {
        println(failure.message)
        return@runBlocking 1
    }
    println(answer)
    println(brain.lastReply)
    brain.unload()
    if (if (photo == null) "Paris" in answer else answer.isNotBlank()) 0 else 1
}

/**
 * Tries out his voice and his ears without any window: `Jarvis check voice <folder> [aloud]`. The three say a sentence each, and
 * the ears have to understand it. What isn't in the folder yet is downloaded. When it is said [aloud], it goes through the
 * loudspeaker and the microphone, and otherwise straight from one to the other.
 */
private suspend fun checkVoice(folder: File, aloud: Boolean): Int = coroutineScope {
    useOwnLibraries()
    val voices = VoiceModels(File(folder, "voices")).run { installed() ?: download { }.let { installed() } } ?: return@coroutineScope 2
    val hearing = HearingModels(File(folder, "hearing")).run { installed() ?: download { } }
    for ((name, files) in listOf("download" to voices, "quicker copy" to voices.quick(File(folder, "voice-quick.onnx")))) {
        OwnTalker.start(files, ChosenVoice.Iris.manner, 1f, OwnTalker.BEST_STEPS, own = { emptyMap() }, patient = true).use { println("The $name makes ${"%.1f".format(it.pace)} seconds of speech in a second") }
    }
    val ears = SherpaEars(Context(folder), hearing)
    var understood = 0
    for ((who, says) in listOf(ChosenVoice.Iris to "Good morning. The weather is lovely outside.", ChosenVoice.Plato to "Every good answer begins with a question.", ChosenVoice.Brahma to "The river flows slowly to the sea.")) {
        val talker = OwnTalker.start(voices.quick(File(folder, "voice-quick.onnx")), who.manner, 1f, OwnTalker.BEST_STEPS, own = { emptyMap() })
        val made = talker.make(says).filterIsInstance<Utterance.Sound>().first()
        println("${who.name} makes ${"%.1f".format(Locale.UK, talker.pace)} seconds of speech in a second")
        val heard = Channel<String>(Channel.UNLIMITED)
        val opened = CompletableDeferred<Unit>()
        val follow: (HearingEvent) -> Unit = { event ->
            opened.complete(Unit)
            if (event is HearingEvent.Heard) heard.trySend(event.text)
        }
        val listens = launch { if (aloud) ears.listen(onEvent = follow) else ears.listen(700, Given(made), follow) }
        if (aloud) launch {
            opened.await()
            PcSpeaker(made.samplesPerSecond).use { speaker ->
                speaker.play(made.samples)
                while (speaker.heard() < made.samples.size - made.samplesPerSecond / 4) delay(50)
                delay(400)
            }
        }
        val words = withTimeoutOrNull(60_000) {
            var all = heard.receive()
            while (all.length < says.length * 3 / 4) all += " " + (withTimeoutOrNull(4_000) { heard.receive() } ?: break)
            all
        }
        listens.cancelAndJoin()
        talker.close()
        val good = words != null && echoes(words, says)
        println("  said: $says\n  heard: $words${if (good) "" else "   NOT UNDERSTOOD"}")
        if (good) understood++
    }
    ears.close()
    println("Understood $understood of 3")
    if (understood == 3) 0 else 1
}

/** [made] as if a microphone had heard it, and silence after that. */
private class Given(made: Utterance.Sound) : Sound {
    private val step = made.samplesPerSecond.toDouble() / SAMPLE_RATE
    private val samples = ShortArray((made.samples.size / step).toInt()) { i ->
        // The mean of what lies in between, so that high sounds don't turn into others.
        val from = (i * step).toInt()
        val to = ((i + 1) * step).toInt().coerceIn(from + 1, made.samples.size)
        ((from until to).sumOf { made.samples[it].toInt() } / (to - from)).toShort()
    }
    private var at = 0

    override suspend fun read(samples: ShortArray) {
        yield()
        for (i in samples.indices) samples[i] = this.samples.getOrElse(at++ - SAMPLE_RATE / 2) { 0 }
    }

    override suspend fun end() = Unit
}
