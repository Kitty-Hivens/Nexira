package dev.hivens.launcher

import dev.hivens.launcher.cache.CacheFactory
import dev.hivens.xodus.XODUS_CACHE_BYTES
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.Json
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

/** The caches open their database from the launcher's one Xodus configuration, with its bound on the page cache. */
class XodusConfigTest {

    @Test
    fun `the cache database is opened with the bound`() {
        val root = Files.createTempDirectory("xodus-bound")
        val scope = CoroutineScope(Dispatchers.IO)
        val factory = CacheFactory(root, Json, scope)
        try {
            assertEquals(XODUS_CACHE_BYTES, factory.environment()?.environmentConfig?.memoryUsage)
        } finally {
            factory.close()
            scope.cancel()
            root.toFile().deleteRecursively()
        }
    }
}
