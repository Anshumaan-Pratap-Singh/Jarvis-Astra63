package dev.jarvis.astra63.droid.provider

internal object Settings {
    object Global {
        const val ANIMATOR_DURATION_SCALE = "animator_duration_scale"
        @Suppress("UNUSED_PARAMETER") fun getFloat(from: Any, name: String, other: Float) = other
    }
}
