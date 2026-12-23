package dev.hivens.ui.bootstrap

import dev.hivens.look.manager.api.LookKeys
import dev.hivens.look.shape.api.Shape
import dev.hivens.test.stopThenDelete
import dev.hivens.ui.ModuleAppLevel
import dev.hivens.ui.prepareLook
import dev.hivens.look.shape.nx.ShapeNxModule
import dev.hivens.look.shape.nx.nxShapeAnswers
import dev.hivens.look.shape.rounded.ShapeRoundedModule
import dev.hivens.look.shape.rounded.roundedShapeAnswers
import dev.hivens.services.SettingsChange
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
 * The window the launcher boots in and the shell take the rounded corners from their provider, through
 * the standard document, which names the look manager and not the provider: the manager brings the
 * provider's module in before the boot as after it.
 */
class ShapeLookTest {

    private val dir: Path = Files.createTempDirectory("shape-look")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    @Test
    fun `the boot window and the shell have the rounded corners`() {
        val atBoot = requireNotNull(bootValues(dir)[LookKeys.Answers]).of(Shape)
        assertSame(roundedShapeAnswers(), atBoot)
        ModuleAppLevel(dir, CompiledModules, scope, named = documentModules(dir)).use { shell ->
            shell.app.prepareLook()
            assertEquals(ShapeRoundedModule.FAMILY, shell.value(LookKeys.State).axis(Shape.id)?.family)
            assertSame(atBoot, shell.value(LookKeys.Answers).of(Shape))
        }
    }

    /** Choosing it is one line of the look's settings, and the next start opens in it from the first window. */
    @Test
    fun `the nearly square provider answers once the person chooses it, in the shell and at the next boot`() {
        ModuleAppLevel(dir, CompiledModules, scope, named = documentModules(dir)).use { shell ->
            shell.app.prepareLook()
            shell.fire(LookKeys.UpdateSettings, SettingsChange { it.withOverride(Shape.id, ShapeNxModule.FAMILY) })
            val until = System.currentTimeMillis() + 5_000
            while (shell.value(LookKeys.Answers).of(Shape) !== nxShapeAnswers() && System.currentTimeMillis() < until) Thread.sleep(10)
            assertSame(nxShapeAnswers(), shell.value(LookKeys.Answers).of(Shape))
        }
        assertSame(nxShapeAnswers(), requireNotNull(bootValues(dir)[LookKeys.Answers]).of(Shape))
    }
}
