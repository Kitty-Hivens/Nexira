package hivens.pack.page

import hivens.accounts.api.AccountsApi
import hivens.activity.api.ActivityApi
import hivens.catalogue.api.CatalogueApi
import hivens.console.api.ConsoleApi
import hivens.core.api.HostApis
import hivens.i18n.api.I18nApi
import hivens.look.icon.api.IconApi
import hivens.look.manager.api.LookApi
import hivens.look.motion.api.MotionApi
import hivens.look.surface.api.SurfaceApi
import hivens.media.api.MediaApi
import hivens.packs.api.PacksApi
import hivens.pack.page.api.PackPage
import hivens.pack.page.api.PackPageApi
import hivens.pack.ui.kit.PackUiKitModule
import hivens.packs.api.PackKeys
import hivens.packs.api.PackView
import hivens.pages.api.PagesApi
import hivens.pages.api.pageValue
import hivens.widget.api.CompiledModule
import hivens.widget.api.KeyContribution
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleKeys
import hivens.widget.api.ModuleStrings
import hivens.widget.api.flowSource
import hivens.widget.model.ApiVersion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.JsonElement

/**
 * An installed pack's page as the application carries it: compiled in, and brought in by a document that names [ID]. It
 * answers the pack page's API: it declares the values the page is opened with and which packs it may still be about,
 * and brings [PackDetailScreen], the page with its hero, its tabs and its settings. The launcher's screens module still
 * contributes the screen and draws it with [PackDetailScreen], since where its content tab says what it has selected is
 * the window's. A banner's video plays through the media module, where one is brought in.
 */
object PackPageModule : CompiledModule {
    const val ID: String = PackPageApi.ID

    override val id: String = ID
    override val name: String = "pack.page.name"
    override val strings: ModuleStrings = ModuleStrings.resources(PackPageModule::class.java, ID)
    override val provides: Map<String, ApiVersion> = mapOf(PackPageApi.ID to PackPageApi.VERSION)
    override val apiPackages: Map<String, Set<String>> =
        mapOf(PackPageApi.ID to setOf(PackPageApi::class.java.name.substringBeforeLast('.')))

    // The pages hold its values, the engine keeps the pack, and the kit draws it.
    override val requires: Map<String, ApiVersion> = mapOf(
        PagesApi.ID to PagesApi.VERSION,
        HostApis.ENGINE to ApiVersion(1, 0),
        PackUiKitModule.ID to PackUiKitModule.version,
    )

    // Each read where it is brought in: the packs and their commands, the session a launch runs as, the catalogue a
    // pack's content is found in, the console a pack's logs are read in, the selection the content tab hands on, the
    // video a banner plays, the words by the language module and the look the kit reads.
    override val uses: Map<String, ApiVersion> = mapOf(
        PacksApi.ID to PacksApi.VERSION,
        AccountsApi.ID to AccountsApi.VERSION,
        CatalogueApi.ID to CatalogueApi.VERSION,
        ConsoleApi.ID to ConsoleApi.VERSION,
        ActivityApi.ID to ActivityApi.VERSION,
        MediaApi.ID to MediaApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(PackPageKeys)
}

/**
 * The page's keys: the values it is opened with, read on the page, the packs it may still be about, and what it is made
 * from, over the engine's services the host offers this module.
 */
private object PackPageKeys : KeyContribution {
    override val id: String = "pack.page.keys"
    override val label: String = "Pack page"

    override fun declare(keys: ModuleKeys) {
        keys.pageValue(PackPage.Pack)
        keys.pageValue(PackPage.Settings)
        // A pack's page is about a pack the library has: one deleted leaves the history with its page. Without a packs
        // module there is no pack to be about.
        keys.source(PackPage.Pack.present, sample = { emptySet() }) { app ->
            val library = app.find(PackKeys.Library)?.state ?: return@source flowSource(MutableStateFlow(emptySet()))
            fun ids(packs: List<PackView>): Set<JsonElement> = packs.mapTo(HashSet()) { PackPage.Pack.json(it.id) }
            flowSource(library.map(::ids).stateIn(app.coroutineScope, SharingStarted.Eagerly, ids(library.value)))
        }
        keys.source(PackPageEngineSource) { app -> flowSource(MutableStateFlow(PackPageEngine(app.services, app.coroutineScope))) }
    }
}
