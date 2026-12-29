package dev.hivens.wardrobe.page

import dev.hivens.ui.nx.NxUi
import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.history.api.HistoryApi
import dev.hivens.filepicker.api.FilePickerApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.wardrobe.api.WardrobeApi
import dev.hivens.wardrobe.page.api.WardrobePage
import dev.hivens.wardrobe.page.api.WardrobePageApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion
import dev.hivens.widget.model.WidgetKind

/**
 * The wardrobe of skins as the application carries it: compiled in. It
 * contributes the screen to the pages, brings the widget `screen.wardrobe` that draws it and answers the wardrobe page's
 * API. The skins are the wardrobe module's, read and worn through its keys.
 */
object WardrobePageModule : CompiledModule {
    const val ID: String = WardrobePageApi.ID

    override val id: String = ID
    override val name: String = "wardrobe.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(WardrobePageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(WardrobePageApi.ID to WardrobePageApi.VERSION)

    // The layers it draws over, the pages it is one of, and the wardrobe it shows.
    override val requires: Map<String, ApiVersion> = mapOf(
        NxUi.ID to NxUi.VERSION,
        UiLayersApi.ID to UiLayersApi.VERSION,
        PagesApi.ID to PagesApi.VERSION,
        WardrobeApi.ID to WardrobeApi.VERSION,
    )

    // The accounts, whose session says whether there is anybody to dress, the way back, the words and
    // the look of the kit, read where they are brought in.
    override val uses: Map<String, ApiVersion> = mapOf(
        AccountsApi.ID to AccountsApi.VERSION,
        HistoryApi.ID to HistoryApi.VERSION,
        FilePickerApi.ID to FilePickerApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(
        WardrobePage.Screen.value.let { id -> ScreenContribution(id, "screen.$id", WidgetKind("screen.$id")) },
        widgetsOf(wardrobePageWidgets),
    )
}
