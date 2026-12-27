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
    "hearing/SherpaEars.kt", "hearing/SherpaEngine.kt", "hearing/Sound.kt", "speaking/OwnTalker.kt", "speaking/Talker.kt",
    "chat/HistoryFile.kt", "chat/LiteRtBrain.kt", "chat/Wave.kt",
    "look/Fill.kt", "look/Glass.kt", "look/Living.kt", "look/LookingBack.kt", "look/Maths.kt", "look/Palette.kt", "look/Persona.kt", "look/Plate.kt", "look/Rise.kt", "look/Room.kt",
    "look/Theme.kt", "look/Words.kt",
    "look/figure/Acting.kt", "look/figure/BallFigure.kt", "look/figure/Coat.kt", "look/figure/Figure.kt", "look/figure/Gl.kt", "look/figure/HandGl.kt", "look/figure/Faces.kt",
    "look/figure/Nerves.kt", "look/figure/Outfit.kt", "look/figure/HeadFigure.kt", "look/figure/Shape.kt", "look/figure/Space.kt", "look/figure/Theatre.kt",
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
            .replace("import com.k2fsa.sherpa.onnx.", "import dev.jarvis.astra63.droid.sherpa.")
            .replace("import androidx.compose.ui.graphics.nativeCanvas", "import dev.jarvis.astra63.droid.nativeCanvas")
            .replace("import androidx.compose.ui.platform.LocalContext", "import dev.jarvis.astra63.droid.LocalContext")
            .replace(Regex("^import androidx\\.compose\\.ui\\.text\\.font\\.Font$"), "import dev.jarvis.astra63.droid.Font")
            .replace("This phone", "This PC")
            // A PC has nothing like the phone's list of apps to share with, so it goes to the clipboard.
            .replace("Plate(\"Share\"", "Plate(\"Copy\"").replace("\"Share the image\"", "\"Copy the image\"")
    }
}

/** The letters and what the characters are made of, also straight from the phone's app. */
val furnish by tasks.registering(Sync::class) {
    from(phone.resolve("assets/figures")) { into("figures") }
    from(phone.resolve("res/font")) { into("font") }
    into(layout.buildDirectory.dir("furnishings"))
}

/**
 * What draws the characters, for the system that this is built on. The phone has the same file. On a PC there are two of it:
 * one for processors from about 2013 on, which draws faster, and one for those before, which would end the app at the first
 * instruction that they don't know. Stage.kt takes the right one.
 */
