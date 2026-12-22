// Asks the app's own models to draw, on a computer. Not part of the app.
plugins {
    kotlin("jvm")
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    jvmToolchain(21)
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

application { mainClass = "dev.jarvis.astra63.measure.MeasureKt" }

dependencies {
    implementation(project(":core"))
    // The same version as the app.
    implementation("com.google.ai.edge.litertlm:litertlm-jvm:0.21.0")
    implementation("com.google.code.gson:gson:2.14.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
}
