package dev.hivens.about.page

import dev.hivens.widget.api.widgets
import dev.hivens.about.page.api.AboutPage
import dev.hivens.about.page.api.AboutPageApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.module.api.ModuleStrings
import java.nio.file.Files
import java.nio.file.Path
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
            setOf("screen.about", "screen.licenses", "about.colophon", "about.logo", "about.credits", "about.links.card", "about.system.card"),
            AboutPageModule.widgets.all().keys.map { it.value }.toSet())
    }

    @Test
    fun `the module answers the about page's API under the API's own id and contributes its screens`() {
        assertEquals(AboutPageApi.ID, AboutPageModule.id)
        assertEquals(mapOf(AboutPageApi.ID to AboutPageApi.VERSION), AboutPageModule.provides)
        val screens = AboutPageModule.contributions.filterIsInstance<ScreenContribution>()
        assertEquals(listOf(AboutPage.Screen.value, AboutPage.Licenses.value), screens.map { it.id })
        assertEquals(listOf("screen.about", "screen.licenses"), screens.map { it.kind.value })
    }

    @Test
    fun `the module's name, its screen and every widget it brings are named in every language it ships`() {
        val keys = listOf(AboutPageModule.name, "screen.about", "screen.licenses") + AboutPageModule.widgets.all().values.filter { it.removable }.map { it.displayName }
        ModuleStrings.SHIPPED_LANGUAGES.forEach { tag ->
            val words = assertNotNull(AboutPageModule.strings.tables[tag], tag)
            keys.forEach { key -> assertTrue(words[key].orEmpty().isNotBlank(), "$key in $tag") }
        }
    }

    /** The page of licences shows the repository's own licence, which the build copies in rather than a copy kept here. */
    @Test
    fun `the launcher's licence is among the module's resources`() {
        val text = assertNotNull(AboutPageModule::class.java.getResourceAsStream(GPL_RESOURCE)).use { it.readBytes().decodeToString() }
        assertTrue(text.contains("GNU GENERAL PUBLIC LICENSE") && text.contains("Version 3"), "the licence copied in is the GPLv3")
    }

    /** A font this module carries and the page of licences does not name would ship without its licence being shown. */
    @Test
    fun `every font the module carries is named on the page of licences with a licence file it has`() {
        val resources = Path.of("src/commonMain/composeResources")
        val carried = Files.list(resources.resolve("font")).use { files -> files.map { it.fileName.toString() }.toList() }
        assertEquals(carried.size, FONTS.size, "fonts carried $carried, named ${FONTS.map { it.name }}")
        FONTS.forEach { font -> assertTrue(Files.isRegularFile(resources.resolve(font.licenceFile)), "${font.name}: ${font.licenceFile}") }
    }
}