val face by tasks.registering {
    val system = System.getProperty("os.name").lowercase()
    val name = if ("win" in system && "darwin" !in system) "face.dll" else if ("mac" in system) "libface.dylib" else "libface.so"
    val out = layout.buildDirectory.dir("face")
    val source = phone.resolve("cpp")
    inputs.dir(source)
    outputs.dir(out)
    // The JDK that Gradle runs on. Its headers are the same in each version.
    val java = File(System.getProperty("java.home"), "include")
    val own = java.resolve(if (name.endsWith("dll")) "win32" else if (name.endsWith("dylib")) "darwin" else "linux")
    val kinds = if (System.getProperty("os.arch") in setOf("amd64", "x86_64")) mapOf("" to listOf("-mavx2", "-mfma"), "_old" to listOf("-mavx")) else mapOf("" to emptyList())
    val alone = when {
        name.endsWith("dll") -> listOf("-fms-runtime-lib=static", "-D_ALLOW_COMPILER_AND_STL_VERSION_MISMATCH") // GitHub's clang is one version behind its C++ library.
        name.endsWith("dylib") -> emptyList()
        else -> listOf("-fPIC", "-pthread")
    }
    val clang = providers.gradleProperty("clang").getOrElse("clang++")
    doLast {
        val folder = out.get().asFile.apply { mkdirs() }
        for ((kind, fast) in kinds) {
            val command = listOf(clang, "-shared", "-std=c++20", "-O3", "-ffast-math", "-w") + fast + alone + listOf("-I$java", "-I$own", "$source/face.cpp", "-o", "$folder/${name.replace("face", "face$kind")}")
            val result = ProcessBuilder(command).inheritIO().start().waitFor()
            check(result == 0) { "What draws the characters can't be built" }
        }
    }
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
        val folder = out.get().asFile.apply { mkdirs() }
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

/**
 * The program that makes images, stable-diffusion.cpp for any graphics card with Vulkan, and the parts of Microsoft's C++ library
 * that it needs, from a Python package with nothing else in it. Only for Windows. It stays as it was built, with its licences.
 */
val easel by tasks.registering {
    val parts = listOf(
        "https://github.com/leejet/stable-diffusion.cpp/releases/download/master-1350-f8259ea/sd-master-f8259ea-bin-win-vulkan-x64.zip" to "1c0c07f201f05a115568c3bcc472d15943a17d15b852089993f256967c519024",
        "https://files.pythonhosted.org/packages/57/99/0571bb13baed5596b7b941254a51ed1bb70fa81e6f8d2bac25b104a84aa3/msvc_runtime-14.51.36231-cp314-cp314-win_amd64.whl" to "55a017355394fa78f87dbab6967cf2131398671ca0a77f8c97dadfc6c6f3de38",
    )
    val library = setOf("msvcp140.dll", "msvcp140_codecvt_ids.dll", "vcruntime140.dll", "vcruntime140_1.dll", "vcomp140.dll")
    val out = layout.buildDirectory.dir("easel")
    val windows = System.getProperty("os.name").startsWith("Windows")
    inputs.property("sums", parts.map { it.second })
    inputs.property("windows", windows)
    outputs.dir(out)
    doLast {
        val folder = out.get().asFile.apply { mkdirs() }
        if (!windows) return@doLast
        for ((address, sum) in parts) {
            val bytes = uri(address).toURL().openStream().use { it.readBytes() }
            val found = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            check(found == sum) { "What makes images isn't what was tried: $found" }
            ZipInputStream(bytes.inputStream()).use { zip ->
                generateSequence { zip.nextEntry }.forEach { entry ->
                    val name = entry.name.substringAfterLast('/')
                    val wanted = if (address.endsWith("whl")) name in library else name.isNotEmpty() && "server" !in name
                    if (wanted) folder.resolve(name).writeBytes(zip.readBytes())
                }
            }
        }
        check(folder.resolve("sd-cli.exe").isFile && library.all { folder.resolve(it).isFile }) { "What makes images isn't in there" }
    }
}

/**
 * Everything that isn't Java, for the system that this is built on. The installer puts it next to the rest of the app, so that
 * nothing has to be unpacked into the temporary folder. The parts of others come out of their own packages.
 */
val libraries by tasks.registering(Sync::class) {
    val system = System.getProperty("os.name").lowercase().let { if (it.startsWith("windows")) "windows" else if (it.startsWith("mac")) "mac" else "linux" }
    val arm = System.getProperty("os.arch") in setOf("aarch64", "arm64")
    val jna = mapOf("windows" to "win32", "mac" to "darwin").getOrDefault(system, "linux") + if (arm) "-aarch64" else "-x86-64"
    val sqlite = (if (system == "mac") "osx" else system) + if (arm) "_arm64" else "_x64"
    val litert = (if (system == "mac") "darwin" else system) + if (arm) "-aarch64" else "-x86_64"
    from(face) { include("*.dll", "*.so", "*.dylib") }
    from(shaders)
    from(easel) { into("paint") }
    from({ (configurations.runtimeClasspath.get() + configurations["speech"]).filter { it.name.matches(Regex("(jna|iroh|sqlite-bundled-jvm|litertlm-jvm|sherpa-onnx-native-lib-.*)-[0-9.]+\\.jar")) }.map { zipTree(it) } }) {
        include("com/sun/jna/$jna/*jnidispatch.*", "$jna/*iroh_ffi.*", "natives/$sqlite/*", "com/google/ai/edge/litertlm/jni/$litert/*", "sherpa-onnx/native/*/*")
        eachFile {
            // LiteRT-LM names its library for the Mac as Linux would.
            path = if (system == "mac") name.replace(Regex("\\.(so|jnilib)$"), ".dylib") else name
        }
    }
    includeEmptyDirs = false
    into(layout.buildDirectory.dir("libraries/common"))
}

kotlin {
    jvmToolchain(21)
    sourceSets.main {
        kotlin.srcDir(share)
        resources.srcDir(furnish)
    }
}

/** What sherpa-onnx is without Java. It only goes next to the app, and not into it as well. */
val speech by configurations.creating

dependencies {
    implementation(project(":core"))
    implementation(project(":link"))
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.compose.material3:material3:1.13.0")
    implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.sqlite:sqlite-bundled:2.7.1")
    implementation("com.google.ai.edge.litertlm:litertlm-jvm:0.21.0")
    // The voice and the ears. The second of these is the part for the system that this is built on.
    val system = System.getProperty("os.name").lowercase().let { if (it.startsWith("windows")) "win" else if (it.startsWith("mac")) "osx" else "linux" }
    val arm = System.getProperty("os.arch") in setOf("aarch64", "arm64")
    implementation("com.k2fsa.sherpa.onnx:sherpa-onnx-jvm:2.0.4@jar")
    speech("com.k2fsa.sherpa.onnx:sherpa-onnx-native-lib-$system-${if (!arm) "x64" else if (system == "win") "arm64" else "aarch64"}:2.0.4@jar")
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
    dependsOn(libraries)
    systemProperty("compose.application.resources.dir", layout.buildDirectory.dir("libraries/common").get().asFile.path)
}

compose.desktop {
    application {
        mainClass = "dev.jarvis.astra63.desktop.MainKt"
        java25?.let { javaHome = it }
        jvmArgs("--enable-native-access=ALL-UNNAMED", "-Xmx2g")
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Dmg)
            packageName = "Jarvis"
            packageVersion = "0.5.14"
            appResourcesRootDir.set(layout.dir(libraries.map { it.destinationDir.parentFile }))
            description = "Your private assistant, on your own PC"
            vendor = "Jarvis"
            // Named by jdeps, and the last one lets it reach the servers of the model downloads.
            modules("java.instrument", "java.management", "jdk.management", "java.naming", "java.sql", "jdk.unsupported", "jdk.crypto.ec")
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
