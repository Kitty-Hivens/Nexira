package dev.hivens.ui.bootstrap

import dev.hivens.i18n.I18nSettingsDomain
import dev.hivens.look.manager.LookSettingsDomain
import dev.hivens.themes.Themes
import dev.hivens.themes.ThemesSettingsDomain
import dev.hivens.themes.api.ThemesKeys
import dev.hivens.settings.files.SettingsDomainFiles
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import kotlin.io.path.div
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import dev.hivens.launcher.SettingsService
import dev.hivens.ui.layout.DocumentStore
import dev.hivens.ui.widgets.modules.CompiledModules

class RecoveryIoTest {

    private lateinit var dataDir: Path

    @BeforeTest
    fun setup() {
        dataDir = Files.createTempDirectory("nexira-recoveryio-test-")
    }

    @AfterTest
    fun teardown() {
        // The reset latch is process-global and one-way by design; leaving it set
        // silences every store's writes for the rest of the fork.
        RecoveryIo.resetForTests()
        Files.walk(dataDir).use { walk ->
            walk.sorted(Comparator.reverseOrder()).forEach { entry -> Files.deleteIfExists(entry) }
        }
    }

    private fun settings() = dataDir / SettingsService.FILE
    private fun readJson() = Json.parseToJsonElement(Files.readString(settings())).jsonObject

    @Test
    fun `writeDisabledModules preserves sibling keys`() {
        Files.writeString(settings(), """{ "javaPath": "/opt/jdk/bin/java", "locale": "de" }""")
        RecoveryIo.writeDisabledModules(dataDir, setOf("skinema", "tray"))

        val root = readJson()
        assertEquals("/opt/jdk/bin/java", root["javaPath"]?.jsonPrimitive?.contentOrNull, "sibling keys must survive the write")
        assertEquals("de", root["locale"]?.jsonPrimitive?.contentOrNull)
        assertEquals(setOf("skinema", "tray"), RecoveryIo.readDisabledModules(dataDir))
    }

    @Test
    fun `resetSettings drops other keys but keeps disabledModules`() {
        Files.writeString(settings(), """{ "javaPath": "/opt/jdk/bin/java", "disabledModules": ["keyring"] }""")
        RecoveryIo.resetSettings(dataDir)

        val root = readJson()
        assertFalse(root.containsKey("javaPath"), "reset must drop other settings to defaults")
        assertEquals(setOf("keyring"), RecoveryIo.readDisabledModules(dataDir), "a reset must not re-enable a disabled module")
    }

    @Test
    fun `resetLayout deletes the person's own interface and leaves an old layout file where it is`() {
        val own = dataDir / DocumentStore.FILE
        val old = dataDir / DocumentStore.OLDER_FILE
        Files.writeString(own, "{}")
        Files.writeString(old, "{}")
        RecoveryIo.resetLayout(dataDir)
        assertFalse(Files.exists(own))
        assertTrue(Files.exists(old), "the old file is nobody's to touch")
    }

