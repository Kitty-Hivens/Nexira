package dev.hivens.ui.bootstrap

import dev.hivens.look.manager.api.LookKeys
import dev.hivens.look.timing.api.Timing
import dev.hivens.test.stopThenDelete
import dev.hivens.ui.ModuleAppLevel
import dev.hivens.ui.prepareLook
import dev.hivens.look.timing.nx.nxTimingAnswers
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
 * The window the launcher boots in and the shell take nx's waits from the nx timing provider.
 */
class TimingLookTest {

    private val dir: Path = Files.createTempDirectory("timing-look")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    @Test
    fun `the boot window and the shell wait as nx waits`() {
        val atBoot = requireNotNull(bootValues(dir)[LookKeys.Answers]).of(Timing)
        assertSame(nxTimingAnswers(), atBoot)
        ModuleAppLevel(dir, CompiledModules, scope).use { shell ->
            shell.app.prepareLook()
            assertEquals("nx", shell.value(LookKeys.State).axis(Timing.id)?.family)
            assertSame(atBoot, shell.value(LookKeys.Answers).of(Timing))
        }
    }
}
