package dev.hivens.boot.screen

import dev.hivens.widget.api.boot
import dev.hivens.boot.api.BootApi
import dev.hivens.boot.api.BootKeys
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.Translator
import dev.hivens.update.api.LinkQuality
import dev.hivens.update.api.LinkView
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateView
import dev.hivens.module.api.BootContext
import dev.hivens.module.api.BootFiles
import dev.hivens.services.LevelServices
import dev.hivens.services.SettingsDomain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The launcher's boot screen as a module: answered before the boot, and the line it draws under an update. */
class BootScreenTest {

    /** Every word as its key, so a test reads which words were asked for. */
    private val keys: Strings = Translator.KEYS.strings(BootScreenModule.ID)

    @Test
    fun `the module answers the boot screen before the boot, under the API it provides`() {
        val answers = requireNotNull(BootScreenModule.boot) { "the boot screen carries no boot answers" }
        val answered = answers.answer(NoContext)
        assertSame(LauncherBootScreen, answered[BootKeys.Screen])
        assertEquals(BootApi.VERSION, BootScreenModule.provides[BootApi.ID])
    }

    @Test
    fun `an update's line says how much, how fast and how long, or why the connection is slow`() {
        val mb = 1024L * 1024
        val good = UpdateView(running = "2.5.0", phase = UpdatePhase.Fetching(48 * mb, 96 * mb), target = "2.5.1", link = LinkView(900_000, 850_000, LinkQuality.Good, 0, 59))
        assertEquals("48.0 / 96.0 MB   0.81 MB/s   boot.screen.etaSeconds", updateLine(keys, good).replace(',', '.'))

        val slow = good.copy(link = LinkView(10_000, 10_000, LinkQuality.Slow, 0, 4800))
        assertTrue(updateLine(keys, slow).endsWith("boot.screen.linkSlow"), updateLine(keys, slow))

        val assembling = good.copy(phase = UpdatePhase.Assembling)
        assertEquals("boot.screen.assembling", updateLine(keys, assembling))
    }

    private object NoContext : BootContext {
        override val files: BootFiles get() = error("the boot screen reads no file")
        override fun <T : Any> settings(domain: SettingsDomain<T>): T = error("the boot screen reads no settings")
        override val services: LevelServices get() = error("the boot screen asks for no service")
    }
}
