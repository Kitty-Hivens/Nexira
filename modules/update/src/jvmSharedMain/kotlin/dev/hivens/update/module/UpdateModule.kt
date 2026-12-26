package dev.hivens.update.module

import dev.hivens.app.information.api.AppInformation
import dev.hivens.app.information.api.AppInformationApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.Translations
import dev.hivens.i18n.api.Translator
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.notices.api.Notices
import dev.hivens.notices.api.NoticesApi
import dev.hivens.notices.api.NoticesKeys
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LevelContext
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.ScopeLevel
import dev.hivens.services.SettingsStores
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.system.api.HostSystemKeys
import dev.hivens.system.api.SystemApi
import dev.hivens.transfer.SkipIfPresent
import dev.hivens.transfer.Transfer
import dev.hivens.transfer.TransferEngine
import dev.hivens.update.api.LauncherOrigin
import dev.hivens.update.api.LauncherUpdateMode
import dev.hivens.update.api.LauncherUpdateSettings
import dev.hivens.update.api.ReleaseChannel
import dev.hivens.update.api.UpdateApi
import dev.hivens.update.api.UpdateKeys
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateUrgency
import dev.hivens.update.api.UpdateView
import dev.hivens.update.sets.ReleaseKeys
import dev.hivens.update.sets.SetStore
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
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.io.path.readText
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

private val log = LoggerFactory.getLogger("dev.hivens.update.module.UpdateModule")

/**
 * The launcher's own update as the application carries it: compiled in. It finds the newest release the person's channel may take, makes its set beside
 * the running one, answers [UpdateKeys] with every step of that, and keeps what the person chose about it.
 *
 * It asks the host for nothing of its own. The sets are kept in the entry of the data directory it claims
 * ([SetStore.DIR]), files come through the downloader every module is offered, the languages of the notes are the
 * language module's where there is one, and a restart is the host's system action where the host can restart.
 */
object UpdateModule : CompiledModule {
    override val id: String = UpdateApi.ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(UpdateModule::class.java, UpdateApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(UpdateApi.ID to UpdateApi.VERSION)

    // The version that runs is what the application says it is, and an update cannot be weighed without it.
    override val requires: Map<String, ApiVersion> = mapOf(AppInformationApi.ID to AppInformationApi.VERSION)

    // The notes are read in the person's language where the language module is there, and in English where not. A
    // restart is offered where the host can restart, and a set made is still run by the next start where it cannot. An
    // update that did not start is posted where something keeps the notices.
    override val uses: Map<String, ApiVersion> = mapOf(
        I18nApi.ID to I18nApi.VERSION,
        SystemApi.ID to SystemApi.VERSION,
        NoticesApi.ID to NoticesApi.VERSION,
    )

    override val contributions: List<ModuleContribution> = listOf(UpdateKeysContribution)

    private const val NAME = "update.name"
}

/** [UpdateKeys], answered by the one [LauncherUpdate] the app keeps, which starts with the first read of the state. */
object UpdateKeysContribution : KeyContribution {
    override val id: String = "update.keys"
    override val label: String = "Launcher update"

    override fun declare(keys: ModuleKeys) {
        keys.settings(UpdateSettingsDomain, UpdateKeys.Settings, UpdateKeys.UpdateSettings)
        // The launcher's sets, under the name a launcher from before the module wrote them under.
        keys.files(SetStore.DIR)
        keys.service(ScopeLevel.App) { context ->
            val services = context.services
            val settings = services.get<SettingsStores>().of(UpdateSettingsDomain)
            val store = SetStore(services.get<HostFiles>().claimed(SetStore.DIR))
            val running = AppInformation.found.version.removePrefix("v")
            LauncherUpdate(
                store = store,
                transfers = services.get<TransferEngine>(),
                running = running,
                platform = releasePlatform(),
                withoutUpdates = withoutUpdates(running),
                settings = { settings.value.value },
                languages = { services.find<Translations>()?.readingOrder ?: listOf(ENGLISH) },
                strings = { (services.find<Translations>()?.current?.value ?: Translator.KEYS).strings(UpdateApi.ID) },
                scope = context.coroutineScope,
            )
        }
        keys.source(UpdateKeys.State, sample = { UpdateView(running = SAMPLE_VERSION, phase = UpdatePhase.UpToDate) }) { app ->
            val update = app.update()
            app.find(NoticesKeys.Board)?.state?.value?.let(update::postOn)
            flowSource(update.state)
        }
        keys.source(UpdateKeys.Origin, sample = { LauncherOrigin(set = "$SAMPLE_VERSION-88fc1ef7d0ab", installed = "Nexira.AppImage") }) {
            flowSource(MutableStateFlow(launcherOrigin()))
        }
        keys.command(UpdateKeys.Check) { app -> command { app.update().check() } }
        keys.command(UpdateKeys.Fetch) { app -> command { app.update().fetch() } }
        keys.command(UpdateKeys.Restart) { app -> command { app.update().restart { app.restart() } } }
        // One count for the app, so an ask from any window reaches whatever draws the update in each.
        keys.service(ScopeLevel.App) { DetailsAsks() }
        keys.source(UpdateKeys.DetailsAsked, sample = { 0 }) { app -> flowSource(app.services.get<DetailsAsks>().count) }
        keys.command(UpdateKeys.ShowDetails) { app -> command { app.services.get<DetailsAsks>().ask() } }
    }

