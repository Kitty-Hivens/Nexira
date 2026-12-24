package dev.hivens.accounts.nx

import dev.hivens.accounts.api.AccountsApi
import dev.hivens.accounts.nx.generated.AccountsNxWidgetRegistry
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.pages.api.PagesApi
import dev.hivens.profile.page.api.ProfilePageApi
import dev.hivens.rails.api.RailsApi
import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.wardrobe.api.WardrobeApi
import dev.hivens.widget.api.widgetsOf

/** The accounts drawn with the kit: the rail's button with the card it opens, and the sign-in forms other pages place. */
object AccountsNxModule : CompiledModule {
    const val ID: String = "nexira.accounts.nx"

    override val id: String = ID

    /** What a page that draws its sign-in forms names it by. */
    override val version: ApiVersion = ApiVersion(1, 0)
    override val name: String = "accounts.nx.name"
    override val strings: ModuleStrings = ModuleStrings.resources(AccountsNxModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(
        AccountsApi.ID to AccountsApi.VERSION,
        NxUi.ID to NxUi.VERSION,
        UiLayersApi.ID to UiLayersApi.VERSION,
    )

    // The skins the faces are read off, the page a narrow window shows instead of the card, the rail the button stands in, the localized strings and
    // the axes of the look the kit reads. It draws without any of them.
    override val uses: Map<String, ApiVersion> = mapOf(
        WardrobeApi.ID to WardrobeApi.VERSION,
        PagesApi.ID to PagesApi.VERSION,
        ProfilePageApi.ID to ProfilePageApi.VERSION,
        RailsApi.ID to RailsApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(widgetsOf(AccountsNxWidgetRegistry))
}
