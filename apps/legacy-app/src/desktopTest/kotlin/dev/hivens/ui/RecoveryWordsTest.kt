package dev.hivens.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Density
import dev.hivens.i18n.api.I18nKeys
import dev.hivens.i18n.api.strings
import dev.hivens.recovery.RecoveryModule
import dev.hivens.recovery.api.Recovery
import dev.hivens.recovery.api.RecoveryKeys
import dev.hivens.recovery.api.RecoverySurface
import dev.hivens.scope.BootValues
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.bootstrap.bootValues
import dev.hivens.ui.diag.UiRecoverySignal
import dev.hivens.ui.i18n.NexiraStrings
import java.nio.file.Files
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import org.junit.jupiter.api.Tag

/** The recovery surface speaks whatever every module did before the boot, the launcher's own words being its floor. */
class RecoveryWordsTest {

    @Test
    fun `where nothing was answered before the boot, recovery speaks the launcher's own words`() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("de-DE"))
        try {
            val words = recoveryWords(BootValues.NONE).strings(NexiraStrings.NAMESPACE)
            assertNotEquals("recoveryTitle", words.text("recoveryTitle"), "not every key as itself")
            assertEquals("de", words.language, "in the system's language")
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `where the language module answered before the boot, recovery speaks that`() {
        val answered = NexiraStrings.translator("ru")
        assertEquals(answered, recoveryWords(BootValues.of { put(I18nKeys.Words, answered) }))
    }

    @Tag("integration")
    @Test
    fun `the surface a module draws reads its own words`() {
        val dir = Files.createTempDirectory("recovery-words")
        var read: String? = null
        val surface = object : RecoverySurface {
            @Composable
            override fun Draw(recovery: Recovery) {
                read = strings(RecoveryModule.ID).text("recovery.proceed")
            }
        }
        val scene = TestScene(width = 200, height = 200, density = Density(1f)) {
            RecoveryScreen(
                dataDir = dir,
                logsDir = dir,
                reason = UiRecoverySignal.RecoveryReason.UserRequest,
                crash = null,
                onExit = {},
                words = recoveryWords(bootValues(dir)),
                boot = BootValues.of { put(RecoveryKeys.Surface, surface) },
            )
        }
        try {
            scene.render(0L).close()
        } finally {
            scene.close()
            dir.toFile().deleteRecursively()
        }
        assertNotEquals("recovery.proceed", assertNotNull(read, "the surface was drawn"), "not the key as itself")
    }
}
