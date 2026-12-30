package dev.hivens.source.mirror

import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.app.files.api.AppFiles
import dev.hivens.packs.api.PacksApi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.catalogue.api.PackListing
import dev.hivens.catalogue.api.PackSourceContribution
import dev.hivens.catalogue.api.ProjectListing
import dev.hivens.catalogue.api.ProjectSourceContribution
import dev.hivens.catalogue.api.ProjectTypes
import dev.hivens.catalogue.api.SourceFilter
import dev.hivens.catalogue.api.SourceFilterOption
import dev.hivens.catalogue.api.SourceIcon
import dev.hivens.cache.CacheConfig
import dev.hivens.cache.StaleMode
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.api.interfaces.ReadingLanguage
import dev.hivens.http.HttpClientProvider
import dev.hivens.launch.runtime.RuntimeProvisioner
import dev.hivens.launcher.cache.CacheFactory
import dev.hivens.pack.apply.ApplyJournal
import dev.hivens.pack.apply.PackSnapshotService
import dev.hivens.pack.content.ModRoster
import dev.hivens.packs.api.PackRepository
import dev.hivens.transfer.TransferEngine
import dev.hivens.launcher.sources.EngineSources
import dev.hivens.packs.api.SourcePackWork
import dev.hivens.module.api.CompiledModule
import dev.hivens.scope.KeyContribution
import dev.hivens.services.LevelServices
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.scope.service
import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel

/**
 * The Hivens mirror as a source of the catalogue, as the application carries it:
 * compiled in.
 */
object MirrorSourceModule : CompiledModule {
    const val ID: String = "nexira.source.mirror"

    override val id: String = ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(MirrorSourceModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(CatalogueApi.ID to CatalogueApi.VERSION)

    // The record every operation on one of its packs takes, which the packs API publishes.
    override val uses: Map<String, ApiVersion> = mapOf(AppFilesApi.ID to AppFilesApi.VERSION, PacksApi.ID to PacksApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(MirrorSourceKeys, MirrorPackSource, MirrorProjectSource)

    private const val NAME = "mirror.name"
}

/** The mirror's listing, answering as well for what the mirror does to its packs. */
class MirrorPacks(val listing: MirrorListing, work: SourcePackWork) : PackListing by listing, SourcePackWork by work

/**
 * Makes what answers for the mirror, once for the app: its client, what installs and updates its packs, and the listing
 * over them. From the host come the network, the folder and what any pack is worked on with. [MirrorPackSource] hands
 * the catalogue the listing, and the packs its work.
 */
object MirrorSourceKeys : KeyContribution {
    override val id: String = "mirror.source"
    override val label: String = "Hivens mirror"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context ->
            SmrtPackClient(context.services.get<HttpClientProvider>(), caches = SmrtPackCaches.from(context.services.get<CacheFactory>()))
        }
        keys.service(ScopeLevel.App) { context ->
            val host = context.services
            val settings = host.get<ISettingsService>()
            val reading = host.find<ReadingLanguage>()
            val client = host.get<SmrtPackClient>()
            val data = AppFiles.found.folder
            val runtimes = host.get<RuntimeProvisioner>()
            val repository = host.get<PackRepository>()
            val roster = host.get<ModRoster>()
            val languages = { reading?.tags() ?: listOf(settings.getSettings().locale) }
            val pinned = PinnedFiles(host.get<HttpClientProvider>(), PinnedFiles.kept(host.get<CacheFactory>()))
            val sync = SmrtSyncService(pinned, host.get<TransferEngine>(), runtimes.loaders::carriedBy, roster)
            val updater = MirrorUpdater(client, sync, repository, host.get<PackSnapshotService>(), host.get<ApplyJournal>(), data, roster, languages)
            MirrorPacks(
                MirrorListing(client, languages = languages),
                MirrorPackWork(client, MirrorInstaller(sync, runtimes, repository, data), updater),
            )
        }
        keys.service(ScopeLevel.App) { context ->
            // Long enough for the questions one page asks, and in memory: a file the catalogue could not
            // name is looked at once. A file the mirror does not know is not kept, since it may learn of it.
            val seen = context.services.get<CacheFactory>().createInMemory<MirrorMod>(
                "mirror-mods",
                CacheConfig(ttlMs = 10 * 60_000L, staleTtlMs = 0L, staleMode = StaleMode.FallbackOnFailure, maxEntries = 32),
            )
            MirrorProjects(context.services.get<SmrtPackClient>().asRegistry(), seen)
        }
    }
}

/**
 * The mirror's listing as a pack source. It answers with its whole listing whatever page
 * is asked, so it does not page, and it splits its list by who built a pack: the mirror
 * itself or a member of its community. It installs, updates, reattaches and repairs its
 * packs.
 */
object MirrorPackSource : PackSourceContribution {
    /** The id every mirror pack record carries. */
    val ID: String = EngineSources.Mirror.id

    /** The filter a card names under [CatalogueCard.facets][dev.hivens.catalogue.api.CatalogueCard.facets], and its two options. */
    const val BUILT_BY: String = "builtBy"
    const val OWN: String = "own"
    const val COMMUNITY: String = "community"

    const val LABEL: String = "source.name"
    const val PLACE: String = "source.place"
    const val BUILT_BY_LABEL: String = "filter.builtBy"
    const val COMMUNITY_LABEL: String = "filter.builtBy.community"

    override val id: String = ID
    override val label: String = LABEL
    override val place: String = PLACE
    override val icon: SourceIcon = SourceIcon.Named("storage")
    override val paged: Boolean = false
    override val filters: List<SourceFilter> = listOf(
        SourceFilter(
            id = BUILT_BY,
            label = BUILT_BY_LABEL,
            options = listOf(
                // The mirror's own packs go by the mirror's name.
                SourceFilterOption(OWN, LABEL, SourceIcon.Named("verified")),
                SourceFilterOption(COMMUNITY, COMMUNITY_LABEL, SourceIcon.Named("groups")),
            ),
        ),
    )

    override fun open(services: LevelServices): PackListing = services.get<MirrorPacks>()
}

/**
 * The mirror's registry of mods as a project source. It keeps a page for every jar the
 * mirror has seen, so a mod pinned from CurseForge or a release on GitHub, shipped in one of
 * its packs, has a name where no other source knows the file. It indexes mods alone.
 */
object MirrorProjectSource : ProjectSourceContribution {
    override val id: String = MirrorPackSource.ID
    override val label: String = MirrorPackSource.LABEL
    override val types: Set<String> = setOf(ProjectTypes.MOD)
    override val searches: Boolean = false

    override fun open(services: LevelServices): ProjectListing = services.get<MirrorProjects>()
}
