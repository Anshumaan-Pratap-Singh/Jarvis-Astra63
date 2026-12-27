package dev.jarvis.astra63.droid

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.nativeCanvas as skia
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font as Letters
import dev.jarvis.astra63.droid.content.Context
import dev.jarvis.astra63.droid.graphics.Canvas

// What the files that come from the phone's app expect from Android. Each of these is as small as it can be.

internal val androidx.compose.ui.graphics.Canvas.nativeCanvas get() = Canvas(skia)
internal val LocalContext = staticCompositionLocalOf<Context> { error("No folder to keep things in") }

/** A font from the app's own files. */
internal fun Font(name: String, weight: FontWeight): Font = Letters("font/$name.ttf", weight)
