package dev.jarvis.astra63.core

import dev.jarvis.astra63.core.memory.MeaningModel
import java.net.HttpURLConnection
import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class ModelCatalogueTest {
    @Test fun modelsAreDistinctAndPinnedToARevision() {
        assertEquals(JarvisModels.size, JarvisModels.map { it.id }.toSet().size)
        assertEquals(JarvisModels.size, JarvisModels.map { it.file.sha256 }.toSet().size)
        for (model in JarvisModels) {
            assertTrue(model.id, model.id.matches(Regex("[a-z0-9][a-z0-9.-]*")))
            assertTrue(model.id, Regex("/resolve/[a-f0-9]{40}/").containsMatchIn(model.file.url))
        }
    }

    // Needs the network, so it only runs when CI asks for it.
    @Test fun publishedFilesMatchThePins() {
        assumeTrue(System.getenv("CHECK_MODEL_PINS") == "true")
        for (file in JarvisModels.map { it.file } + MeaningModel) {
            val connection = URI(file.url).toURL().openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.requestMethod = "HEAD"
            connection.connectTimeout = 30_000
            connection.readTimeout = 30_000
            try {
                assertTrue(file.name, connection.responseCode in setOf(200, 302, 307))
                assertEquals(file.name, file.bytes.toString(), connection.getHeaderField("X-Linked-Size"))
                assertEquals(file.name, file.sha256, connection.getHeaderField("X-Linked-ETag")?.trim('"'))
            } finally {
                connection.disconnect()
            }
        }
    }
}
