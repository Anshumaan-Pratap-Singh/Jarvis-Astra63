plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val liteRtLmVersion = "0.21.0"

// A side-by-side build has its own name, storage and models, so it never touches an installed Jarvis.
val sideBySide = providers.gradleProperty("sideBySide").isPresent
val appLabel = if (sideBySide) "Jarvis Test" else "Jarvis"

android {
    namespace = "dev.jarvis.astra63"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = if (sideBySide) "dev.jarvis.astra63.compare" else "dev.jarvis.astra63"
        minSdk = 29
        targetSdk = 36
        versionCode = 11
        versionName = "0.4.1"
        buildConfigField("String", "LITERT_LM_VERSION", "\"$liteRtLmVersion\"")
        buildConfigField("String", "APP_LABEL", "\"$appLabel\"")
        manifestPlaceholders["appLabel"] = appLabel
        ndk {
            abiFilters += "arm64-v8a"
            // For CI only: an emulator cannot run the arm64 runtime well enough to test a conversation.
            if (providers.gradleProperty("emulatorAbi").isPresent) abiFilters += "x86_64"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        // What the owner installs. Android runs a debuggable app many times slower, above all its Compose screens.
        release { signingConfig = signingConfigs.getByName("debug") }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.maxHeapSize = "3g" }
        }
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

// LiteRT-LM and MediaPipe each bring a build of LiteRT with the same classes. Keep the one that the models were tested with.
configurations.configureEach { exclude(group = "com.google.ai.edge.litert", module = "litert") }

dependencies {
    implementation(project(":core"))
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.sqlite:sqlite-bundled:2.7.1")
    implementation("com.github.luben:zstd-jni:1.5.7-8@aar")
    implementation("com.k2fsa.sherpa.onnx:sherpa-onnx-static-link-onnxruntime:2.0.4@aar")
    implementation("com.google.mediapipe:tasks-audio:1.5.0")
    implementation("com.google.ai.edge.litertlm:litertlm-android:$liteRtLmVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation(platform("androidx.compose:compose-bom:2025.10.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("org.robolectric:robolectric:4.16")
}
