package dev.hivens.core.data

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What happens to a settings file naming something this build does not have.
 *
 * A field that is gone throws as an unknown key unless the decoder ignores it, and SettingsService answers a throw by
 * resetting every other setting to its default. `homeView` is the case behind it, a stored field that went with the
 * classic home it selected. A choice a module keeps now is text here, so a name this build does not know is kept as
 * written and costs nothing else in the file.
 *
 * The decoder mirrors the one the launcher builds in `Declarations.network`, since client-core has no services.
 */
class RetiredSettingsValueTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        coerceInputValues = true
    }

    @Test
    fun `a file naming a retired field decodes without it`() {
        val stored = """{"homeView":"Classic","isDarkTheme":false,"doNotDisturb":true}"""
        val decoded = json.decodeFromString<SettingsData>(stored)
        assertEquals(false, decoded.isDarkTheme)
        assertEquals(true, decoded.doNotDisturb)
    }

    @Test
    fun `the theme mode is kept as written, a newer build's included, for the themes module to read`() {
        val decoded = json.decodeFromString<SettingsData>("""{"themeMode":"Seasonal","isDarkTheme":false}""")
        assertEquals("Seasonal", decoded.themeMode)
        assertEquals(false, decoded.isDarkTheme)
    }

    @Test
    fun `a pack update policy of a newer build is kept as written, for the packs module to read`() {
        val decoded = json.decodeFromString<SettingsData>("""{"amberUpdatePolicy":"Gamble","doNotDisturb":true}""")
        assertEquals("Gamble", decoded.amberUpdatePolicy)
        assertEquals(true, decoded.doNotDisturb)
    }
}
