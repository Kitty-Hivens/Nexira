package dev.hivens.update.module

import dev.hivens.http.HttpClientProvider
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.api.interfaces.ReadingLanguage
import dev.hivens.core.data.LauncherUpdateMode
import dev.hivens.core.data.ReleaseChannel
import dev.hivens.transfer.TransferEngine
import dev.hivens.core.update.release.ReleaseKeys
import dev.hivens.core.update.release.SetStore
import dev.hivens.services.get
import dev.hivens.module.api.HostGates
import dev.hivens.update.api.UpdateApi
import dev.hivens.update.api.UpdateKeys
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateUrgency
import dev.hivens.update.api.UpdateView
import dev.hivens.module.api.CompiledModule
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LevelContext
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

private val log = LoggerFactory.getLogger("dev.hivens.update.module.UpdateModule")

/**
 * What the host hands the launcher's own update: the version that runs and the
 * platform it was built for, where the sets are kept, how files come and whether there is a network, and how the
 * launcher starts again. Where [withoutUpdates] says why not, the update asks and fetches nothing.
 */
interface UpdateHost {
    /** Why this launcher takes no update of its own, or null where it does. */
    val withoutUpdates: String?

    /** The version that runs, plain semver with an optional pre-release part. */
    val running: String

    /** The platform the launcher runs on, as a release index names it. */
    val platform: String

    val store: SetStore
    val transfers: TransferEngine
    val http: HttpClientProvider
    val network: NetworkWatch

    /** Starts the launcher again, through the installed launcher where there is one, so the next start runs the newest set. */
    fun restart()
}

/**
 * The launcher's own update as the application carries it: compiled in, and brought in by a document that names
 * [UpdateApi.ID] like any jar would be. It finds the newest release the person's channel may take, makes its set beside
 * the running one, and answers [UpdateKeys] with every step of that.
 */
object UpdateModule : CompiledModule {
    override val id: String = UpdateApi.ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(UpdateModule::class.java, UpdateApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(UpdateApi.ID to UpdateApi.VERSION)

    // What the launcher's own update needs of the host, which can restart the application and write into its install.
    override val requires: Map<String, ApiVersion> = mapOf(HostGates.UPDATE to ApiVersion(1, 0))

    // The API's own object lives in its artifact's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(UpdateApi.ID to setOf(UpdateApi::class.java.name.substringBeforeLast('.')))
    override val contributions: List<ModuleContribution> = listOf(UpdateKeysContribution)

    private const val NAME = "update.name"
}

/** [UpdateKeys], answered by the one [LauncherUpdate] the app keeps, which starts with the first read of the state. */
object UpdateKeysContribution : KeyContribution {
    override val id: String = "update.keys"
    override val label: String = "Launcher update"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context ->
            val services = context.services
            LauncherUpdate(services.get<UpdateHost>(), services.get<ISettingsService>(), services.get<ReadingLanguage>(), context.coroutineScope)
        }
        keys.source(UpdateKeys.State, sample = { UpdateView(running = SAMPLE_VERSION, phase = UpdatePhase.UpToDate) }) { app ->
            flowSource(app.update().state)
        }
        keys.command(UpdateKeys.Check) { app -> command { app.update().check() } }
        keys.command(UpdateKeys.Fetch) { app -> command { app.update().fetch() } }
        keys.command(UpdateKeys.Restart) { app -> command { app.update().restart() } }
        // One count for the app, so an ask from any window reaches whatever draws the update in each.
        keys.service(ScopeLevel.App) { DetailsAsks() }
        keys.source(UpdateKeys.DetailsAsked, sample = { 0 }) { app -> flowSource(app.services.get<DetailsAsks>().count) }
        keys.command(UpdateKeys.ShowDetails) { app -> command { app.services.get<DetailsAsks>().ask() } }
    }

    private const val SAMPLE_VERSION = "2.5.0"
}

private fun LevelContext.update(): LauncherUpdate = services.get<LauncherUpdate>()

/** How many times the update's details were asked for this run. */
internal class DetailsAsks {
    private val asks = MutableStateFlow(0)
    val count: StateFlow<Int> = asks.asStateFlow()

    fun ask() = asks.update { it + 1 }
}

/**
 * The update while the app runs: an [UpdateRunner] over the host's sets, asking [GitHubReleases] with what the person
 * chose in the settings, started on [scope] when it is made. Where the person keeps to the project's floor, the small
 * file that publishes it is read every [floorEvery] as well, so a floor raised while the launcher runs is heard long
 * before the next planned check.
 */
internal class LauncherUpdate(
    private val host: UpdateHost,
    private val settings: ISettingsService,
    private val languages: ReadingLanguage,
    scope: CoroutineScope,
    private val floorEvery: Duration = 5.minutes,
) {
    private val feed = GitHubReleases(host.http)

    private val runner: UpdateRunner? = if (host.withoutUpdates != null) {
        null
    } else {
        UpdateRunner(
            store = host.store,
            engine = host.transfers,
            trusted = ReleaseKeys.trusted,
            platform = host.platform,
            running = host.running,
            locate = { feed.locate(host.running, host.platform, policy()) },
            network = host.network,
            stateFile = host.store.root.resolve(STATE_FILE),
            fetchWithoutAsking = { settings.getSettings().launcherUpdates != LauncherUpdateMode.Ask },
        )
    }

    val state: StateFlow<UpdateView> = runner?.state
        ?: MutableStateFlow(UpdateView(running = host.running, phase = UpdatePhase.Unavailable(host.withoutUpdates.orEmpty()))).asStateFlow()

    init {
        runner?.let { update ->
            scope.launch(Dispatchers.IO) { update.run() }
            scope.launch(Dispatchers.IO) { watchFloor(update) }
        }
    }

    fun check() {
        runner?.checkNow()
    }

    fun fetch() {
        runner?.fetch()
    }

    /** Starts the launcher again on the set that is ready. Does nothing before one is. */
    fun restart() {
        if (state.value.phase == UpdatePhase.Ready) host.restart()
    }

    private fun policy(): ReleasePolicy {
        val now = settings.getSettings()
        return ReleasePolicy(
            prereleases = now.updateChannel.ordinal >= ReleaseChannel.Beta.ordinal,
            nightlies = now.nightlyChannel,
            mandatoryHonoured = now.mandatoryUpdatesEnabled,
            languages = languages.tags(),
        )
    }

    private suspend fun watchFloor(update: UpdateRunner) {
        while (true) {
            delay(floorEvery)
            if (!settings.getSettings().mandatoryUpdatesEnabled) continue
            if (state.value.urgency is UpdateUrgency.Mandatory) continue
            try {
                if (feed.floorAbove(host.running)) {
                    log.warn("update: the project's floor is above {}, asking now", host.running)
                    update.checkNow()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.debug("update: the floor could not be read", e)
            }
        }
    }

    private companion object {
        const val STATE_FILE = "update-state.json"
    }
}
