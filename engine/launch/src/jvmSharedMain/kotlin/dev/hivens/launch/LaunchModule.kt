package dev.hivens.launch

import dev.hivens.accounts.provider.api.AccountProviderApi
import dev.hivens.accounts.sessions.api.AccountSessionsApi
import dev.hivens.app.information.api.AppInformationApi
import dev.hivens.launch.api.CurrentLaunch
import dev.hivens.launch.api.LaunchApi
import dev.hivens.launch.api.LaunchKeys
import dev.hivens.launch.api.LaunchView
import dev.hivens.launch.api.RuntimeChoices
import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.launch.api.loader.LoaderContribution
import dev.hivens.launch.api.loader.LoaderMods
import dev.hivens.launch.api.loader.LoaderVersionOption
import dev.hivens.launch.api.loader.ScreenSwitch
import dev.hivens.launch.runtime.RuntimeProvisioner
import dev.hivens.launch.runtime.loader.LoaderSetups
import dev.hivens.launch.runtime.loader.LoaderShelf
import dev.hivens.packs.api.PacksApi
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.api.TakenContributions
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.ScopeLevel
import dev.hivens.services.SettingsStores
import dev.hivens.services.find
import dev.hivens.services.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.nio.file.Path

/**
 * Starting a game, as the application carries it: compiled in.
 *
 * It publishes where the launch stands, and what a game is launched with where its pack sets nothing, which is its
 * settings domain. What to launch is a pack, so the pack commands ask for it and this module answers for the launch
 * itself. The machinery behind it is the controller, which the host offers.
 *
 * It takes the mod loaders: a loader is a [LoaderContribution] and the launch is what resolves a runtime, so
 * every loader a module brings in is on its shelf. It brings none itself, and knows no loader's name: each is its
 * own module. A build that carries no launch carries no loader either, which is right, since nothing could
 * start a game with one.
 */
object LaunchModule : CompiledModule {
    override val id: String = LaunchApi.ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(LaunchModule::class.java, LaunchApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(LaunchApi.ID to LaunchApi.VERSION)

    // The record a launch is handed, which the packs API publishes: a pack's runtime settings, its manifest
    // snapshot and the files it laid down. Used and not required: nothing here brings the packs in, and a
    // launcher with no packs module has nothing asking it to start anything.
    override val uses: Map<String, ApiVersion> = mapOf(
        PacksApi.ID to PacksApi.VERSION,
        // Who a game is played as, asked of the accounts, and the session it runs as with what its provider wants.
        AccountSessionsApi.ID to AccountSessionsApi.VERSION,
        AccountProviderApi.ID to AccountProviderApi.VERSION,
    )

    // The launcher's own name and version, which the game is told it was started by.
    override val requires: Map<String, ApiVersion> = mapOf(AppInformationApi.ID to AppInformationApi.VERSION)

    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(LoaderContribution::class.java)

    override val contributions: List<ModuleContribution> = listOf(LaunchKeysContribution)

    private const val NAME = "launch.name"
}

/**
 * Where the launch stands, as the key reads it.
 *
 * One member over the controller rather than the controller itself: what the key needs is the state, and a seam this
 * narrow is one a test can answer without building a launch. The application wires it from the controller and offers
 * it, the way it offers the rest of what a module reads.
 */
interface LaunchStates {
    val states: StateFlow<LaunchState>
}

/**
 * [LaunchKeys], answered over the one launch the launcher runs at a time, and the shelf of mod loaders the
 * modules brought in, which is a service of the launch's own: a module that does not depend on the launch API
 * has none, and the launcher reaches it to resolve the runtime of a pack it is starting.
 */
object LaunchKeysContribution : KeyContribution {
    override val id: String = "launch.keys"
    override val label: String = "Launch"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context ->
            // A host that hands over no contributions has no loaders, and nothing but vanilla can be started.
            val contributions = context.services.find<TakenContributions>()
            LoaderShelf(
                taken = contributions?.all ?: MutableStateFlow(emptyList()),
                setupFor = context.services.get<LoaderSetups>()::forLoader,
                compiledIn = contributions?.compiledIn.orEmpty(),
            )
        }
        keys.service(ScopeLevel.App) { context -> ProvisionedChoices(context.services.get<RuntimeProvisioner>(), context.services.get<LaunchDefaultsNow>()) as RuntimeChoices }
        keys.settings(LaunchSettingsDomain, LaunchKeys.Defaults, LaunchKeys.UpdateDefaults)
        keys.service(ScopeLevel.App) { context -> LaunchDefaultsNow(context.services.get<SettingsStores>().of(LaunchSettingsDomain)) }
        keys.source(LaunchKeys.Loaders, sample = { emptyList() }) { app ->
            flowSource(app.services.get<LoaderShelf>().watched(app.coroutineScope))
        }
        keys.service<CurrentLaunch>(ScopeLevel.App) { context ->
            val state = context.services.get<LaunchStates>().states
            val now = state.map { it.toView() }.stateIn(context.coroutineScope, SharingStarted.Eagerly, state.value.toView())
            object : CurrentLaunch {
                override val view: StateFlow<LaunchView> = now
                override val offline: Boolean get() = context.services.get<LaunchDefaultsNow>()().offline
            }
        }
        keys.source(LaunchKeys.Launch, sample = { LaunchView.Idle }) { app -> flowSource(app.services.get<CurrentLaunch>().view) }
    }
}

