package dev.hivens.source.modrinth

import dev.hivens.packs.api.PacksApi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.catalogue.api.CatalogueCard
import dev.hivens.catalogue.api.PackListing
import dev.hivens.catalogue.api.PackSourceContribution
import dev.hivens.catalogue.api.ProjectSearchContribution
import dev.hivens.catalogue.api.ProjectSearcher
import dev.hivens.catalogue.api.ProjectTypes
import dev.hivens.catalogue.api.SourceIcon
import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.cache.CacheConfig
import dev.hivens.cache.StaleMode
import dev.hivens.launcher.cache.CacheFactory
import dev.hivens.launcher.modrinth.ModrinthClient
import dev.hivens.launcher.mrpack.MrpackInstaller
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.launcher.smrt.ModStraySweep
import dev.hivens.launcher.sources.EngineSources
import dev.hivens.launcher.sources.SourcePackWork
import dev.hivens.launcher.update.ApplyJournal
import dev.hivens.launcher.update.ArchivePackUpdater
import dev.hivens.launcher.update.PackSnapshotService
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
 * Modrinth as a source of the catalogue, as the application carries it: compiled in,
 * and brought in by a document that names [ID] like any jar would be. It brings two
 * sources, its modpacks and its project search, the second also listing the first.
 */
object ModrinthSourceModule : CompiledModule {
    const val ID: String = "nexira.source.modrinth"

    override val id: String = ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(ModrinthSourceModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(CatalogueApi.ID to CatalogueApi.VERSION)

    // The record every operation on one of its packs takes, which the packs API publishes.
    override val uses: Map<String, ApiVersion> = mapOf(PacksApi.ID to PacksApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(ModrinthSourceKeys, ModrinthPackSource, ModrinthProjectSource)

    private const val NAME = "modrinth.name"
}

/**
 * The pack listing, through a search cache for the app, which is also what Modrinth does
 * to the packs it installs, and the project search, all read through the engine's client.
 */
private class ModrinthAnswers(val packs: ModrinthPacks, val projects: ProjectSearcher)

/** Modrinth's pack listing, answering as well for what Modrinth does to its packs. */
private class ModrinthPacks(listing: PackListing, work: SourcePackWork) : PackListing by listing, SourcePackWork by work

/**
 * Makes what answers for Modrinth, once for the app, over the engine's Modrinth client,
 * its archive installer and the update machinery, which the host offers every module alike. The two
 * sources hand the catalogue that, and the pack source hands the engine its work.
 */
object ModrinthSourceKeys : KeyContribution {
    override val id: String = "modrinth.source"
    override val label: String = "Modrinth"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context ->
            val client = context.services.get<ModrinthClient>()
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
                repository = host.get<IPackRepository>(),
                snapshotService = host.get<PackSnapshotService>(),
                journal = host.get<ApplyJournal>(),
                dataDir = host.get<PlatformPaths>().dataDir,
                sweep = host.get<ModStraySweep>(),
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

/** Modrinth's project search: mods, resource packs, shaders and modpacks. */
object ModrinthProjectSource : ProjectSearchContribution {
    override val id: String = ModrinthPackSource.ID
    override val label: String = ModrinthPackSource.LABEL
    override val types: Set<String> = setOf(ProjectTypes.MOD, ProjectTypes.RESOURCE_PACK, ProjectTypes.SHADER, ProjectTypes.MODPACK)

    override fun open(services: LevelServices): ProjectSearcher = services.get<ModrinthAnswers>().projects
}
