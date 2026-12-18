package dev.hivens.about.page

import dev.hivens.widget.api.widgets
import dev.hivens.about.page.api.AboutPage
import dev.hivens.about.page.api.AboutPageApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.module.api.ModuleStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the page's screen, its sheet and its cards, the screen it contributes, the API it answers and their words. */
class AboutPageModuleTest {

    @Test
    fun `the module brings the screen the pages draw the about page with, its sheet and its two columns, and none in the palette`() {
        val screen = assertNotNull(AboutPageModule.widgets.all().values.singleOrNull { it.kind.value == "screen.${AboutPage.Screen.value}" })
        assertEquals(listOf("sheet", "left", "right"), screen.slots.map { it.value })
        assertFalse(screen.removable)
        assertEquals(
            setOf("screen.about", "about.colophon", "about.logo", "about.credits", "about.links.card", "about.system.card"),
            AboutPageModule.widgets.all().keys.map { it.value }.toSet())
    }

    @Test
    fun `the module answers the about page's API under the API's own id and contributes its screen`() {
        assertEquals(AboutPageApi.ID, AboutPageModule.id)
        assertEquals(mapOf(AboutPageApi.ID to AboutPageApi.VERSION), AboutPageModule.provides)
        val screen = AboutPageModule.contributions.filterIsInstance<ScreenContribution>().single()
        assertEquals(AboutPage.Screen.value, screen.id)
        assertEquals("screen.about", screen.kind.value)
    }

    @Test
    fun `the module's name, its screen and every widget it brings are named in every language it ships`() {
        val keys = listOf(AboutPageModule.name, "screen.about") + AboutPageModule.widgets.all().values.filter { it.removable }.map { it.displayName }
        ModuleStrings.SHIPPED_LANGUAGES.forEach { tag ->
            val words = assertNotNull(AboutPageModule.strings.tables[tag], tag)
            keys.forEach { key -> assertTrue(words[key].orEmpty().isNotBlank(), "$key in $tag") }
        }
    }

    /** The licences show the repository's own licence, which the build copies in rather than a copy kept here. */
    @Test
    fun `the launcher's licence is among the module's resources`() {
        val text = assertNotNull(AboutPageModule::class.java.getResourceAsStream(GPL_RESOURCE)).use { it.readBytes().decodeToString() }
        assertTrue(text.contains("GNU GENERAL PUBLIC LICENSE") && text.contains("Version 3"), "the licence copied in is the GPLv3")
    }

    /** An expression of licenses is read out by name, and copyleft is told from the licenses it names. */
    @Test
    fun `a license expression reads out by name and is copyleft where one of its licenses is`() {
        assertEquals(listOf("Apache-2.0", "LGPL-2.1-or-later"), licenceIds("Apache-2.0 OR LGPL-2.1-or-later"))
        assertEquals("Apache License 2.0 / GNU LGPL 2.1 or later", licenceName("Apache-2.0 OR LGPL-2.1-or-later"))
        assertEquals("BSD 3-Clause License + zlib License", licenceName("BSD-3-Clause AND Zlib"))
        assertTrue(copyleft("EPL-2.0 OR LGPL-2.1-only"))
        assertTrue(!copyleft("Apache-2.0"))
    }

    /** A release points at its tag, and a build between releases at the commit it names, whatever marks follow it. */
    @Test
    fun `the source of a version is its tag or the commit it was built from`() {
        assertEquals("https://github.com/o/r/tree/v2.4.10", sourceUrl("o/r", "2.4.10"))
        assertEquals("https://github.com/o/r/tree/v2.5.0-beta1", sourceUrl("o/r", "v2.5.0-beta1"))
        assertEquals("https://github.com/o/r/tree/9c1bb829a", sourceUrl("o/r", "2.4.12-nightly202612180917-16-g9c1bb829a"))
        assertEquals("https://github.com/o/r/tree/9c1bb829a", sourceUrl("o/r", "2.4.12-nightly202612180917-16-g9c1bb829a-dirty"))
    }
}
