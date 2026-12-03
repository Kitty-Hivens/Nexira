package dev.hivens.ui.bootstrap

import dev.hivens.look.manager.api.LookKeys
import dev.hivens.look.surface.api.Surface
import dev.hivens.test.stopThenDelete
import dev.hivens.ui.ModuleAppLevel
import dev.hivens.ui.prepareLook
import dev.hivens.look.surface.nx.nxSurfaceAnswers
import dev.hivens.ui.widgets.modules.CompiledModules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * The window the launcher boots in and the shell take nx's planes from the nx surface provider, through
 * the standard document, which names the look manager and not the provider: the manager brings the
 * provider's module in before the boot as after it.
 */
class SurfaceLookTest {

    private val dir: Path = Files.createTempDirectory("surface-look")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    @Test
    fun `the boot window and the shell draw nx planes`() {
        val atBoot = requireNotNull(bootValues(dir)[LookKeys.Answers]).of(Surface)
        assertSame(nxSurfaceAnswers(), atBoot)
        ModuleAppLevel(dir, CompiledModules, scope, named = documentModules(dir)).use { shell ->
            shell.app.prepareLook()
            assertEquals("nx", shell.value(LookKeys.State).axis(Surface.id)?.family)
            assertSame(atBoot, shell.value(LookKeys.Answers).of(Surface))
        }
    }
}
