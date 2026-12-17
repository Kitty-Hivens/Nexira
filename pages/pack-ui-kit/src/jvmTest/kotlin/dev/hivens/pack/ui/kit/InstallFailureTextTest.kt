package dev.hivens.pack.ui.kit

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A failed install reads in the person's language on every page that shows one. */
class InstallFailureTextTest {

    @Test
    fun `a refused loader is named the way it writes itself, in every shipped language`() {
        for (language in listOf("en", "ru", "de", "ja")) {
            val said = kitStrings(language).installFailure("neoforge")
            assertTrue("NeoForge" in said, "$language: $said")
            assertFalse("{0}" in said, "$language: $said")
        }
    }

    @Test
    fun `a failure nobody foresaw has words of its own in every shipped language`() {
        val said = listOf("en", "ru", "de", "ja").map { kitStrings(it).installFailure(null) }
        assertEquals(said.size, said.toSet().size, "each language has its own words: $said")
        assertFalse("packInstallFailed" in said)
    }
}
