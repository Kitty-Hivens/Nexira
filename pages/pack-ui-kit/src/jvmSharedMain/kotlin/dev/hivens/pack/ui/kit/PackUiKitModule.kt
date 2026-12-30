package dev.hivens.pack.ui.kit

import dev.hivens.pack.mods.api.PackModsApi
import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.system.api.SystemApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.launch.api.LaunchApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.pack.versions.page.api.PackVersionsPageApi
import dev.hivens.packs.api.PacksApi
import dev.hivens.pages.api.PagesApi
import dev.hivens.profile.page.api.ProfilePageApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.ApiVersion

/**
 * The parts the pages of packs share, as the application carries them: compiled in. It brings no widget and no screen. It declares what its parts are made
 * from over the engine, and carries the words they say.
 */
object PackUiKitModule : CompiledModule {
    const val ID: String = "nexira.pack.ui.kit"

    override val id: String = ID
    override val name: String = "pack.ui.kit.name"
    override val strings: ModuleStrings = ModuleStrings.resources(PackUiKitModule::class.java, ID)

    // Offered by its id, so a page that draws with it requires it and brings it in.
    override val version: ApiVersion = ApiVersion(1, 1)

    // Each read where it is brought in: the packs' launches and commands, the pages a part opens, the session a launch
    // runs as, the sources the catalogue lists, the words by the language module and the look the kit reads. The
    // launch is among them for the builds a loader publishes, which the loader picker offers a person.
    /** What it draws with, so a change to the components is a version it can be refused on. */
    override val requires: Map<String, ApiVersion> = mapOf(NxUi.ID to NxUi.VERSION)

    override val uses: Map<String, ApiVersion> = mapOf(
        AppFilesApi.ID to AppFilesApi.VERSION,
        PackModsApi.ID to PackModsApi.VERSION,
        SystemApi.ID to SystemApi.VERSION,
        PacksApi.ID to PacksApi.VERSION,
        LaunchApi.ID to LaunchApi.VERSION,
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
