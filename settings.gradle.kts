pluginManagement {
    repositories {
        google()
        // Google's copy of Maven Central, which itself often answers GitHub's machines with "too many requests".
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        // sherpa-onnx publishes its Android library only as a GitHub release file.
        // gradle/verification-metadata.xml pins its SHA-256.
        ivy {
            url = uri("https://github.com/k2-fsa/sherpa-onnx/releases/download")
            patternLayout { artifact("v[revision]/[artifact]-[revision].[ext]") }
            metadataSources { artifact() }
            content { includeGroup("com.k2fsa.sherpa.onnx") }
        }
    }
}

rootProject.name = "Jarvis-Astra63"
include(":app", ":core", ":link", ":desktop", ":testvoice", ":measure")
