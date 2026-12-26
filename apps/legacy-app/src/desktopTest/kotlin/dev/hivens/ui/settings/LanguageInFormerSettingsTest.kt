package dev.hivens.ui.settings

import dev.hivens.settings.files.SettingsDomainFiles
import dev.hivens.stores.NewerBuildData
import dev.hivens.i18n.I18nSettingsDomain
import dev.hivens.i18n.api.I18nSettings
import dev.hivens.launcher.LegacySettingsThroughService
import dev.hivens.launcher.SettingsService
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * The language a person chose before its module had settings of its own: read out of the launcher's one settings file,
 * and written back there for a build from before.
 */
class LanguageInFormerSettingsTest {

    private lateinit var data: Path
    private val dir get() = data.resolve("settings")
    private val legacy get() = data.resolve("settings.json")

    @BeforeTest
    fun setUp() {
        data = Files.createTempDirectory("settings-domains-")
        NewerBuildData.reset()
    }

    @AfterTest
    fun tearDown() {
        data.toFile().deleteRecursively()
        NewerBuildData.reset()
    }

    private fun legacyJson() = Json.parseToJsonElement(legacy.readText()).jsonObject

    private fun files() = SettingsDomainFiles(dir, legacy)

    @Test
    fun `the language is taken from the old settings file until the domain has a file of its own`() {
        legacy.writeText("""{"locale":"de","isDarkTheme":false}""")
        assertEquals(I18nSettings("de"), files().peek(I18nSettingsDomain), "nothing saved yet, so every start reads it")
        assertEquals(I18nSettings("de"), files().of(I18nSettingsDomain).value.value)
        assertFalse(dir.resolve("i18n.json").exists(), "reading writes nothing")
    }

    @Test
    fun `a choice is mirrored into the old file, only its own field, for an older build to read`() {
        legacy.writeText("""{"locale":"en","isDarkTheme":false,"javaPath":"/opt/jdk"}""")
        files().of(I18nSettingsDomain).update { it.copy(language = "de") }
        val old = legacyJson()
        assertEquals("de", old.getValue("locale").jsonPrimitive.content)
        assertEquals("false", old.getValue("isDarkTheme").jsonPrimitive.content, "every other field is left as it was")
        assertEquals("/opt/jdk", old.getValue("javaPath").jsonPrimitive.content)
    }

    @Test
    fun `a choice made by an older build after a downgrade is taken back on the next upgrade`() {
        legacy.writeText("""{"locale":"en","isDarkTheme":false}""")
        // The new build: the person picks German.
        files().of(I18nSettingsDomain).update { it.copy(language = "de") }
        // Back on a build from before the module: it reads German and the person picks Japanese there.
        assertEquals("de", legacyJson().getValue("locale").jsonPrimitive.content)
        legacy.writeText("""{"locale":"ja","isDarkTheme":false}""")
        // Up again: Japanese is the last choice.
        val store = files().of(I18nSettingsDomain)
        assertEquals(I18nSettings("ja"), store.value.value)
        assertEquals(I18nSettings("ja"), files().peek(I18nSettingsDomain), "and stays it at the next start")
        // A later choice on the new build is the choice again, in both files.
        store.update { it.copy(language = "ru") }
        assertEquals(I18nSettings("ru"), files().peek(I18nSettingsDomain))
        assertEquals("ru", legacyJson().getValue("locale").jsonPrimitive.content)
    }

    @Test
    fun `the old file left as the domain wrote it does not override the domain`() {
        legacy.writeText("""{"locale":"en"}""")
        files().of(I18nSettingsDomain).update { it.copy(language = "de") }
        assertEquals(I18nSettings("de"), files().peek(I18nSettingsDomain))
    }

    @Test
    fun `through the settings service the mirror reaches the copy it holds, so its next save keeps it`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
        val service = SettingsService(json, legacy)
        val files = SettingsDomainFiles(dir, LegacySettingsThroughService(legacy, service, json))
        files.of(I18nSettingsDomain).update { it.copy(language = "de") }
        assertEquals("de", service.getSettings().locale)
        service.saveSettings(service.getSettings().copy(isDarkTheme = false))
        assertEquals("de", legacyJson().getValue("locale").jsonPrimitive.content, "another setting saved later keeps the language")
        assertEquals(I18nSettings("de"), files().peek(I18nSettingsDomain))
    }

    /** A module switched off opens its settings at no start until it is switched on, long after others have saved. */
    @Test
    fun `a lost old file resets nothing of a module whose settings are opened only starts later`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
        fun files(service: SettingsService) = SettingsDomainFiles(dir, LegacySettingsThroughService(legacy, service, json))
        files(SettingsService(json, legacy)).of(I18nSettingsDomain).update { it.copy(language = "de") }

        legacy.writeText("{")
        repeat(2) { start -> SettingsService(json, legacy).updateSettings { it.copy(audioQueueIndex = start) } }

        val service = SettingsService(json, legacy)
        val store = files(service).of(I18nSettingsDomain)
        assertEquals(I18nSettings("de"), store.value.value)
        assertEquals("de", service.getSettings().locale, "and the old file has it back")

        store.update { it.copy(language = "en") }
        assertEquals("en", legacyJson().getValue("locale").jsonPrimitive.content, "the default too, which an older build reads")
    }

    @Test
    fun `a domain file that cannot be read takes what the old file holds, and is left as it is`() {
        legacy.writeText("""{"locale":"ru"}""")
        Files.createDirectories(dir)
        val broken = "{ not json"
        dir.resolve("i18n.json").writeText(broken)
        assertEquals(I18nSettings("ru"), files().of(I18nSettingsDomain).value.value)
        assertEquals(I18nSettings("ru"), files().peek(I18nSettingsDomain))
        assertEquals(broken, dir.resolve("i18n.json").readText(), "nothing is written until a change")
    }

    @Test
    fun `an old settings file with no language gives the defaults`() {
        legacy.writeText("""{"isDarkTheme":false}""")
        assertEquals(I18nSettings(), files().peek(I18nSettingsDomain))
    }
}