    @Test
    fun `resetSettings restores the first-run defaults, not the bare field defaults`() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("ru-RU"))
        try {
            Files.writeString(settings(), """{ "locale": "de", "javaPath": "/opt/jdk/bin/java" }""")
            RecoveryIo.resetSettings(dataDir)

            // A reset is someone starting over: the same launcher a fresh install
            // would have given them, in their own language.
            assertEquals("ru", readJson()["locale"]?.jsonPrimitive?.contentOrNull)
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `resetCustomization leaves the widget content alone`() {
        // Scratchpad bodies and checklist items are what the user typed, not
        // appearance, and nothing else on disk holds a copy. Clearing them under a
        // button labelled for themes and wallpaper is a loss nobody asked for.
        val themes = dataDir / "themes.json"
        val widgetState = dataDir / "widget-state.json"
        Files.writeString(themes, "{}")
        Files.writeString(widgetState, """{"version":1,"entries":{"note-1":{"body":"buy milk"}}}""")

        RecoveryIo.resetCustomization(dataDir)

        assertFalse(Files.exists(themes), "appearance is what this button clears")
        assertTrue(Files.exists(widgetState), "widget content is not appearance")
    }

    @Test
    fun `resetCustomization clears every appearance file`() {
        val files = listOf("themes.json", "background.json", "console.json")
            .map { dataDir / it }
        files.forEach { Files.writeString(it, "{}") }

        RecoveryIo.resetCustomization(dataDir)

        files.forEach { assertFalse(Files.exists(it), "${it.fileName} is appearance and should be cleared") }
    }

    @Test
    fun `resetCustomization takes the theme choice too, so the look comes back on the default theme and keeps the scheme`() {
        val domains = dataDir / SettingsDomainFiles.DIRECTORY
        Files.createDirectories(domains)
        Files.writeString(domains / "${ThemesSettingsDomain.id}.json", """{"schema":1,"value":{"theme":"lotus","mode":"Manual","dark":false}}""")
        Files.writeString(dataDir / "themes.json", """{"selected":"lotus","schema_version":2}""")
        Files.writeString(settings(), """{"isDarkTheme":false,"themeMode":"Manual"}""")
        Files.writeString(domains / "i18n.json", """{"schema":1,"value":{"language":"ja"}}""")

        RecoveryIo.resetCustomization(dataDir)

        assertFalse(Files.exists(domains / "${ThemesSettingsDomain.id}.json"))
        assertTrue(Files.exists(domains / "i18n.json"), "the language is no appearance file")
        val back = bootValues(dataDir)
        assertEquals(Themes.default, back[ThemesKeys.Active])
        assertEquals(false, back[ThemesKeys.Dark], "the scheme comes back from the old settings file, as it stayed before the choice moved")
        assertFalse(SettingsDomainFiles(domains, settings()).peek(ThemesSettingsDomain).dark)
    }

    @Test
    fun `resetCustomization takes the look's choice too, so the look comes back on the default pack`() {
        val domains = dataDir / SettingsDomainFiles.DIRECTORY
        Files.createDirectories(domains)
        val files = SettingsDomainFiles(domains, settings())
        Files.writeString(domains / "${LookSettingsDomain.id}.json", """{"schema":1,"value":{"pack":"material","overrides":{"colour":"nx"}}}""")
        assertEquals("material", files.peek(LookSettingsDomain).pack, "the file is read as the look's choice")

        RecoveryIo.resetCustomization(dataDir)

        assertFalse(Files.exists(domains / "${LookSettingsDomain.id}.json"))
        assertEquals(LookSettingsDomain.defaults(), SettingsDomainFiles(domains, settings()).peek(LookSettingsDomain))
    }

    @Test
    fun `resetCustomization takes the settings of the effects, named as their module names them`() {
        val declared = CompiledModules.flatMap { module -> Owned.of(module.contributions).declared.map { it.id } }
        assertEquals(emptyList(), RecoveryIo.CUSTOMIZATION_DOMAINS - declared.toSet(), "a name no module declares resets nothing")

        val domains = dataDir / SettingsDomainFiles.DIRECTORY
        Files.createDirectories(domains)
        val effects = domains / "decor.json"
        Files.writeString(effects, "{}")

        RecoveryIo.resetCustomization(dataDir)

        assertFalse(Files.exists(effects), "an effect that takes the interface down survives its own reset")
    }

    @Test
    fun `resetCustomization drops the effects an earlier build kept in the list of modules, and nothing else of it`() {
        val list = dataDir / "widget-modules.json"
        Files.writeString(list, """{"disabled":{"bad":"boom"},"settings":{"looks/crt":{"enabled":"true"}}}""")

        RecoveryIo.resetCustomization(dataDir)

        assertEquals(Json.parseToJsonElement("""{"disabled":{"bad":"boom"}}"""), Json.parseToJsonElement(Files.readString(list)))
    }

    @Test
    fun `resetSettings drops the effects an earlier build kept in the list of modules too`() {
        val list = dataDir / "widget-modules.json"
        Files.writeString(list, """{"disabled":{},"settings":{"looks/crt":{"enabled":"true"}}}""")

        RecoveryIo.resetSettings(dataDir)

        assertEquals(Json.parseToJsonElement("""{"disabled":{}}"""), Json.parseToJsonElement(Files.readString(list)))
    }

    @Test
    fun `resetWidgetState deletes the widget content and nothing else`() {
        val themes = dataDir / "themes.json"
        val widgetState = dataDir / "widget-state.json"
        Files.writeString(themes, "{}")
        Files.writeString(widgetState, "{}")

        RecoveryIo.resetWidgetState(dataDir)

        assertFalse(Files.exists(widgetState))
        assertTrue(Files.exists(themes), "the appearance files are a separate reset")
    }

    @Test
    fun `readDisabledModules is empty on a clean install`() {
        assertTrue(RecoveryIo.readDisabledModules(dataDir).isEmpty())
    }

    @Test
    fun `resetSettings deletes the modules' settings files, so each comes back as the first run picks it`() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("ru-RU"))
        try {
            val domains = dataDir / SettingsDomainFiles.DIRECTORY
            Files.createDirectories(domains)
            Files.writeString(domains / "i18n.json", """{"schema":1,"value":{"language":"ja"}}""")
            Files.writeString(domains / "${ThemesSettingsDomain.id}.json", """{"schema":1,"value":{"theme":"lotus","mode":"Wallpaper","dark":false}}""")
            Files.writeString(domains / "${LookSettingsDomain.id}.json", """{"schema":1,"value":{"pack":"material"}}""")
            Files.writeString(domains / "notes.txt", "kept")
            RecoveryIo.resetSettings(dataDir)
            val files = SettingsDomainFiles(domains, settings())
            assertEquals("ru", files.peek(I18nSettingsDomain).language, "the language the machine speaks, as on a first run")
            assertEquals(ThemesSettingsDomain.firstRun(), files.peek(ThemesSettingsDomain), "the first run's mode and scheme, and no theme chosen")
            assertFalse(Files.exists(domains / "${LookSettingsDomain.id}.json"), "a domain with no first run of its own is left to its defaults")
            assertTrue(Files.exists(domains / "notes.txt"), "only the domains' own files go")
            assertTrue(RecoveryIo.stateWasReset, "a domain's write still queued would put back the settings just reset")
        } finally {
            Locale.setDefault(previous)
        }
    }
}
