// A stand-in speech engine for the emulator, which has no offline voice. It is never part of Jarvis.
plugins {
    id("com.android.application")
    kotlin("android")
}

android {
    namespace = "dev.jarvis.testvoice"
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    defaultConfig {
        applicationId = "dev.jarvis.testvoice"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}
