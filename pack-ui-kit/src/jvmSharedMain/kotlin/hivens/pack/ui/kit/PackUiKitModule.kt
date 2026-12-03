package hivens.pack.ui.kit

import hivens.accounts.api.AccountsApi
import hivens.catalogue.api.CatalogueApi
import hivens.core.api.HostApis
import hivens.i18n.api.I18nApi
import hivens.look.icon.api.IconApi
import hivens.look.manager.api.LookApi
import hivens.pack.versions.page.api.PackVersionsPageApi
import hivens.packs.api.PacksApi
import hivens.pages.api.PagesApi
import hivens.profile.page.api.ProfilePageApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleStrings
import hivens.widget.model.ApiVersion

/**
 * The parts the pages of packs share, as the application carries them: compiled in, and brought in by a document that
 * names [ID] or by a module that requires it. It brings no widget and no screen. It declares what its parts are made
 * from over the engine, and carries the words they say.
 */
object PackUiKitModule : CompiledModule {
    const val ID: String = "nexira.pack.ui.kit"

    override val id: String = ID
    override val name: String = "pack.ui.kit.name"
    override val strings: ModuleStrings = ModuleStrings.resources(PackUiKitModule::class.java, ID)

    // Offered by its id, so a page that draws with it requires it and brings it in.
    override val version: ApiVersion = ApiVersion(1, 0)
    override val requires: Map<String, ApiVersion> = mapOf(HostApis.ENGINE to ApiVersion(1, 0))

    // Each read where it is brought in: the packs' launches and commands, the pages a part opens, the session a launch
    // runs as, the sources the catalogue lists, the words by the language module and the look the kit reads.
    override val uses: Map<String, ApiVersion> = mapOf(
        PacksApi.ID to PacksApi.VERSION,
        PagesApi.ID to PagesApi.VERSION,
        ProfilePageApi.ID to ProfilePageApi.VERSION,
        PackVersionsPageApi.ID to PackVersionsPageApi.VERSION,
        AccountsApi.ID to AccountsApi.VERSION,
        CatalogueApi.ID to CatalogueApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(PackKitKeys)
}
