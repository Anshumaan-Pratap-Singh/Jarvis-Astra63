package dev.jarvis.astra63.core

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
        for (model in JarvisModels) {
            val connection = URI(model.file.url).toURL().openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.requestMethod = "HEAD"
            connection.connectTimeout = 30_000
            connection.readTimeout = 30_000
            try {
                assertTrue(model.id, connection.responseCode in setOf(200, 302, 307))
                assertEquals(model.id, model.file.bytes.toString(), connection.getHeaderField("X-Linked-Size"))
                assertEquals(model.id, model.file.sha256, connection.getHeaderField("X-Linked-ETag")?.trim('"'))
            } finally {
                connection.disconnect()
            }
        }
    }
}
