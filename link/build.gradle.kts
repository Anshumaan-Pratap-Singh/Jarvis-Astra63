// The way between the phone and the computer, over iroh. Both apps use it, each with the native library for its own system.
plugins { kotlin("jvm") }

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    jvmToolchain(21)
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

// iroh is built for Java 21. This module stays at 17, like everything else in the phone's app.
for (path in listOf("compileClasspath", "testCompileClasspath", "testRuntimeClasspath")) {
    configurations.named(path) { attributes.attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 21) }
}

dependencies {
    api(project(":core"))
    // The app adds iroh-android and the PC app adds iroh, in this same version.
    compileOnly("computer.iroh:iroh:2.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    testImplementation("computer.iroh:iroh:2.0.0")
    testImplementation("junit:junit:4.13.2")
}
