package dev.hivens.ui.bootstrap

import dev.hivens.boot.api.BootKeys
import dev.hivens.recovery.api.RecoveryKeys
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNotNull

/** The two surfaces the host holds a window for before any key is up. With neither answered the window is empty. */
class BootSurfacesTest {

    private val dir: Path = Files.createTempDirectory("boot-surfaces")

    @AfterTest
    fun tearDown() {
        dir.toFile().deleteRecursively()
    }

    @Test
    fun `the build answers the boot screen and the recovery on a fresh install`() {
        val boot = bootValues(dir)
        assertNotNull(boot[BootKeys.Screen], "the launcher boots behind the bare page")
        assertNotNull(boot[RecoveryKeys.Surface], "recovery opens an empty window")
    }
}
