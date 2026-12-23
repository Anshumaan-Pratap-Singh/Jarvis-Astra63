import java.security.MessageDigest
import java.util.zip.ZipInputStream
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// Jarvis for a PC. It looks like the phone's app because it is made of the same files.
plugins {
    kotlin("jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

val phone = rootProject.file("app/src/main")

/** What the PC takes from the phone's app as it is. */
val shared = listOf(
    "Chip.kt", "benchmark/BenchmarkFailure.kt", "benchmark/BenchmarkPlan.kt",
    "chat/HistoryFile.kt", "chat/LiteRtBrain.kt", "chat/Wave.kt",
    "look/Fill.kt", "look/Glass.kt", "look/Living.kt", "look/Maths.kt", "look/Palette.kt", "look/Persona.kt", "look/Plate.kt", "look/Rise.kt", "look/Room.kt",
    "look/Theme.kt", "look/Words.kt",
    "look/figure/Acting.kt", "look/figure/Air.kt", "look/figure/BrahmaFigure.kt", "look/figure/Coat.kt", "look/figure/Figure.kt", "look/figure/Gl.kt", "look/figure/HandGl.kt", "look/figure/Faces.kt",
    "look/figure/IrisFigure.kt", "look/figure/Outfit.kt", "look/figure/PlatoFigure.kt", "look/figure/Shape.kt", "look/figure/Space.kt", "look/figure/Theatre.kt",
    "memory/BundledSql.kt", "visual/*.kt",
)

/** The few parts of Android that these files need are in the package `droid`, made for a PC. */
val share by tasks.registering(Sync::class) {
    from(phone.resolve("java/dev/jarvis/astra63")) { include(shared) }
    into(layout.buildDirectory.dir("shared"))
    filter { line ->
        // Some of these files name things that they don't use, and that a PC doesn't have.
        if (line in setOf("import android.widget.Button", "import dev.jarvis.astra63.settings.describe", "import dev.jarvis.astra63.benchmark.toJson")) null
        else line.replace(Regex("^import android\\."), "import dev.jarvis.astra63.droid.")
            .replace("import androidx.compose.ui.graphics.nativeCanvas", "import dev.jarvis.astra63.droid.nativeCanvas")
            .replace("import androidx.compose.ui.platform.LocalContext", "import dev.jarvis.astra63.droid.LocalContext")
            .replace(Regex("^import androidx\\.compose\\.ui\\.text\\.font\\.Font$"), "import dev.jarvis.astra63.droid.Font")
            .replace("This phone", "This PC")
    }
}

/** The letters and what the characters are made of, also straight from the phone's app. */
val furnish by tasks.registering(Sync::class) {
    from(phone.resolve("assets/figures")) { into("figures") }
    from(phone.resolve("res/font")) { into("font") }
    into(layout.buildDirectory.dir("furnishings"))
}

/** What draws the characters, for the system that this is built on. The phone has the same file. */
val face by tasks.registering(Exec::class) {
    val system = System.getProperty("os.name").lowercase()
    val name = if ("win" in system && "darwin" !in system) "face.dll" else if ("mac" in system) "libface.dylib" else "libface.so"
    val out = layout.buildDirectory.dir("face")
    val source = phone.resolve("cpp")
    inputs.dir(source)
    outputs.dir(out)
    // The JDK that Gradle runs on. Its headers are the same in each version.
    val java = File(System.getProperty("java.home"), "include")
    val own = java.resolve(if (name.endsWith("dll")) "win32" else if (name.endsWith("dylib")) "darwin" else "linux")
    val fast = if (System.getProperty("os.arch") in setOf("amd64", "x86_64")) listOf("-mavx2", "-mfma") else emptyList()
    val alone = when {
        name.endsWith("dll") -> listOf("-fms-runtime-lib=static", "-D_ALLOW_COMPILER_AND_STL_VERSION_MISMATCH", "-g", "-gcodeview", "-Wl,-debug") // GitHub's clang is one version behind its C++ library.
        name.endsWith("dylib") -> emptyList()
        else -> listOf("-fPIC", "-pthread")
    }
    commandLine(
        listOf(providers.gradleProperty("clang").getOrElse("clang++"), "-shared", "-std=c++20", "-O3", "-ffast-math", "-w") + fast + alone +
            listOf("-I$java", "-I$own", "$source/face.cpp", "-o", out.get().file("native/$name").asFile.path),
    )
    doFirst { out.get().dir("native").asFile.mkdirs() }
}

/** Microsoft's newer shader compiler, from the same people's Python package of LiteRT-LM. Only Windows needs it. */
val shaders by tasks.registering {
    val address = "https://files.pythonhosted.org/packages/6f/31/b4b2ef6b65193ee61dcb6aeb1c211bfc86f4f063596948710fe4785e75af/litert_lm_api-0.21.0-py3-none-win_amd64.whl"
    val sum = "61cb47b03af6fb0627dd3e426aa3d98577ef35c33ed2a82d4d212014d3c73dde"
    val out = layout.buildDirectory.dir("shaders")
    val windows = System.getProperty("os.name").startsWith("Windows")
    inputs.property("sum", sum)
    inputs.property("windows", windows)
    outputs.dir(out)
    doLast {
        val folder = out.get().dir("shaders").asFile.apply { mkdirs() }
        if (!windows) return@doLast
        val bytes = uri(address).toURL().openStream().use { it.readBytes() }
        val found = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        check(found == sum) { "The shader compiler isn't the one that was tried: $found" }
        ZipInputStream(bytes.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                val name = entry.name.substringAfterLast('/')
                if (name == "dxil.dll" || name == "dxcompiler.dll") folder.resolve(name).writeBytes(zip.readBytes())
            }
        }
        check(folder.list()?.size == 2) { "The shader compiler isn't in there" }
    }
}

kotlin {
    jvmToolchain(21)
    sourceSets.main {
        kotlin.srcDir(share)
        resources.srcDir(furnish)
        resources.srcDir(shaders)
        resources.srcDir(face.map { layout.buildDirectory.dir("face") })
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":link"))
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.compose.material3:material3:1.13.0")
    implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.sqlite:sqlite-bundled:2.7.1")
    implementation("com.google.ai.edge.litertlm:litertlm-jvm:0.21.0")
    implementation("com.google.code.gson:gson:2.14.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("computer.iroh:iroh:2.0.0")
    implementation("net.java.dev.jna:jna-platform:5.15.0")
    implementation("org.apache.pdfbox:pdfbox:2.0.35")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation(compose.desktop.uiTestJUnit4)
}

/** LiteRT-LM for a PC needs Java 25, which goes into the installer. Everything is still built with 21. */
val java25 = providers.gradleProperty("java25").orElse(providers.environmentVariable("JAVA_HOME_25_X64")).orNull

tasks.test {
    if (java25 != null) executable = File(java25, if (System.getProperty("os.name").startsWith("Windows")) "bin/java.exe" else "bin/java").path
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

compose.desktop {
    application {
        mainClass = "dev.jarvis.astra63.desktop.MainKt"
        java25?.let { javaHome = it }
        jvmArgs("--enable-native-access=ALL-UNNAMED", "-Xmx2g")
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Dmg)
            packageName = "Jarvis"
            packageVersion = "0.5.0"
            description = "Your private assistant, on your own PC"
            vendor = "Jarvis"
            // Named by jdeps, and the last one lets it reach the servers of the model downloads.
            modules("java.instrument", "java.management", "java.naming", "java.sql", "jdk.unsupported", "jdk.crypto.ec")
            windows {
                iconFile.set(project.file("icon/jarvis.ico"))
                menu = true
                menuGroup = "Jarvis"
                shortcut = true
                dirChooser = true
                // Into the owner's own folder, so that Windows needn't ask for an administrator.
                perUserInstall = true
                upgradeUuid = "4e5c9a0e-7d0a-4c55-9d55-2f1f7f0d6a63"
            }
            macOS {
                iconFile.set(project.file("icon/jarvis.icns"))
                bundleID = "dev.jarvis.astra63"
                packageVersion = "1.0.0"
            }
        }
    }
}
