package dev.hivens.pack.mods

import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import dev.hivens.scope.flowSource
import dev.hivens.scope.command
import dev.hivens.scope.LevelContext
import dev.hivens.pack.mods.api.PackModsKeys
import dev.hivens.pack.mods.api.FilesRun
import dev.hivens.launch.api.loader.LoaderMods
import dev.hivens.catalogue.api.ProjectSources
import dev.hivens.catalogue.api.ProjectIcons
import dev.hivens.filepicker.api.FilePickerApi
import dev.hivens.activity.api.ActivityApi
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

/**
 * What stands in a pack beside its build: put in from a source, with what it cannot run without. Reads what is there,
 * says what may be done to it, and keeps it up to date. Draws nothing.
 */
object PackModsModule : CompiledModule {
    override val id: String = PackModsApi.ID
    override val name: String = "pack.mods.name"
    override val strings: ModuleStrings = ModuleStrings.resources(PackModsModule::class.java, PackModsApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(PackModsApi.ID to PackModsApi.VERSION)

    // The record of a pack and what its source states of it.
    override val requires: Map<String, ApiVersion> = mapOf(PacksApi.ID to PacksApi.VERSION)

    // The builds it installs, which loaders' builds a pack runs, where the packs' folders are, who is told of a batch of
    // updates, and the files a person picks.
    override val uses: Map<String, ApiVersion> = mapOf(
        CatalogueApi.ID to CatalogueApi.VERSION,
        LaunchApi.ID to LaunchApi.VERSION,
        AppFilesApi.ID to AppFilesApi.VERSION,
        ActivityApi.ID to ActivityApi.VERSION,
        FilePickerApi.ID to FilePickerApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(PackModsKeysContribution, FilesActivity)
}

internal object PackModsKeysContribution : KeyContribution {
    override val id: String = "pack.mods.keys"
    override val label: String = "Pack mods"

    override fun declare(keys: ModuleKeys) {
        keys.service<OptionalChoices>(ScopeLevel.App) { context ->
            val services = context.services
            OptionalWriter(services.get<PackRepository>(), PackWorks { origin -> services.find<PackWorks>()?.work(origin) }, AppFiles.found.folder, context.coroutineScope)
        }
        keys.service(ScopeLevel.App) { context ->
            val services = context.services
            InstanceContentUpdater(services.get<TransferEngine>(), InstanceContentManager(), context.coroutineScope, services.get<InstanceWorkRegistry>())
        }
        keys.service(ScopeLevel.App) { context ->
            val services = context.services
            val tools = PackFilesTools(
                dataDir = AppFiles.found.folder,
                scanner = services.get<InstanceContentScanner>(),
                manager = InstanceContentManager(),
                updater = services.get<InstanceContentUpdater>(),
                optional = services.get<OptionalChoices>(),
                running = services.get<RunningPackSource>(),
                workOf = { pack -> services.find<PackWorks>()?.work(pack.packRef.origin) },
                icons = { services.find<ProjectIcons>() },
                projectsOf = { kind -> services.find<ProjectSources>()?.searching(kind.toProjectKind().projectType)?.listing },
                modsOf = services::modsOf,
            )
            PackFilesBook(services.get<PackRepository>(), tools, context.coroutineScope)
        }
        keys.source(PackModsKeys.Packs, sample = { emptyMap() }) { app -> flowSource(app.services.get<PackFilesBook>().views) }
        keys.source(PackModsKeys.Runs, sample = { emptyMap() }) { app ->
            val runs = app.services.get<InstanceContentUpdater>().runs
            flowSource(runs.map { all -> all.mapValues { it.value.toView() } }.stateIn(app.coroutineScope, SharingStarted.Eagerly, emptyMap()))
        }
        keys.source(FilesActivity.key, sample = { emptyList() }) { app ->
            val runs = app.services.get<InstanceContentUpdater>().runs
            flowSource(runs.map { all -> all.map { (id, run) -> reportOf(id, run) } }.stateIn(app.coroutineScope, SharingStarted.Eagerly, emptyList()))
        }
        keys.command(PackModsKeys.Show) { app -> command { app.pack(it.packId)?.show(it.viewer) } }
        keys.command(PackModsKeys.Hide) { app -> command { app.pack(it.packId)?.hide(it.viewer) } }
        keys.command(PackModsKeys.Switch) { app -> command { app.pack(it.packId)?.switch(it.files, it.on) } }
        keys.command(PackModsKeys.Delete) { app -> command { app.pack(it.packId)?.delete(it.files) } }
        keys.command(PackModsKeys.Add) { app -> command { app.pack(it.packId)?.add(it.kind, it.files) } }
        keys.command(PackModsKeys.Check) { app -> command { app.pack(it)?.check(force = true) } }
        keys.command(PackModsKeys.Update) { app -> command { app.pack(it.packId)?.update(it.files) } }
        keys.command(PackModsKeys.Swap) { app -> command { app.pack(it.packId)?.swap(it.file, it.build) } }
        keys.command(PackModsKeys.ShowBuilds) { app -> command { app.pack(it.packId)?.showBuilds(it.file) } }
        keys.command(PackModsKeys.HideBuilds) { app -> command { app.pack(it)?.hideBuilds() } }
        keys.command(PackModsKeys.FindPage) { app -> command { app.pack(it.packId)?.findPage(it.file) } }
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

private fun LevelContext.pack(id: String): PackFilesModel? = services.get<PackFilesBook>().of(id)

private fun InstanceContentUpdater.Run.toView() = FilesRun(total, done, current, failed, finished)

/** Whether the source [origin] holds the mods of its packs to their build, as the source states it now. */
private fun LevelServices.keepsMods(origin: PackOrigin): Boolean = find<PackWorks>()?.work(origin)?.keepsModsToTheBuild == true

/** What [loader] makes of mods on [mcVersion]. With no launch in the build it runs the builds made for it. */
private fun LevelServices.modsOf(loader: String?, mcVersion: String): LoaderMods =
    find<RuntimeChoices>()?.mods(loader, mcVersion) ?: LoaderMods(builds = listOfNotNull(loader?.takeIf { it.isNotBlank() }?.lowercase()))

private fun LevelServices.buildsFor(loader: String, mcVersion: String): List<String> = modsOf(loader, mcVersion).builds
