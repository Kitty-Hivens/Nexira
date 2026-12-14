package dev.hivens.ui.bootstrap

import dev.hivens.i18n.api.I18nApi
import dev.hivens.i18n.api.I18nKeys
import dev.hivens.i18n.api.Translator
import dev.hivens.look.colour.api.Colour
import dev.hivens.look.colour.nx.controls.ColourNxControls
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.manager.api.LookKeys
import dev.hivens.look.motion.nx.controls.MotionNxControls
import dev.hivens.test.stopThenDelete
import dev.hivens.themes.Themes
import dev.hivens.themes.api.ThemesApi
import dev.hivens.ui.ModuleAppLevel
import dev.hivens.ui.ShellLookValues
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.prepareLook
import dev.hivens.ui.widgets.modules.CompiledModules
import dev.hivens.scope.current
import dev.hivens.widget.model.StandardDocument
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import dev.hivens.launcher.SettingsService
import dev.hivens.ui.layout.DocumentStore

/**
 * The modules the boot window asks are the modules the document names, decided before the boot the way
 * the shell decides it once it is up, so a document that leaves a module out has the boot window and
 * the shell agree on the fallbacks.
 */
class DocumentModulesTest {

    private val dir: Path = Files.createTempDirectory("document-modules")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    @Test
    fun `with no document of the person's the standard list is named, and nothing is written`() {
        assertEquals(StandardDocument.load().modules.toSet(), documentModules(dir))
        assertFalse(dir.resolve(DocumentStore.FILE).exists(), "the first start's own document is the shell's to write")
    }

    @Test
    fun `the standard document names the look manager and no axis, provider or pack of the look`() {
        // The providers' controls are named beside it: a controller is none of the three, the manager
        // never brings one in, and its keys are in only where a document names it.
        val look = StandardDocument.load().modules.filter { it.startsWith("nexira.look") }
        assertEquals(listOf(LookApi.ID, ColourNxControls.ID, MotionNxControls.ID), look)
    }

    @Test
    fun `a document that names modules names those, and one that cannot be read the standard list`() {
        ModuleAppLevel.writeDocument(dir, listOf(ThemesApi.ID, "someone.else"))
        assertEquals(setOf(ThemesApi.ID, "someone.else"), documentModules(dir))

        dir.resolve(DocumentStore.FILE).writeText("{ damaged")
        assertEquals(StandardDocument.load().modules.toSet(), documentModules(dir))
    }

    @Test
    fun `a document without the themes and the language modules has the boot window and the shell agree on the look and the fallbacks`() {
        dir.resolve(SettingsService.FILE).writeText("""{"locale":"ru","isDarkTheme":false}""")
        dir.resolve("themes.json").writeText("""{"selected":"lotus","themes":[],"wallpaper":[],"schema_version":2}""")
        ModuleAppLevel.writeDocument(dir, CompiledModules.map { it.id } - ThemesApi.ID - I18nApi.ID)

        val boot = bootValues(dir)
        // The look manager is named, and brings the themes module in for its colour provider before the
        // boot as after it, so both draw the theme the files name, in the mode they name.
        val atBoot = requireNotNull(boot[LookKeys.Answers]).of(Colour)
        assertEquals(Themes.Lotus.light!!.inks[0], atBoot.inkMain)
        ModuleAppLevel(dir, CompiledModules, scope, named = documentModules(dir)).use { shell ->
            val shellWords = shell.app.current(I18nKeys.Words) ?: ShellLookValues.Words.fallback
            shell.app.prepareLook()
            val live = shell.value(LookKeys.Answers).of(Colour)

            assertEquals(listOf(atBoot.inkMain, atBoot.groundPage, atBoot.groundDark), listOf(live.inkMain, live.groundPage, live.groundDark))
            assertEquals(Translator.KEYS, ShellLookValues.Words.atBoot(boot))
            assertEquals(shellWords.strings(NexiraStrings.NAMESPACE).text("navBack"), ShellLookValues.Words.atBoot(boot).strings(NexiraStrings.NAMESPACE).text("navBack"))
        }
    }
}