    private const val SAMPLE_VERSION = "2.5.0"
    private const val ENGLISH = "en"
}

private fun LevelContext.update(): LauncherUpdate = services.get<LauncherUpdate>()

/** Starts the launcher again through the host's system action, where the host can restart. */
private fun LevelContext.restart() {
    val actions = find(HostSystemKeys.Actions)?.state?.value
    if (actions?.restartSupported == true) actions.restart() else log.info("update: the host cannot restart, the set runs from the next start")
}

/**
 * Why a launcher that runs [running] takes no update of its own, or null where it does: it was built from source, it
 * trusts no release key, or the system updates it through the package it was installed from.
 */
internal fun withoutUpdates(running: String): String? = when {
    packagedUpdate != null -> packagedUpdate
    ReleaseChannel.classify(running).isSourceBuild || running.substringBefore('-') == "0.0.0" -> "this launcher was built from source"
    ReleaseKeys.trusted.isEmpty() -> "this launcher trusts no release key"
    else -> null
}

/** Why the system rather than this module updates the launcher, or null where nothing does but this module. */
internal expect val packagedUpdate: String?

/** Which launcher this start runs. */
internal expect fun launcherOrigin(): LauncherOrigin

/** [set] and the path of the [installed] launcher as the start named them, the path cut to its file name. */
internal fun originOf(set: String?, installed: String?): LauncherOrigin = LauncherOrigin(
    set = set?.ifBlank { null },
    installed = installed?.substringAfterLast('/')?.substringAfterLast('\\')?.ifBlank { null },
)

/** The platform a release index names this launcher's build by. */
internal expect fun releasePlatform(): String

/**
 * Reads the body at a URL through [engine], the downloader every module is offered, by way of a file under [scratch]
 * that is gone again once read. It throws where there is nothing to read.
 */
internal fun textOver(engine: TransferEngine, scratch: Path): suspend (String) -> String = { url ->
    val file = Files.createDirectories(scratch).resolve("read-${UUID.randomUUID()}.tmp")
    try {
        engine.fetch(Transfer(url = url, dest = file, skip = SkipIfPresent.Never))
        file.readText()
    } finally {
        Files.deleteIfExists(file)
    }
}

/** How many times the update's details were asked for this run. */
internal class DetailsAsks {
    private val asks = MutableStateFlow(0)
    val count: StateFlow<Int> = asks.asStateFlow()

    fun ask() = asks.update { it + 1 }
}

/**
 * The update while the app runs: an [UpdateRunner] over [store], asking [GitHubReleases] with what the person chose
 * ([settings]), started on [scope] when it is made. Where the person keeps to the project's floor, the small file that
 * publishes it is read every [floorEvery] as well, so a floor raised while the launcher runs is heard long before the
 * next planned check. Where [withoutUpdates] says why not, it asks and fetches nothing.
 */
internal class LauncherUpdate(
    store: SetStore,
    transfers: TransferEngine,
    private val running: String,
    platform: String,
    withoutUpdates: String?,
    private val settings: () -> LauncherUpdateSettings,
    private val languages: () -> List<String>,
    strings: () -> Strings,
    scope: CoroutineScope,
    network: NetworkWatch = ResolvingNetworkWatch(),
    text: suspend (String) -> String = textOver(transfers, store.downloads),
    private val floorEvery: Duration = 5.minutes,
) {
    private val feed = GitHubReleases(text)
    private val notice = GivenUpNotice(running, strings)

    private val runner: UpdateRunner? = if (withoutUpdates != null) {
        null
    } else {
        UpdateRunner(
            store = store,
            engine = transfers,
            trusted = ReleaseKeys.trusted,
            platform = platform,
            running = running,
            locate = { feed.locate(running, platform, policy()) },
            network = network,
            stateFile = store.root.resolve(STATE_FILE),
            fetchWithoutAsking = { settings().mode != LauncherUpdateMode.Ask },
            explain = notice::reason,
            tell = notice::post,
        )
    }

    val state: StateFlow<UpdateView> = runner?.state
        ?: MutableStateFlow(UpdateView(running = running, phase = UpdatePhase.Unavailable(withoutUpdates.orEmpty()))).asStateFlow()

    init {
        runner?.let { update ->
            scope.launch(Dispatchers.IO) { update.run() }
            scope.launch(Dispatchers.IO) { watchFloor(update) }
        }
    }

    /** Posts on [board] what the update has to tell of itself, an update that did not start. */
    fun postOn(board: Notices) {
        notice.postOn(board)
        runner?.tellOfGivenUp()
    }

    fun check() {
        runner?.checkNow()
    }

    fun fetch() {
        notice.withdraw()
        runner?.fetch()
    }

    /** Starts the launcher again on the set that is ready, through [restartLauncher]. Does nothing before one is. */
    fun restart(restartLauncher: () -> Unit) {
        if (state.value.phase == UpdatePhase.Ready) restartLauncher()
    }

    private fun policy(): ReleasePolicy {
        val now = settings()
        return ReleasePolicy(
            prereleases = now.channel.ordinal >= ReleaseChannel.Beta.ordinal,
            nightlies = now.nightlies,
            mandatoryHonoured = now.mandatory,
            languages = languages(),
        )
    }

    private suspend fun watchFloor(update: UpdateRunner) {
        while (true) {
            delay(floorEvery)
            if (!settings().mandatory) continue
            if (state.value.urgency is UpdateUrgency.Mandatory) continue
            // Nothing to hurry for: nothing newer can be had here, and the planned check finds it once it can.
            if (state.value.phase == UpdatePhase.NotBuiltHere) continue
            try {
                if (feed.floorAbove(running)) {
                    log.warn("update: the project's floor is above {}, asking now", running)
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
