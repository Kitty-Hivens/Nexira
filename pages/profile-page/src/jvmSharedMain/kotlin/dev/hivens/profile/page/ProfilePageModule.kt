package dev.hivens.profile.page

import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.system.api.SystemApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.accounts.nx.AccountsNxModule
import dev.hivens.filepicker.api.FilePickerApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.profile.page.api.ProfilePage
import dev.hivens.profile.page.api.ProfilePageApi
import dev.hivens.smartycraft.api.SmartyCraftApi
import dev.hivens.wardrobe.api.WardrobeApi
import dev.hivens.wardrobe.page.api.WardrobePageApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion
import dev.hivens.widget.model.WidgetKind

/**
 * The player's profile as the application carries it: compiled in. It
 * contributes the screen to the pages, brings the widget `screen.profile` that draws it with the sections it is made of,
 * declares the section the page shows ([ProfilePageKeys]), and answers the profile page's API. The skin it shows is the
 * wardrobe's.
 */
object ProfilePageModule : CompiledModule {
    const val ID: String = ProfilePageApi.ID

    override val id: String = ID
    override val name: String = "profile.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(ProfilePageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(ProfilePageApi.ID to ProfilePageApi.VERSION)

    // The sign-in forms are drawn by the module that draws the accounts, the wardrobe keeps the skins the profile shows,
    // and the host offers where the launcher keeps its files, which a
    // picked skin is copied under.
    override val requires: Map<String, ApiVersion> = mapOf(
        NxUi.ID to NxUi.VERSION,
        PagesApi.ID to PagesApi.VERSION,
        WardrobePageApi.ID to WardrobePageApi.VERSION,
        WardrobeApi.ID to WardrobeApi.VERSION,
        AccountsNxModule.ID to AccountsNxModule.version,
    )

    // The accounts the sections show and sign in, the balance of SmartyCraft's, the words and the look of the kit, read
    // where they are brought in.
    override val uses: Map<String, ApiVersion> = mapOf(
        AppFilesApi.ID to AppFilesApi.VERSION,
        SmartyCraftApi.ID to SmartyCraftApi.VERSION,
        SystemApi.ID to SystemApi.VERSION,
        AccountsApi.ID to AccountsApi.VERSION,
        FilePickerApi.ID to FilePickerApi.VERSION,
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
        widgetsOf(profilePageWidgets),
    )
}
