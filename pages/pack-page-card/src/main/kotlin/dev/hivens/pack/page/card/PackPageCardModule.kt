package dev.hivens.pack.page.card

import dev.hivens.accounts.api.AccountsApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.media.api.MediaApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.pack.page.api.PackPageApi
import dev.hivens.pack.page.api.packPageStyle
import dev.hivens.pack.page.card.generated.PackPageCardWidgetRegistry
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.pack.versions.page.api.PackVersionsPageApi
import dev.hivens.packs.api.PacksApi
import dev.hivens.pages.api.PagesApi
import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.widget.api.widgetsOf
import dev.hivens.widget.model.WidgetKind

/** The style a pack's page had up to 2.5.2, one the person can choose. */
object PackPageCardModule : CompiledModule {
    const val ID: String = "nexira.pack.page.card"

    override val id: String = ID
    override val name: String = "pack.page.card.name"
    override val strings: ModuleStrings = ModuleStrings.resources(PackPageCardModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(
        PackPageApi.ID to PackPageApi.VERSION,
        PackUiKitModule.ID to PackUiKitModule.version,
        NxUi.ID to NxUi.VERSION,
        UiLayersApi.ID to UiLayersApi.VERSION,
    )

    // The pack and the session a launch of it runs as, the update waiting on it and the builds it leads to, the banner's video, the localized strings and the axes of the look the kit reads. It draws without any of them.
    override val uses: Map<String, ApiVersion> = mapOf(
        PacksApi.ID to PacksApi.VERSION,
        AccountsApi.ID to AccountsApi.VERSION,
        PagesApi.ID to PagesApi.VERSION,
        PackVersionsPageApi.ID to PackVersionsPageApi.VERSION,
        MediaApi.ID to MediaApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(
        packPageStyle("card", "pack.page.card.style", WidgetKind("pack.page.card")),
        widgetsOf(PackPageCardWidgetRegistry),
    )
}