/** What [provisioner] can prepare. */
private class ProvisionedChoices(private val provisioner: RuntimeProvisioner, private val defaults: LaunchDefaultsNow) : RuntimeChoices {
    private val profiles = ProfilerProfileStore(Json { ignoreUnknownKeys = true })

    override suspend fun automaticHeapMb(instanceDir: Path): Int =
        withContext(Dispatchers.IO) { profiles.automaticHeapMb(instanceDir, defaults().memoryFollowsSessions) }

    override suspend fun gameVersions(): List<String> = withContext(Dispatchers.IO) { provisioner.availableMinecraftVersions() }

    override fun loaders(gameVersion: String): List<LoaderChoice> = provisioner.availableLoaders(gameVersion)

    override fun mods(loader: String?, gameVersion: String): LoaderMods = provisioner.loaders.modsFor(loader, gameVersion)

    override fun loadingScreen(loader: String?, gameVersion: String): ScreenSwitch? = provisioner.loaders.loadingScreenFor(loader, gameVersion)

    override suspend fun javaMajor(gameVersion: String, loader: String?, loaderVersion: String, declared: Int?): Int =
        provisioner.knownJavaMajor(gameVersion, loader, loaderVersion, declared)

    override suspend fun loaderVersions(loader: String, gameVersion: String): List<LoaderVersionOption> =
        withContext(Dispatchers.IO) { provisioner.availableLoaderVersions(loader, gameVersion) }
}

/**
 * The launcher's one launch as a widget reads it. The running game's handle stays here: a handle is a process, and
 * what crosses into a widget is plain data.
 */
fun LaunchState.toView(): LaunchView = when (this) {
    LaunchState.Idle -> LaunchView.Idle
    is LaunchState.Prepare -> LaunchView.Preparing(stage.name.lowercase(), progress)
    is LaunchState.Downloading -> LaunchView.Downloading(currentFileIdx, totalFiles, downloadedBytes, totalBytes, speedBytesPerSec)
    is LaunchState.GameRunning -> LaunchView.Running
    is LaunchState.Stopping -> LaunchView.Stopping
    is LaunchState.Error -> reason.toFailed()
}

/**
 * Why a launch failed, in a word a widget can choose its own text by. The detail is what goes with it, an exit code
 * or a message, where there is one.
 */
private fun LaunchError.toFailed(): LaunchView.Failed = when (this) {
    is LaunchError.ExitCode -> LaunchView.Failed("exit-code", code.toString())
    is LaunchError.Internal -> LaunchView.Failed("internal", message)
    is LaunchError.MissingAuthProvider -> LaunchView.Failed("missing-auth-provider", providerKey)
    is LaunchError.NoSuchProvider -> LaunchView.Failed("no-such-provider", provider.orEmpty())
    is LaunchError.InstanceBusy -> LaunchView.Failed("busy", work.name.kebab())
    LaunchError.ContentChangedDuringLaunch -> LaunchView.Failed("content-changed")
    LaunchError.OfflineNoClient -> LaunchView.Failed("offline-no-client")
    is LaunchError.NoNatives -> LaunchView.Failed("no-natives")
    LaunchError.NoWindow -> LaunchView.Failed("no-window")
}

/** `LoaderBump` as `loader-bump`: an enum's name the way an API spells a word. */
private fun String.kebab(): String =
    fold(StringBuilder()) { out, c ->
        if (c.isUpperCase() && out.isNotEmpty()) out.append('-')
        out.append(c.lowercaseChar())
    }.toString()
