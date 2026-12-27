package dev.jarvis.astra63

import dev.jarvis.astra63.core.Cores
import dev.jarvis.astra63.core.shareCores
import dev.jarvis.astra63.core.strongCores
import dev.jarvis.astra63.look.figure.Hand
import java.io.File
import java.io.IOException

/**
 * Keeps the voice and the character apart on the processor. Both want its few fast cores at the same moment, and on the
 * same ones the voice fell behind, which was heard as pauses, and the character moved in jerks.
 */
internal object Processor {
    private val cores: Cores? = try {
        System.loadLibrary("face")
        shareCores(strengths())
    } catch (_: LinkageError) {
        null
    }

    /** The phone lets the voice have cores of its own. */
    @Volatile var shared = false
        private set

    /** The voice is making sound just now. */
    @Volatile var voiceWorks = false

    /** The cores that the character may use now, or 0 for wherever the phone likes. */
    val free get() = cores?.takeIf { shared }?.let { if (voiceWorks) it.others else it.all } ?: 0L

    /** How many threads a language model gets: the fast cores, but no more than four, because then they wait for the memory. */
    val threads by lazy { strongCores(strengths()).size.coerceIn(2, 4) }

    /** For the thread that the voice works on, before it starts its other threads, because they stay where it is. */
    fun takeForVoice() {
        cores?.let { shared = Hand.stay(it.voice) }
    }

    /** How much each core can do. Phones tell that only roughly, but it is enough to know the fast ones. */
    private fun strengths(): List<Int> {
        val all = ArrayList<Int>()
        while (true) {
            val core = File("/sys/devices/system/cpu/cpu${all.size}")
            if (!core.exists()) return all
            all += number(File(core, "cpu_capacity"))
                // A core with a lower speed is also a simpler one.
                ?: number(File(core, "cpufreq/cpuinfo_max_freq"))?.let { kHz -> (kHz / 100_000).let { it * it * it } } ?: 0
        }
    }

    private fun number(file: File) = try {
        file.readText().trim().toIntOrNull()
    } catch (_: IOException) {
        null
    }
}
