package dev.hivens.launcher.platform

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class PlatformPathsTest {

    @Test
    fun `subdirectories are derived from data dir`() {
        val data = Path.of("/home/test/data")
        val paths = PlatformPaths(data)
        assertEquals(data.resolve("logs"), paths.logsDir)
        assertEquals(data.resolve("crash-reports"), paths.crashDir)
        assertEquals(data.resolve("skin-cache"), paths.skinCacheDir)
        assertEquals(data.resolve("clients"), paths.clientsDir)
        assertEquals(data.resolve("libraries"), paths.librariesDir)
        assertEquals(data.resolve("assets"), paths.assetsDir)
    }
}
