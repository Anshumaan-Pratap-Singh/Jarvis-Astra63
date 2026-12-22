package dev.jarvis.astra63.core.speaking

import dev.jarvis.astra63.core.ModelFile

/** Kokoro 82M: 54 voices, of which Jarvis offers the British men. Apache-2.0, and downloadable without an account. */
val BritishVoiceModel = ModelFile(
    name = "kokoro_int8_gpu_fp16.litertlm", // The engine recognises the model by this name.
    url = "https://huggingface.co/litert-community/Kokoro-82M/resolve/" +
        "bf1c2405642aa310bd210205c22d3ae1abc253fb/kokoro_int8_gpu_fp16.litertlm",
    bytes = 294_750_530L,
    sha256 = "1ef178b127ec48c737daf17eabb4cea5f6b3ffbc510aced270fe5c267bbeac52",
)

enum class BritishSpeaker(val id: String) {
    George("bm_george"), Fable("bm_fable"), Lewis("bm_lewis"), Daniel("bm_daniel");

    companion object {
        fun named(name: String?) = entries.find { it.name == name } ?: George
    }
}
