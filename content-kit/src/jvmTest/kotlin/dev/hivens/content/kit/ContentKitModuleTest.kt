package dev.hivens.content.kit

import dev.hivens.i18n.api.Strings
import java.text.MessageFormat
import java.time.Instant
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the kit brings: its words in every language it ships, and how long ago something happened said in them. */
class ContentKitModuleTest {

    private fun words(language: String): Strings = object : Strings {
        private val table = ContentKitModule.strings.tables.getValue(language)
        override val namespace = ContentKitModule.ID
        override val language = language
        override val locale: Locale = Locale.forLanguageTag(language)
        override fun text(key: String, vararg args: Any?): String = table[key]?.let { MessageFormat(it, locale).format(args) } ?: key
        override fun has(key: String): Boolean = key in table
    }

    @Test
    fun `the kit and how long ago something happened are named in every language it ships`() {
        val keys = listOf(ContentKitModule.name, "ageJustNow", "ageMinutes", "ageHours", "ageDays", "ageMonths", "ageYears")
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val table = assertNotNull(ContentKitModule.strings.tables[tag], tag)
            keys.forEach { assertTrue(table[it].orEmpty().isNotBlank(), "$it in $tag") }
        }
    }

    @Test
    fun `an age is said in the coarsest unit that still says something`() {
        val now = Instant.parse("2026-06-01T12:00:00Z")
        val en = words("en")
        assertEquals(en.text("ageJustNow"), relativeAge("2026-06-01T11:59:30Z", en, now))
        assertEquals(en.text("ageMinutes", 5L), relativeAge("2026-06-01T11:55:00Z", en, now))
        assertEquals(en.text("ageDays", 3L), relativeAge("2026-05-29T12:00:00Z", en, now))
        assertEquals(en.text("ageYears", 2L), relativeAge("2024-05-01T12:00:00Z", en, now))
        assertEquals("", relativeAge(null, en, now))
        assertEquals("not a date", relativeAge("not a date", en, now))
    }
}
