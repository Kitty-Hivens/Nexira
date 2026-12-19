package dev.hivens.ui.bootstrap

import dev.hivens.look.icon.api.Icon
import dev.hivens.look.icon.api.Icons
import dev.hivens.look.manager.api.LookKeys
import dev.hivens.test.stopThenDelete
import dev.hivens.ui.ModuleAppLevel
import dev.hivens.ui.prepareLook
import dev.hivens.ui.widgets.modules.CompiledModules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import org.junit.jupiter.api.Tag

/**
 * The window the launcher boots in and the shell take their icons from the Google icon provider, through
 * the standard document, which names the look manager and not the provider: the manager brings the
 * provider's module in before the boot as after it.
 */
@Tag("integration")
class IconLookTest {

    private val dir: Path = Files.createTempDirectory("icon-look")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    @Test
    fun `the boot window and the shell draw Google icons`() {
        val atBoot = requireNotNull(bootValues(dir)[LookKeys.Answers]).of(Icon)
        assertNotNull(atBoot.drawing(Icons.Star), "the library answers at boot")
        ModuleAppLevel(dir, CompiledModules, scope, named = documentModules(dir)).use { shell ->
            shell.app.prepareLook()
            assertEquals("google-rounded", shell.value(LookKeys.State).axis(Icon.id)?.family)
            assertSame(atBoot, shell.value(LookKeys.Answers).of(Icon))
        }
    }
}
