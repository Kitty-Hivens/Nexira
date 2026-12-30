package dev.hivens.console

import dev.hivens.app.files.api.AppFilesApi
import java.nio.file.Path
import dev.hivens.app.files.api.AppFiles
import dev.hivens.console.api.ConsoleApi
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.console.api.ConsoleSettings
import dev.hivens.console.api.GameConsole
import dev.hivens.launch.LaunchState
import dev.hivens.i18n.api.I18nApi
import dev.hivens.i18n.api.I18nKeys
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.Translator
import dev.hivens.launch.LauncherController
import dev.hivens.launch.api.LaunchApi
import dev.hivens.launch.api.LaunchKeys
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/**
 * The game's console as the application carries it: compiled in,
 * and offering the console API, so a module that requires it brings it in. It reads the launches from the engine, and
 * prints them in the language module's words where that is brought in.
 */
object ConsoleModule : CompiledModule {
    /** How the console draws, under the data directory, where a launcher from before the module kept it. */
    const val SETTINGS_FILE: String = "console.json"

    override val id: String = ConsoleApi.ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(ConsoleModule::class.java, ConsoleApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(ConsoleApi.ID to ConsoleApi.VERSION)

    // A launch that was refused can name loaders, each by the name it writes itself.
    override val uses: Map<String, ApiVersion> = mapOf(AppFilesApi.ID to AppFilesApi.VERSION, I18nApi.ID to I18nApi.VERSION, LaunchApi.ID to LaunchApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(ConsoleKeysContribution)

    private const val NAME = "console.name"
}

/**
 * [ConsoleKeys.Console], one console for the app, and how it draws. It starts writing the launches, following the game's
 * input and the limit on the lines it keeps when it is first asked for, which the host does as the shell comes up to add its
 * own commands, so no launch goes unwritten.
 */
object ConsoleKeysContribution : KeyContribution {
    override val id: String = "console.keys"
    override val label: String = "Console"

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context -> GameConsoleService(sessionLogs()) }
        keys.files(ConsoleModule.SETTINGS_FILE)
        keys.service(ScopeLevel.App) { context ->
            val files = context.services.find<HostFiles>()
            val file = files?.claimed(ConsoleModule.SETTINGS_FILE)
            KeptConsoleSettings(file) { content -> if (files != null && file != null) files.write("the console's settings") { files.publish(file, content()) } }
        }
        keys.source(ConsoleKeys.Settings, sample = { ConsoleSettings() }) { app -> flowSource(app.services.get<KeptConsoleSettings>().value) }
        keys.command(ConsoleKeys.UpdateSettings) { app -> command(app.services.get<KeptConsoleSettings>()::update) }
        keys.source(ConsoleKeys.Console) { app ->
            val console = app.services.get<GameConsoleService>()
            console.startWith(app)
            flowSource(MutableStateFlow<GameConsole>(console))
        }
    }
}

/** Where every session of the game is written down, beside the log of the launcher. */
private fun sessionLogs(): Path = AppFiles.found.folder.resolve("logs")

/**
 * Starts [this] console on [app] the first time it is asked for: the built-in commands, the launches, the limit, and
 * one sweep of the session files older runs left.
 */
private fun GameConsoleService.startWith(app: LevelContext) {
    if (!started.compareAndSet(false, true)) return
    LogRetention(sessionLogs()).start(app.coroutineScope)
    val controller = app.services.get<LauncherController>()
    fun wordsOf(module: String) = (app.find(I18nKeys.Words)?.state?.value ?: Translator.KEYS).strings(module)
    val words = { wordsOf(ConsoleApi.ID) }
    installBuiltIns(words, app)
    val loaderName = { id: String ->
        app.find(LaunchKeys.Loaders)?.state?.value?.firstOrNull { it.loader == id }?.let { wordsOf(it.brought).text(it.label) } ?: id
    }
    LaunchLogCollector(controller.events, this, loaderName, words).start(app.coroutineScope)
    followLaunches(controller, app)
    app.find(ConsoleKeys.Settings)?.let { settings ->
        app.coroutineScope.launch {
            settings.state.collect { maxLines = it.maxInMemoryLines.coerceIn(ConsoleSettings.MIN_IN_MEMORY_LINES, ConsoleSettings.MAX_IN_MEMORY_LINES) }
        }
    }
}

/**
 * The console's own commands, added again whenever the words change.
 *
 * A summary is a string the command carries, so a console that registered them once kept answering `help` in the
 * language the launcher started in after the reader had changed it. Each registration closes the one before it, so
 * nothing is listed twice. Where no language module is brought in there is one registration and nothing to follow.
 */
private fun GameConsoleService.installBuiltIns(words: () -> Strings, app: LevelContext) {
    var handles = BuiltInCommands.of(this, words()).map { addCommand(it) }
    val spoken = app.find(I18nKeys.Words) ?: return
    app.coroutineScope.launch {
        spoken.state.drop(1).collect {
            handles.forEach { it.close() }
            handles = BuiltInCommands.of(this@installBuiltIns, words()).map { command -> addCommand(command) }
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
