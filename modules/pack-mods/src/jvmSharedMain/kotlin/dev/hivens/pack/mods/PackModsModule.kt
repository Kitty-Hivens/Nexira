package dev.hivens.pack.mods

import dev.hivens.pack.mods.api.OptionalChoices
import dev.hivens.app.files.api.AppFiles
import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.packs.api.InstanceWorkRegistry
import dev.hivens.packs.api.RunningPackSource
import dev.hivens.launch.api.LaunchApi
import dev.hivens.launch.api.RuntimeChoices
import dev.hivens.launcher.cache.FileHashes
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.pack.content.InstanceContentManager
import dev.hivens.pack.mods.api.PackInstalls
import dev.hivens.pack.mods.api.PackModsApi
import dev.hivens.pack.scan.InstanceContentScanner
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PackWorks
import dev.hivens.packs.api.PacksApi
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.service
import dev.hivens.services.LevelServices
import dev.hivens.services.ScopeLevel
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.transfer.TransferEngine

/** What stands in a pack beside its build: put in from a source, with what it cannot run without. Draws nothing. */
object PackModsModule : CompiledModule {
    override val id: String = PackModsApi.ID
    override val name: String = "pack.mods.name"
    override val strings: ModuleStrings = ModuleStrings.resources(PackModsModule::class.java, PackModsApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(PackModsApi.ID to PackModsApi.VERSION)

    // The record of a pack and what its source states of it.
    override val requires: Map<String, ApiVersion> = mapOf(PacksApi.ID to PacksApi.VERSION)

    // The builds it installs, which loaders' builds a pack runs, and where the packs' folders are.
    override val uses: Map<String, ApiVersion> = mapOf(
        CatalogueApi.ID to CatalogueApi.VERSION,
        LaunchApi.ID to LaunchApi.VERSION,
        AppFilesApi.ID to AppFilesApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(PackModsKeys)
}

internal object PackModsKeys : KeyContribution {
    override val id: String = "pack.mods.keys"
    override val label: String = "Pack mods"

    override fun declare(keys: ModuleKeys) {
        keys.service<OptionalChoices>(ScopeLevel.App) { context ->
            val services = context.services
            OptionalWriter(services.get<PackRepository>(), PackWorks { origin -> services.find<PackWorks>()?.work(origin) }, AppFiles.found.folder, context.coroutineScope)
        }
        keys.service<PackInstalls>(ScopeLevel.App) { context ->
            val services = context.services
            val packs = services.get<PackRepository>()
            val index = InstalledIndex(services.get<InstanceContentScanner>(), services.get<FileHashes>()::sha1)
            val folder = AppFiles.found.folder
            val core = ContentInstaller(
                transfers = services.get<TransferEngine>(),
                index = index,
                manager = InstanceContentManager(),
                work = services.get<InstanceWorkRegistry>(),
                running = services.get<RunningPackSource>(),
            )
            ProjectInstaller(
                packs = packs,
                installer = ModInstaller(core, index, packs, folder, services::keepsMods, services::buildsFor),
                targets = InstallTargets(index, packs, folder, services::keepsMods, services::buildsFor),
                dataDir = folder,
                keepsMods = services::keepsMods,
                buildsFor = services::buildsFor,
            )
        }
    }
}

/** Whether the source [origin] holds the mods of its packs to their build, as the source states it now. */
private fun LevelServices.keepsMods(origin: PackOrigin): Boolean = find<PackWorks>()?.work(origin)?.keepsModsToTheBuild == true

/** The loaders whose builds of a mod [loader] runs on [mcVersion]. With no launch in the build it runs its own. */
private fun LevelServices.buildsFor(loader: String, mcVersion: String): List<String> =
    find<RuntimeChoices>()?.mods(loader, mcVersion)?.builds ?: listOf(loader).filter { it.isNotBlank() }
