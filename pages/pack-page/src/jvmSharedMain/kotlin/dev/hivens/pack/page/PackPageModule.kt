package dev.hivens.pack.page

import dev.hivens.ui.nx.NxUi
import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.activity.api.ActivityApi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.console.api.ConsoleApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.launch.api.LaunchApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.media.api.MediaApi
import dev.hivens.packs.api.PacksApi
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pack.page.api.PackPageApi
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackView
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.pageValue
import dev.hivens.module.api.CompiledModule
import dev.hivens.scope.KeyContribution
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.scope.flowSource
import dev.hivens.worlds.api.WorldsApi
import dev.hivens.module.ApiVersion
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

    // The pages hold its values, the engine keeps the pack, and the kit draws it.
    override val requires: Map<String, ApiVersion> = mapOf(
        NxUi.ID to NxUi.VERSION,
        UiLayersApi.ID to UiLayersApi.VERSION,
        PagesApi.ID to PagesApi.VERSION,
        PackUiKitModule.ID to PackUiKitModule.version,
    )

    // Each read where it is brought in: the packs and their commands, what a pack is launched with by default, the session a launch runs as, the catalogue a
    // pack's content is found in, the console a pack's logs are read in, the widget its worlds are shown by, the selection the content tab hands on, the
    // video a banner plays, the words by the language module and the look the kit reads.
    override val uses: Map<String, ApiVersion> = mapOf(
        PacksApi.ID to PacksApi.VERSION,
        LaunchApi.ID to LaunchApi.VERSION,
        AccountsApi.ID to AccountsApi.VERSION,
        CatalogueApi.ID to CatalogueApi.VERSION,
        ConsoleApi.ID to ConsoleApi.VERSION,
        ActivityApi.ID to ActivityApi.VERSION,
        MediaApi.ID to MediaApi.VERSION,
        WorldsApi.ID to WorldsApi.VERSION,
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
