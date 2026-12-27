plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val liteRtLmVersion = "0.21.0"

// A side-by-side build has its own name, storage and models, so it never touches an installed Saraswati.
val sideBySide = providers.gradleProperty("sideBySide").isPresent
val appLabel = if (sideBySide) "Saraswati Test" else "Saraswati"

android {
    namespace = "dev.jarvis.astra63"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = if (sideBySide) "dev.jarvis.astra63.compare" else "dev.jarvis.astra63"
        minSdk = 29
        targetSdk = 36
        versionCode = 59
        versionName = "0.4.6-preview42"
        buildConfigField("String", "LITERT_LM_VERSION", "\"$liteRtLmVersion\"")
        buildConfigField("String", "APP_LABEL", "\"$appLabel\"")
        manifestPlaceholders["appLabel"] = appLabel
        externalNativeBuild { cmake { arguments += "-DANDROID_STL=c++_static" } }
        ndk {
            abiFilters += "arm64-v8a"
            // For CI only: an emulator cannot run the arm64 runtime well enough to test a conversation.
            if (providers.gradleProperty("emulatorAbi").isPresent) abiFilters += "x86_64"
        }
    }

    // Draws the characters on the processor, so that the language model has the graphics chip to itself.
    ndkVersion = "27.2.12479018"
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" } }

    // iroh brings its libraries for computers along, which take 30 MB and are no use here.
    // sherpa-onnx and ONNX Runtime both have the same file for old Intel tablets, which the app isn't made for.
    packaging {
        // The last are 8 MB of tables for signatures that no PDF file has.
        resources { excludes += listOf("**/*.dll", "**/*.dylib", "linux-*/**", "org/bouncycastle/pqc/**") }
        jniLibs { excludes += "lib/x86/**" }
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
            all {
                it.maxHeapSize = "3g"
                // What ran before in the same process changes how much memory drawing takes, so each class gets one of its own.
                it.setForkEvery(1)
                // Robolectric fetches its own Android, and Maven Central often answers GitHub's machines with "too many requests".
                it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
                it.systemProperty("robolectric.dependency.repo.id", "google-maven-central")
            }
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

// iroh is built for Java 21, and Android's tools translate it like everything else.
configurations.configureEach {
    if (name.endsWith("CompileClasspath") || name.endsWith("RuntimeClasspath")) attributes.attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 21)
}

dependencies {
    implementation(project(":core"))
    implementation(project(":link"))
    // The way to the owner's PC. Android has its own copies of the native parts.
    implementation("computer.iroh:iroh-android:2.0.0")
    // Reads the PC's code from a photo. Google's scanner would bring a usage reporter along.
    implementation("com.google.zxing:core:3.5.3")
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.sqlite:sqlite-bundled:2.7.1")
    implementation("com.github.luben:zstd-jni:1.5.7-8@aar")
    implementation("com.k2fsa.sherpa.onnx:sherpa-onnx-static-link-onnxruntime:2.0.4@aar")
    // Hears a sentence again. sherpa-onnx has the same inside, but does not say how sure it is.
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")
    implementation("com.google.ai.edge.litertlm:litertlm-android:$liteRtLmVersion")
    // Runs the image model. LiteRT-LM brings the same version along, and only its classes have to be named here.
    implementation("com.google.ai.edge.litert:litert-api:2.5.0")
    implementation("com.google.android.gms:play-services-auth:22.0.0")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation(platform("androidx.compose:compose-bom:2025.10.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("org.robolectric:robolectric:4.16")
}
