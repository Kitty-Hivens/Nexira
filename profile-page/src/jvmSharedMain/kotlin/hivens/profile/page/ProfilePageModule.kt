package hivens.profile.page

import hivens.accounts.api.AccountsApi
import hivens.core.api.HostApis
import hivens.i18n.api.I18nApi
import hivens.look.cursor.api.CursorApi
import hivens.look.icon.api.IconApi
import hivens.look.manager.api.LookApi
import hivens.look.motion.api.MotionApi
import hivens.look.surface.api.SurfaceApi
import hivens.pages.api.PagesApi
import hivens.pages.api.ScreenContribution
import hivens.profile.page.api.ProfilePage
import hivens.profile.page.api.ProfilePageApi
import hivens.wardrobe.page.api.WardrobePageApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleStrings
import hivens.widget.api.WidgetRegistry
import hivens.widget.model.ApiVersion
import hivens.widget.model.WidgetKind

/**
 * The player's profile as the application carries it: compiled in, and brought in by a document that names [ID]. It
 * contributes the screen to the pages, brings the widget `screen.profile` that draws it with the sections it is made
 * of, the sign-in form among them, declares the section the page shows ([ProfilePageKeys]), and answers the profile
 * page's API. The skin it shows is the wardrobe's.
 */
object ProfilePageModule : CompiledModule {
    const val ID: String = ProfilePageApi.ID

    override val id: String = ID
    override val name: String = "profile.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(ProfilePageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(ProfilePageApi.ID to ProfilePageApi.VERSION)
    override val apiPackages: Map<String, Set<String>> =
        mapOf(ProfilePageApi.ID to setOf(ProfilePageApi::class.java.name.substringBeforeLast('.')))

    // The wardrobe keeps the skins the profile shows, and the host offers where the launcher keeps its files, which a
    // picked skin is copied under, with the engine.
    override val requires: Map<String, ApiVersion> = mapOf(
        PagesApi.ID to PagesApi.VERSION,
        WardrobePageApi.ID to WardrobePageApi.VERSION,
        HostApis.ENGINE to ApiVersion(1, 0),
    )

    // The accounts the sections show and sign in, the words and the look of the kit, read where they are brought in.
    override val uses: Map<String, ApiVersion> = mapOf(
        AccountsApi.ID to AccountsApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(
        ProfilePageKeys,
        ProfilePage.Screen.value.let { id -> ScreenContribution(id, "screen.$id", WidgetKind("screen.$id")) },
    )
    override val widgets: WidgetRegistry get() = profilePageWidgets
}
