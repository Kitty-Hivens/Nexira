package dev.hivens.packs

import dev.hivens.catalogue.api.PackSources
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.Translations
import dev.hivens.i18n.api.Translator
import dev.hivens.launch.InstanceWorkRegistry
import dev.hivens.launch.LaunchStates
import dev.hivens.launch.LauncherController
import dev.hivens.launch.RunningPackSource
import dev.hivens.launch.runtime.loader.LoaderShelf
import dev.hivens.launcher.imports.LocalPackCreator
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.pack.apply.ApplyJournal
import dev.hivens.pack.apply.PackSnapshotService
import dev.hivens.pack.apply.SnapshotRollback
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PackUpdater
import dev.hivens.packs.api.PackWorks
import dev.hivens.packs.api.PacksApi
import dev.hivens.packs.instance.InstanceSizeService
import dev.hivens.packs.instance.PackInstanceService
import dev.hivens.packs.launches.LaunchNotices
import dev.hivens.packs.launches.PackLaunches
import dev.hivens.packs.notices.LookedAt
import dev.hivens.packs.notices.PackNotices
import dev.hivens.packs.sources.FilePackArtMemory
import dev.hivens.packs.sources.PackArtResolver
import dev.hivens.packs.sources.RoutingPackUpdater
import dev.hivens.packs.sources.SourceWorks
import dev.hivens.packs.update.ApplyRecovery
import dev.hivens.packs.update.PackAutoUpdateService
import dev.hivens.packs.update.PackSettingsDomain
import dev.hivens.packs.update.PackStartup
import dev.hivens.packs.update.PackUpdateStatusHub
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.service
import dev.hivens.services.LevelServices
import dev.hivens.services.ScopeLevel
import dev.hivens.services.SettingsStores
import dev.hivens.services.find
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.TakenContributions
import dev.hivens.services.get
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import dev.hivens.transfer.KeptDownloads
import dev.hivens.filepicker.api.PickedCopies
import java.nio.file.Path
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("PackServices")

private val LevelServices.dataDir: Path get() = get<PlatformPaths>().dataDir

/**
 * The module's own strings as they are read now. The keys themselves where no localization module is brought in or it
 * could not be made, so a notice is posted either way.
 */
private fun LevelServices.packStrings(): Strings = words(PacksApi.ID)

/** The strings of the module [namespace] as they are read now, its keys where none can be had. */
private fun LevelServices.words(namespace: String): Strings {
    val translations = try {
        find<Translations>()
    } catch (e: Exception) {
        log.warn("The localized strings could not be had, so the notices show their keys", e)
        null
    }
    return (translations?.current?.value ?: Translator.KEYS).strings(namespace)
}

/** How the loader [id] writes its name, in the words of the module that brought it, or the id where nothing did. */
private fun LevelServices.loaderName(id: String): String =
    find<LoaderShelf>()?.all()?.firstOrNull { it.loader == id }?.let { words(it.brought).text(it.label) } ?: id

/**
 * What the packs are kept, installed, updated and taken apart with, one each for the app. Another module reads two of
 * them: [PackUpdater], as a page that lists the builds of a pack does, and [PackWorks].
 */
