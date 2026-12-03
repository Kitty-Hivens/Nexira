package dev.hivens.console

import dev.hivens.console.api.ConsoleApi
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.console.api.ConsoleSettings
import dev.hivens.console.api.GameConsole
import dev.hivens.core.api.HostApis
import dev.hivens.core.launch.LaunchState
import dev.hivens.i18n.api.I18nApi
import dev.hivens.i18n.api.I18nKeys
import dev.hivens.i18n.api.Translator
import dev.hivens.launcher.launch.LauncherController
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.services.get
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.api.LevelContext
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.api.service
import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/**
 * The game's console as the application carries it: compiled in, brought in by a document that names [ConsoleApi.ID],
 * and offering the console API, so a module that requires it brings it in. It reads the launches from the engine, and
 * prints them in the language module's words where that is brought in.
 */
object ConsoleModule : CompiledModule {
    override val id: String = ConsoleApi.ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(ConsoleModule::class.java, ConsoleApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(ConsoleApi.ID to ConsoleApi.VERSION)

    // The API's own object lives in the API artifact's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(ConsoleApi.ID to setOf(ConsoleApi::class.java.name.substringBeforeLast('.')))
    override val requires: Map<String, ApiVersion> = mapOf(HostApis.ENGINE to ApiVersion(1, 0))
    override val uses: Map<String, ApiVersion> = mapOf(I18nApi.ID to I18nApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(ConsoleKeysContribution)

    private const val NAME = "console.name"
}

/**
 * [ConsoleKeys.Console], one console for the app. It starts writing the launches, following the game's input and the
 * host's limit on the lines it keeps when it is first asked for, which the host does as the shell comes up to add its
 * own commands, so no launch goes unwritten.
 */
object ConsoleKeysContribution : KeyContribution {
    override val id: String = "console.keys"
    override val label: String = "Console"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context -> GameConsoleService(context.services.get<PlatformPaths>()) }
        keys.source(ConsoleKeys.Console) { app ->
            val console = app.services.get<GameConsoleService>()
            console.startWith(app)
            flowSource(MutableStateFlow<GameConsole>(console))
        }
    }
}

/**
 * Starts [this] console on [app] the first time it is asked for: the built-in commands, the launches, the limit, and
 * one sweep of the session files older runs left.
 */
private fun GameConsoleService.startWith(app: LevelContext) {
    if (!started.compareAndSet(false, true)) return
    LogRetention(app.services.get<PlatformPaths>().logsDir).start(app.coroutineScope)
    BuiltInCommands.of(this).forEach { val _ = addCommand(it) }
    val controller = app.services.get<LauncherController>()
    val words = { (app.find(I18nKeys.Words)?.state?.value ?: Translator.KEYS).strings(ConsoleApi.ID) }
    LaunchLogCollector(controller.events, this, words).start(app.coroutineScope)
    followLaunches(controller, app)
    app.find(ConsoleKeys.Settings)?.let { settings ->
        app.coroutineScope.launch {
            settings.state.collect { maxLines = it.maxInMemoryLines.coerceIn(ConsoleSettings.MIN_IN_MEMORY_LINES, ConsoleSettings.MAX_IN_MEMORY_LINES) }
        }
    }
}

/**
 * Sends what is typed to the game while one runs: its input is attached when the game is up and let go when the launch
 * ends, cleanly or not, so a line typed after the game went is not written into a dead process.
 */
private fun GameConsoleService.followLaunches(controller: LauncherController, app: LevelContext) {
    val log = LoggerFactory.getLogger("GameConsole")
    app.coroutineScope.launch {
        controller.state.collect { state ->
            when (state) {
                is LaunchState.GameRunning -> {
                    val stdin = state.handle.stdin
                    attachCommandSink { text ->
                        try {
                            stdin.write((text + "\n").toByteArray(Charsets.UTF_8))
                            stdin.flush()
                        } catch (e: Exception) {
                            log.warn("Failed to send a command to the game process", e)
                        }
                    }
                }
                is LaunchState.Idle, is LaunchState.Error -> detachCommandSink()
                else -> Unit
            }
        }
    }
}
