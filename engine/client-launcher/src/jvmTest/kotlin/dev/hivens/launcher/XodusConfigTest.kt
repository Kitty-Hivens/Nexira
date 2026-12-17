package dev.hivens.launcher

import dev.hivens.launcher.cache.CacheFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.Json
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

/** With no bound of its own Xodus takes half of the maximum heap, which the launcher leaves uncapped. */
class XodusConfigTest {

    @Test
    fun `the page cache is bounded in bytes and not by a share of the heap`() {
        assertEquals(XODUS_CACHE_BYTES, xodusConfig().memoryUsage)
    }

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
