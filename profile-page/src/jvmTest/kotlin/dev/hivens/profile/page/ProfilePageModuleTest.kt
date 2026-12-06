package dev.hivens.profile.page

import dev.hivens.widget.api.widgets
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.profile.page.api.ProfilePage
import dev.hivens.profile.page.api.ProfilePageApi
import dev.hivens.wardrobe.page.api.WardrobePageApi
import dev.hivens.module.api.ModuleStrings
import dev.hivens.services.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the module brings: the profile's screen and sections, its own keys, the screen it contributes, the API it answers and their words. */
class ProfilePageModuleTest {

    @Test
    fun `the module brings the screen the pages draw the profile with, its four slots and none in the palette`() {
        val screen = assertNotNull(ProfilePageModule.widgets.all().values.singleOrNull { it.kind.value == "screen.${ProfilePage.Screen.value}" })
        assertEquals(listOf("nav", "skin", "account", "signin"), screen.slots.map { it.value })
        assertFalse(screen.removable)
        assertEquals(
            setOf("screen.profile", "profile.nav", "profile.skin.section", "profile.account.section", "profile.signin"),
            ProfilePageModule.widgets.all().keys.map { it.value }.toSet(),
        )
    }

    @Test
    fun `the sign-in section cannot be taken out, so nobody is left signed out with no way back in`() {
        assertFalse(assertNotNull(ProfilePageModule.widgets.all().values.singleOrNull { it.kind.value == "profile.signin" }).removable)
    }

    @Test
    fun `the module answers the profile page's API under the API's own id, contributes its screen and requires the wardrobe for the skins`() {
        assertEquals(ProfilePageApi.ID, ProfilePageModule.id)
        assertEquals(mapOf(ProfilePageApi.ID to ProfilePageApi.VERSION), ProfilePageModule.provides)
        assertEquals(setOf("dev.hivens.profile.page.api"), ProfilePageModule.apiPackages.getValue(ProfilePageApi.ID))
        val screen = ProfilePageModule.contributions.filterIsInstance<ScreenContribution>().single()
        assertEquals(ProfilePage.Screen.value, screen.id)
        assertTrue(WardrobePageApi.ID in ProfilePageModule.requires)
    }

    @Test
    fun `the section the page shows is one per page, and the skins it is drawn with the app's, both keys of the module's own`() {
        assertEquals(ScopeLevel.Page, ProfileSelectionSource.level)
        assertEquals(ScopeLevel.App, ProfileSkinsSource.level)
    }

    @Test
    fun `the module's name, its screen and every widget it brings are named in every language it ships`() {
        val keys = listOf(ProfilePageModule.name, "screen.profile") + ProfilePageModule.widgets.all().values.filter { it.kind.value != "screen.profile" }.map { it.displayName }
        ModuleStrings.SHIPPED_LANGUAGES.forEach { tag ->
            val words = assertNotNull(ProfilePageModule.strings.tables[tag], tag)
            keys.forEach { key -> assertTrue(words[key].orEmpty().isNotBlank(), "$key in $tag") }
        }
    }
}
