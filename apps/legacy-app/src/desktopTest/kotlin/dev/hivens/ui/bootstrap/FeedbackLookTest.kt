package dev.hivens.ui.bootstrap

import dev.hivens.look.manager.api.LookKeys
import dev.hivens.look.feedback.api.Feedback
import dev.hivens.test.stopThenDelete
import dev.hivens.ui.ModuleAppLevel
import dev.hivens.ui.prepareLook
import dev.hivens.look.feedback.nx.nxFeedbackAnswers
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
 * The window the launcher boots in and the shell take nx's feedback from the nx feedback provider.
 */
class FeedbackLookTest {

    private val dir: Path = Files.createTempDirectory("feedback-look")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    @Test
    fun `the boot window and the shell answer as nx answers`() {
        val atBoot = requireNotNull(bootValues(dir)[LookKeys.Answers]).of(Feedback)
        assertSame(nxFeedbackAnswers(), atBoot)
        ModuleAppLevel(dir, CompiledModules, scope).use { shell ->
            shell.app.prepareLook()
            assertEquals("nx", shell.value(LookKeys.State).axis(Feedback.id)?.family)
            assertSame(atBoot, shell.value(LookKeys.Answers).of(Feedback))
        }
    }
}
