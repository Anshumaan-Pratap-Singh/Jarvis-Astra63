package dev.jarvis.astra63.measure

import dev.jarvis.astra63.core.speaking.VoiceModels
import java.io.File

/** Downloads the characters' voices into [folder], with the quicker copy that the app makes. voice-speed.py compares them. */
suspend fun fetchVoices(folder: File) {
    val voices = VoiceModels(folder)
    voices.download { }
    val files = checkNotNull(voices.installed())
    val began = System.nanoTime()
    check(files.quick(File(folder, "voice-quick.onnx")) != files) { "There is no quicker copy." }
    println("Made the quicker copy in ${(System.nanoTime() - began) / 1_000_000} ms")
}
