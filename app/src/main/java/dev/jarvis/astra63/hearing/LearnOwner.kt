package dev.jarvis.astra63.hearing

import android.content.Context
import dev.jarvis.astra63.core.hearing.FilterFiles
import dev.jarvis.astra63.core.hearing.OwnerVoice
import dev.jarvis.astra63.core.hearing.VoiceLesson
import dev.jarvis.astra63.core.hearing.WINDOW_SAMPLES
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Listens while the owner reads something aloud, and returns what the filter has to know of their voice, or null if there was
 * too little of it. The sound itself is forgotten.
 *
 * @param onHeard Gets how much of it is there, from 0 to 1.
 */
internal suspend fun learnOwner(context: Context, files: FilterFiles, detector: File, onHeard: (Float) -> Unit): OwnerVoice? = withContext(Dispatchers.Default) {
    val lesson = VoiceLesson()
    SpeechFinder(detector).use { speech ->
        // The same way in as for listening, so that the voice sounds the same later.
        Microphone.open(context).use { microphone ->
            val samples = ShortArray(WINDOW_SAMPLES)
            do {
                microphone.read(samples)
                val window = FloatArray(WINDOW_SAMPLES) { samples[it] / 32_768f }
                val more = lesson.accept(window, speech.probability(window))
                onHeard(lesson.heard)
            } while (more)
        }
    }
    lesson.sample()?.let { OwnerFilter.learn(files, it) }
}
