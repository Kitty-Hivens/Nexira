package dev.hivens.source.modrinth

import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.app.files.api.AppFiles
import kotlinx.serialization.json.Json
import dev.hivens.launch.runtime.RuntimeProvisioner
import dev.hivens.launch.api.LaunchApi
import dev.hivens.transfer.TransferEngine
import dev.hivens.http.HttpClientProvider
import dev.hivens.packs.api.PacksApi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.catalogue.api.CatalogueCard
import dev.hivens.catalogue.api.PackListing
import dev.hivens.catalogue.api.PackSourceContribution
import dev.hivens.catalogue.api.ProjectListing
import dev.hivens.catalogue.api.ProjectSourceContribution
import dev.hivens.catalogue.api.ProjectTypes
import dev.hivens.catalogue.api.SourceIcon
import dev.hivens.packs.api.PackRepository
import dev.hivens.cache.CacheConfig
import dev.hivens.cache.StaleMode
import dev.hivens.launcher.cache.CacheFactory
import dev.hivens.pack.content.ModRoster
import dev.hivens.launcher.sources.EngineSources
import dev.hivens.packs.api.SourcePackWork
import dev.hivens.pack.apply.ApplyJournal
import dev.hivens.pack.apply.PackSnapshotService
import dev.hivens.module.api.CompiledModule
import dev.hivens.scope.KeyContribution
import dev.hivens.services.LevelServices
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.services.get
import dev.hivens.scope.service
import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel

/**
 * Modrinth as a source of the catalogue, as the application carries it: compiled in. It brings two
 * sources, its modpacks and its projects, the second also listing the first in a search.
 */
object ModrinthSourceModule : CompiledModule {
    const val ID: String = "nexira.source.modrinth"

    override val id: String = ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(ModrinthSourceModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(CatalogueApi.ID to CatalogueApi.VERSION)

    // The record every operation on one of its packs takes, which the packs API publishes.
    // A pack names its loader, which is found among those the launch has.
    override val uses: Map<String, ApiVersion> = mapOf(AppFilesApi.ID to AppFilesApi.VERSION, PacksApi.ID to PacksApi.VERSION, LaunchApi.ID to LaunchApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(ModrinthSourceKeys, ModrinthPackSource, ModrinthProjectSource, MrpackFormat)

    private const val NAME = "modrinth.name"
}

/**
 * The pack listing, through a search cache for the app, which is also what Modrinth does
 * to the packs it installs, and the project search.
 */
private class ModrinthAnswers(val packs: ModrinthPacks, val projects: ProjectListing)

/** Modrinth's pack listing, answering as well for what Modrinth does to its packs. */
private class ModrinthPacks(listing: PackListing, work: SourcePackWork) : PackListing by listing, SourcePackWork by work

/**
 * Makes what answers for Modrinth, once for the app: its client, what installs and updates a pack from its archives, and
 * the listings over them. From the host come the network, the folder and what any pack is worked on with. The two
 * sources hand the catalogue the listings, and the pack source hands the packs its work.
 */
object ModrinthSourceKeys : KeyContribution {
    /** An index that has more than is read here, or less, is still read. */
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true; coerceInputValues = true }

    override val id: String = "modrinth.source"
    override val label: String = "Modrinth"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context ->
            val host = context.services
            MrpackInstaller(host.get<TransferEngine>(), json, host.get<RuntimeProvisioner>(), host.get<PackRepository>(), AppFiles.found.folder)
        }
        keys.service(ScopeLevel.App) { context ->
            val http = context.services.get<HttpClientProvider>()
            val client = ModrinthClient(http, context.services.get<TransferEngine>(), caches = ModrinthCaches.from(context.services.get<CacheFactory>()))
            // Single-flight, current for five minutes, keyed by source, page and query.
            // Past that a one-shot search asks again and keeps the old page only when
            // asking fails, since a card carries the pack's latest version and the old
            // page was otherwise what a reader got for the rest of the session. The
            // stream still shows the old page first and the new one after it. In
            // memory on purpose: a listing written to disk would be the first thing
            // shown on the next launch, and a catalogue has moved on by then. An empty
            // result is not stored, so a source briefly unreachable does not leave an
            // empty Browse behind it.
            val searches = context.services.get<CacheFactory>().createInMemory<List<CatalogueCard>>(
                "catalogue-search",
                CacheConfig(
                    ttlMs = 5 * 60_000L,
                    staleTtlMs = Long.MAX_VALUE,
                    staleMode = StaleMode.FallbackOnFailure,
                    maxEntries = 64,
                    shouldStore = { it.isNotEmpty() },
                ),
            )
            val host = context.services
            val mrpack = host.get<MrpackInstaller>()
            val archives = ArchivePackUpdater(
                feed = ModrinthArchiveFeed(client),
                installer = mrpack,
                repository = host.get<PackRepository>(),
                snapshotService = host.get<PackSnapshotService>(),
                journal = host.get<ApplyJournal>(),
                dataDir = AppFiles.found.folder,
                roster = host.get<ModRoster>(),
            )
            ModrinthAnswers(
                ModrinthPacks(CachedPackListing(ModrinthListing(client), ModrinthPackSource.ID, searches), ModrinthPackWork(client, mrpack, archives)),
                ModrinthProjects(client),
            )
        }
    }
}

/**
 * Modrinth's modpacks as a pack source. Browse lists them through Modrinth's project
 * search, as the modpack project type, so its filters, sorts and tags apply to them.
 * It installs, updates and reattaches its packs. It does not repair them, since it
 * publishes no per-file list of a build to measure a pack against.
 */
object ModrinthPackSource : PackSourceContribution {
    /** The id every Modrinth pack record carries. */
    val ID: String = EngineSources.Modrinth.id

    const val LABEL: String = "source.name"

    override val id: String = ID
    override val label: String = LABEL
    override val icon: SourceIcon = SourceIcon.Named("public")
    override val packType: String = ProjectTypes.MODPACK

    override fun open(services: LevelServices): PackListing = services.get<ModrinthAnswers>().packs
}

/** Modrinth's projects: mods, resource packs, shaders and modpacks. */
object ModrinthProjectSource : ProjectSourceContribution {
    override val id: String = ModrinthPackSource.ID
    override val label: String = ModrinthPackSource.LABEL
    override val types: Set<String> = setOf(ProjectTypes.MOD, ProjectTypes.RESOURCE_PACK, ProjectTypes.SHADER, ProjectTypes.MODPACK)

    override fun open(services: LevelServices): ProjectListing = services.get<ModrinthAnswers>().projects
}
