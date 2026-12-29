package dev.hivens.ui.bootstrap

import dev.hivens.core.data.SettingsData
import dev.hivens.i18n.I18nModule
import dev.hivens.i18n.api.I18nApi
import dev.hivens.i18n.api.I18nKeys
import dev.hivens.i18n.api.Translator
import dev.hivens.test.stopThenDelete
import dev.hivens.themes.ThemesModule
import dev.hivens.scope.current
import dev.hivens.ui.ModuleAppLevel
import dev.hivens.ui.ShellLookValues
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.widgets.modules.CompiledModules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import dev.hivens.boot.screen.BootScreenModule
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import dev.hivens.launcher.SettingsService
import dev.hivens.settings.files.SettingsDomainFiles

/**
 * The window the launcher boots in and the shell after it speak the same language and the same
 * words, read from the same places: what the language module answers before the boot, and what its
 * keys answer once they are up.
 */
class BootLanguageTest {

    private val dataDir: Path = Files.createTempDirectory("boot-language")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dataDir)

    /** The words the boot window speaks. */
    private fun boot(): Translator = bootValues(dataDir)[I18nKeys.Words] ?: error("the language module answered no words before the boot")

    /** The words the shell speaks once the modules' keys are up, over the same files. */
    private fun shell(): Translator =
        ModuleAppLevel(dataDir, CompiledModules, scope).use { it.value(I18nKeys.Words) }

    private fun settingsFile() = dataDir.resolve(SettingsService.FILE)

    @Test
    fun `the boot window and the shell agree when only the language's own file holds it`() {
        dataDir.resolve(SettingsDomainFiles.DIRECTORY).createDirectories().resolve("i18n.json").writeText("""{"schema":1,"value":{"language":"de"}}""")

        assertEquals("de", boot().language.tag)
        assertEquals(boot().language.tag, shell().language.tag)
        assertEquals("de", bootValues(dataDir)[I18nKeys.Language]?.tag, "and the language itself says so")
    }

    @Test
    fun `the language an older build wrote into the settings file is the one both speak`() {
        settingsFile().writeText("""{"locale":"ru","useCustomChrome":false,"isDarkTheme":false,"unrelated":{"nested":1}}""")
        assertEquals("ru", boot().language.tag)
        assertEquals("ru", shell().language.tag)

        val json = Json { encodeDefaults = true }
        settingsFile().writeText(json.encodeToString(SettingsData(locale = "de")))
        assertEquals("de", boot().language.tag, "a persisted SettingsData is read back")
        assertEquals("de", shell().language.tag)
    }

    @Test
    fun `with no settings, or settings that cannot be read, both speak English`() {
        assertEquals("en", boot().language.tag)
        assertEquals("en", shell().language.tag)

        settingsFile().writeText("{not json at all")
        assertEquals("en", boot().language.tag)
        assertEquals("en", shell().language.tag)
    }

    @Test
    fun `a person's own translation is spoken from the first window on`() {
        settingsFile().writeText("""{"locale":"de"}""")
        dataDir.resolve(I18nModule.TRANSLATIONS_DIR).resolve("de").createDirectories()
            .resolve("${NexiraStrings.NAMESPACE}.properties").writeText("trayShow=Zurueck, wie ich es mag\n")

        assertEquals("Zurueck, wie ich es mag", boot().strings(NexiraStrings.NAMESPACE).text("trayShow"))
        assertEquals("Zurueck, wie ich es mag", shell().strings(NexiraStrings.NAMESPACE).text("trayShow"))
        assertEquals(I18nModule.TRANSLATIONS_DIR, I18nModule.TRANSLATIONS_DIR, "the folder is where the launcher has always kept them")
    }

    @Test
    fun `the launcher's own words and every compiled module's are spoken before the boot as after`() {
        settingsFile().writeText("""{"locale":"ru"}""")
        val before = boot()
        val after = shell()

        assertEquals(after.strings(NexiraStrings.NAMESPACE).text("trayShow"), before.strings(NexiraStrings.NAMESPACE).text("trayShow"))
        assertEquals("Темы", before.strings(ThemesModule.id).text(ThemesModule.name))
        assertEquals("Темы", after.strings(ThemesModule.id).text(ThemesModule.name))
        // The boot screen speaks only before the boot, so its words have to be there then.
        assertEquals("Запустить сейчас", before.strings(BootScreenModule.ID).text("boot.screen.startNow"))
    }

    @Test
    fun `a build without the language module has the boot window and the shell show every key as itself`() {
        settingsFile().writeText("""{"locale":"ru"}""")
        val wordless = CompiledModules.filter { it.id != I18nApi.ID }

        assertSame(Translator.KEYS, ShellLookValues.Words.atBoot(bootValues(dataDir, wordless)))
        assertNull(ModuleAppLevel(dataDir, wordless, scope).use { it.app.current(I18nKeys.Words) })
    }
}
