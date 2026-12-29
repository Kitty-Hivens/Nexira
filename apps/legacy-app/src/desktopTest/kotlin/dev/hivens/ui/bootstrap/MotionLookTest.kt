package dev.hivens.ui.bootstrap

import dev.hivens.look.manager.api.LookKeys
import dev.hivens.look.motion.api.Motion
import dev.hivens.test.stopThenDelete
import dev.hivens.ui.ModuleAppLevel
import dev.hivens.ui.prepareLook
import dev.hivens.look.motion.nx.nxMotionAnswers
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

/** The window the launcher boots in and the shell move as the nx motion provider answers. */
class MotionLookTest {

    private val dir: Path = Files.createTempDirectory("motion-look")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    @Test
    fun `the boot window and the shell move as nx moves`() {
        val atBoot = requireNotNull(bootValues(dir)[LookKeys.Answers]).of(Motion)
        assertSame(nxMotionAnswers(), atBoot)
        ModuleAppLevel(dir, CompiledModules, scope).use { shell ->
            shell.app.prepareLook()
            assertEquals("nx", shell.value(LookKeys.State).axis(Motion.id)?.family)
            assertSame(atBoot, shell.value(LookKeys.Answers).of(Motion))
        }
    }
}