internal fun declareServices(keys: ModuleKeys) {
    keys.service(ScopeLevel.App) { context -> SourceWorks.listedBy { context.services.find<PackSources>() } }
    keys.service<PackWorks>(ScopeLevel.App) { context -> context.services.get<SourceWorks>() }
    keys.service(ScopeLevel.App) { context ->
        val dataDir = context.services.dataDir
        PackArtResolver(
            sources = context.services.get<SourceWorks>(),
            memory = FilePackArtMemory(dataDir.resolve("cache").resolve("pack-art.json"), Json { ignoreUnknownKeys = true }),
            folderOf = { it.folderIn(dataDir) },
        )
    }
    keys.service(ScopeLevel.App) { context ->
        PackCovers(context.services.get<PackRepository>().observe(), context.services.get<PackArtResolver>(), context.coroutineScope)
    }
    keys.service(ScopeLevel.App) { context -> InstanceSizeService(context.services.dataDir, context.coroutineScope) }

    keys.service(ScopeLevel.App) { context ->
        PackInstallService(
            runInstall = PackInstallCoordinator(context.services.get<SourceWorks>())::install,
            scope = context.coroutineScope,
            kept = context.services.find<KeptDownloads>(),
        )
    }
    keys.service(ScopeLevel.App) { context ->
        PackOperationService(context.coroutineScope, context.services.get<InstanceSizeService>(), context.services.get<InstanceWorkRegistry>())
    }
    keys.service(ScopeLevel.App) { context ->
        val services = context.services
        PackInstanceService(
            repository = services.get<PackRepository>(),
            dataDir = services.dataDir,
            running = services.get<RunningPackSource>(),
            work = services.get<InstanceWorkRegistry>(),
            snapshots = services.get<PackSnapshotService>(),
            journal = services.get<ApplyJournal>(),
            sizes = services.get<InstanceSizeService>(),
            knownArt = services.get<PackArtResolver>()::published,
            sources = services.get<SourceWorks>(),
        )
    }

    keys.service<PackUpdater>(ScopeLevel.App) { context ->
        val services = context.services
        RoutingPackUpdater(
            sources = services.get<SourceWorks>(),
            snapshots = SnapshotRollback(services.get<PackSnapshotService>(), services.get<PackRepository>(), services.get<ApplyJournal>(), services.dataDir),
        )
    }
    keys.service(ScopeLevel.App) { context ->
        val services = context.services
        val settings = services.get<SettingsStores>().of(PackSettingsDomain)
        val running = services.get<RunningPackSource>()
        PackAutoUpdateService(
            repository = services.get<PackRepository>(),
            updater = services.get<PackUpdater>(),
            settings = { settings.value.value },
            work = services.get<InstanceWorkRegistry>(),
            runningPackId = { running.runningPackInstanceId.value },
        )
    }
    keys.service<PackUpdateStatusHub>(ScopeLevel.App) { context -> context.services.get<PackAutoUpdateService>() }
    keys.service(ScopeLevel.App) { context ->
        val services = context.services
        val recovery = ApplyRecovery(
            snapshotService = services.get<PackSnapshotService>(),
            repository = services.get<PackRepository>(),
            journal = services.get<ApplyJournal>(),
            dataDir = services.dataDir,
            work = services.get<InstanceWorkRegistry>(),
        )
        PackStartup(
            recoverInterrupted = { val _ = recovery.recoverInterrupted() },
            autoUpdatePacks = services.get<PackAutoUpdateService>()::runOnce,
        ).also { it.start(context.coroutineScope) }
    }

    keys.service(ScopeLevel.App) { context ->
        val services = context.services
        val art = services.get<PackArtResolver>()
        LaunchNotices(
            iconOf = { pack -> art.published(pack)?.iconUrl },
            strings = { services.packStrings() },
            loaderName = services::loaderName,
        )
    }
    keys.service(ScopeLevel.App) { context ->
        val services = context.services
        // Read as a launch is followed: where the launches stand is asked for with no launch under way too.
        val controller by lazy { services.get<LauncherController>() }
        PackLaunches(
            states = services.get<LaunchStates>().states,
            events = flow { emitAll(controller.events) },
            notices = services.get<LaunchNotices>(),
            scope = context.coroutineScope,
        ).also { launches ->
            // A game that was up before anything here was asked to start one, left running by an earlier launcher.
            val playing = services.find<RunningPackSource>()?.runningPackInstanceId?.value ?: return@also
            services.get<PackRepository>().observe().value.firstOrNull { it.id == playing }?.let(launches::follow)
        }
    }

    keys.service<PackActions>(ScopeLevel.App) { context ->
        val services = context.services
        LauncherPackActions(
            controller = services.get<LauncherController>(),
            installService = services.get<PackInstallService>(),
            operations = services.get<PackOperationService>(),
            updater = services.get<PackUpdater>(),
            hub = services.get<PackUpdateStatusHub>(),
            instances = services.get<PackInstanceService>(),
            packs = services.get<PackRepository>(),
            sources = services.get<SourceWorks>(),
            creator = services.get<LocalPackCreator>(),
            imports = PackArchives(services.taken),
            launched = services.get<PackLaunches>()::follow,
            copies = PickedCopies.scratch(services.dataDir),
        )
    }
    keys.service(ScopeLevel.App) { context ->
        val instances = context.services.get<PackInstanceService>()
        val packs = context.services.get<PackRepository>()
        ReattachPreviews(
            // The record as it is when measured, not as it was asked about: a
            // preview measured again after work on the pack reads what that work left.
            measure = { pack -> instances.previewReattach(packs.get(pack.id) ?: pack) },
            operations = context.services.get<PackOperationService>().operations,
            scope = context.coroutineScope,
            discard = instances::discardReattachPreview,
        )
    }
    keys.service(ScopeLevel.App) { _ -> LookedAt() }
    keys.service(ScopeLevel.App) { context ->
        val services = context.services
        val art = services.get<PackArtResolver>()
        PackNotices(
            installs = services.get<PackInstallService>().installs,
            updates = services.get<PackUpdateStatusHub>().statuses,
            lookedAt = services.get<LookedAt>().packs,
            packs = services.get<PackRepository>(),
            iconOf = { pack -> art.published(pack)?.iconUrl },
            strings = { services.packStrings() },
            loaderName = services::loaderName,
            scope = context.coroutineScope,
        )
    }
    keys.service(ScopeLevel.App) { context ->
        PackOutcomes(context.services.get<PackOperationService>().operations, context.coroutineScope)
    }
}

/** What the modules contribute to this one, as they come and go. Nothing in a build that hands no contributions out. */
internal val LevelServices.taken: StateFlow<List<TakenContribution<ModuleContribution>>>
    get() = find<TakenContributions>()?.all ?: MutableStateFlow(emptyList())
