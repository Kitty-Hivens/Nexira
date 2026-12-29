package dev.hivens.catalogue.kit

import dev.hivens.system.api.SystemApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.browse.page.api.BrowsePageApi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.catalogue.pack.page.api.CataloguePackPageApi
import dev.hivens.content.kit.ContentKitModule
import dev.hivens.i18n.api.I18nApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.pack.page.api.PackPageApi
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.packs.api.PacksApi
import dev.hivens.pages.api.PagesApi
import dev.hivens.launch.api.LaunchApi
import dev.hivens.project.page.api.ProjectPageApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.widgetsOf
import dev.hivens.module.ApiVersion

/**
 * The parts the catalogue's pages share, as the application carries them: compiled in. It brings no screen and no key: the header of a project's or a pack's
 * page and the facts in it, the table of builds and the changelog, the way an install asks where and says how it went,
 * the search a project's tag opens and the follower that keeps a catalogue link inside the launcher, and the blocks the
 * right rail describes a project with, which are its widgets. It carries the words they say.
 */
object CatalogueKitModule : CompiledModule {
    const val ID: String = "nexira.catalogue.kit"

    override val id: String = ID
    override val name: String = "catalogue.kit.name"
    override val strings: ModuleStrings = ModuleStrings.resources(CatalogueKitModule::class.java, ID)

    // Offered by its id, so a page that draws with it requires it and brings it in.
    override val version: ApiVersion = ApiVersion(1, 0)

    // A pack's picture is the pack kit's, and a loader's mark and an age the content kit's.
    override val requires: Map<String, ApiVersion> = mapOf(
        NxUi.ID to NxUi.VERSION,
        UiLayersApi.ID to UiLayersApi.VERSION,
        PackUiKitModule.ID to PackUiKitModule.version,
        ContentKitModule.ID to ContentKitModule.version,
    )

    // Each read where it is brought in: the catalogue it describes and installs from, the packs it installs into and the
    // loaders one can be made with, the pages a link, a tag and an install open, the sign-ins a pack asks for, the words
    // by the language module and the look the kit reads.
    override val uses: Map<String, ApiVersion> = mapOf(
        SystemApi.ID to SystemApi.VERSION,
        CatalogueApi.ID to CatalogueApi.VERSION,
        PacksApi.ID to PacksApi.VERSION,
        LaunchApi.ID to LaunchApi.VERSION,
        PagesApi.ID to PagesApi.VERSION,
        PackPageApi.ID to PackPageApi.VERSION,
        BrowsePageApi.ID to BrowsePageApi.VERSION,
        CataloguePackPageApi.ID to CataloguePackPageApi.VERSION,
        ProjectPageApi.ID to ProjectPageApi.VERSION,
        AccountsApi.ID to AccountsApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(widgetsOf(catalogueKitWidgets))
}
