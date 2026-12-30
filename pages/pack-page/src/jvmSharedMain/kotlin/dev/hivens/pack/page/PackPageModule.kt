package dev.hivens.pack.page

import dev.hivens.pack.mods.api.PackModsApi
import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.system.api.SystemApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.activity.api.ActivityApi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.console.api.ConsoleApi
import dev.hivens.filepicker.api.FilePickerApi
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
import dev.hivens.pack.page.api.PackPageKeys
import dev.hivens.pack.page.api.PackPageStyle
import dev.hivens.pack.page.api.PackPageStyleContribution
import dev.hivens.pack.page.api.PackPageStyles
import dev.hivens.pack.page.api.packPageStyle
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackView
import dev.hivens.pages.api.PagesApi
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.browse.page.api.BrowsePageApi
import dev.hivens.history.api.HistoryApi
import dev.hivens.pack.versions.page.api.PackVersionsPageApi
import dev.hivens.project.page.api.ProjectPageApi
import dev.hivens.pages.api.pageValue
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.TakenContributions
import dev.hivens.module.api.ofKind
import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.scope.command
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsDomain
import dev.hivens.services.SettingsStores
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.widget.api.widgetsOf
import dev.hivens.widget.model.WidgetKind
import dev.hivens.scope.KeyContribution
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.scope.flowSource
import dev.hivens.worlds.api.WorldsApi
import dev.hivens.module.ApiVersion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import org.slf4j.LoggerFactory

/**
 * An installed pack's page as the application carries it: compiled in. It
 * answers the pack page's API: it declares the values the page is opened with and which packs it may still be about,
 * and contributes the page's screen, drawn by its widget `screen.pack`. The page is drawn in a style,
 * and any module may bring one ([PackPageStyleContribution]): the stage is this module's own. A banner's video plays
 * through the media module, where one is brought in.
 */
object PackPageModule : CompiledModule {
    const val ID: String = PackPageApi.ID

    /** The style the page has until the person chooses another. */
    internal const val STAGE: String = "stage"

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

    // Each read where it is brought in: the pages it leads to and the way back, the packs and their commands, what a pack is launched with by default, the session a launch runs as, the catalogue a
    // pack's content is found in, the console a pack's logs are read in, the widget its worlds are shown by, the selection the content tab hands on, the
    // video a banner plays, the words by the language module and the look the kit reads.
    override val uses: Map<String, ApiVersion> = mapOf(
        AppFilesApi.ID to AppFilesApi.VERSION,
        PackModsApi.ID to PackModsApi.VERSION,
        SystemApi.ID to SystemApi.VERSION,
        PacksApi.ID to PacksApi.VERSION,
        LaunchApi.ID to LaunchApi.VERSION,
        AccountsApi.ID to AccountsApi.VERSION,
        CatalogueApi.ID to CatalogueApi.VERSION,
        ConsoleApi.ID to ConsoleApi.VERSION,
        HistoryApi.ID to HistoryApi.VERSION,
        PackVersionsPageApi.ID to PackVersionsPageApi.VERSION,
        ProjectPageApi.ID to ProjectPageApi.VERSION,
        BrowsePageApi.ID to BrowsePageApi.VERSION,
        ActivityApi.ID to ActivityApi.VERSION,
        MediaApi.ID to MediaApi.VERSION,
        WorldsApi.ID to WorldsApi.VERSION,
        FilePickerApi.ID to FilePickerApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
    )
    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(PackPageStyleContribution::class.java)
    override val contributions: List<ModuleContribution> = listOf(
        PackPageDeclares,
        ScreenContribution(PackPage.Screen.value, "screen.${PackPage.Screen.value}", WidgetKind("screen.${PackPage.Screen.value}")),
        packPageStyle(STAGE, "pack.page.style.stage", StageKind),
        widgetsOf(packPageWidgets),
    )
}

/** The style chosen, in `settings/pack.page.json`. One no module brings is kept, since the module may come back. */
@Serializable
internal data class PackPageSettings(val style: String = PackPageModule.STAGE)

internal object PackPageSettingsDomain : SettingsDomain<PackPageSettings>("pack.page", PackPageSettings.serializer()) {
    override fun defaults(): PackPageSettings = PackPageSettings()
}

/** The styles [taken] brings, the first of an id where two modules name theirs alike. */
internal fun stylesOf(taken: List<TakenContribution<ModuleContribution>>, chosen: String): PackPageStyles {
    val all = taken.ofKind<PackPageStyleContribution>().map { (module, it) -> PackPageStyle(it.id, it.label, module, it.kind) }
    val offered = all.distinctBy { it.id }
    (all - offered.toSet()).forEach { log.warn("The style {} of {} is left out: another module brought one of that name first", it.id, it.module) }
    return PackPageStyles(offered, chosen)
}

private val log = LoggerFactory.getLogger(PackPageModule::class.java)

/**
 * The page's keys: the values it is opened with, read on the page, the packs it may still be about, and what it is made
 * from, over the engine's services the host offers this module, and the styles it can be drawn in.
 */
private object PackPageDeclares : KeyContribution {
    override val id: String = "pack.page.keys"
    override val label: String = "Pack page"

    override fun declare(keys: ModuleKeys) {
        keys.pageValue(PackPage.Pack)
        keys.pageValue(PackPage.Settings)
        // Said and answered by the page itself, for the style drawn on it.
        keys.owned(PackPageKeys.Page)
        keys.owned(PackPageKeys.ShowSection)
        keys.owned(PackPageKeys.OpenSettings)
        // A pack's page is about a pack the library has: one deleted leaves the history with its page. Without a packs
        // module there is no pack to be about.
        keys.source(PackPage.Pack.present, sample = { emptySet() }) { app ->
            val library = app.find(PackKeys.Library)?.state ?: return@source flowSource(MutableStateFlow(emptySet()))
            fun ids(packs: List<PackView>): Set<JsonElement> = packs.mapTo(HashSet()) { PackPage.Pack.json(it.id) }
            flowSource(library.map(::ids).stateIn(app.coroutineScope, SharingStarted.Eagerly, ids(library.value)))
        }
        // The choice stays in here: the page's API names the styles, and the one chosen is read and set through that.
        keys.settings(PackPageSettingsDomain, SourceKey("pack.page.settings.kept"), CommandKey("pack.page.settings.kept.update"))
        keys.source(PackPageKeys.Styles, sample = { PackPageStyles(emptyList(), PackPageModule.STAGE) }) { app ->
            val taken = app.services.find<TakenContributions>()?.all ?: MutableStateFlow(emptyList())
            val kept = app.services.get<SettingsStores>().of(PackPageSettingsDomain).value
            fun now() = stylesOf(taken.value, kept.value.style)
            flowSource(combine(taken, kept) { all, choice -> stylesOf(all, choice.style) }.stateIn(app.coroutineScope, SharingStarted.Eagerly, now()))
        }
        keys.command(PackPageKeys.ChooseStyle) { app ->
            val store = app.services.get<SettingsStores>().of(PackPageSettingsDomain)
            command { style -> store.update(SettingsChange { it.copy(style = style) }) }
        }
        keys.source(PackPageEngineSource) { app -> flowSource(MutableStateFlow(PackPageEngine(app.services, app.coroutineScope))) }
    }
}
