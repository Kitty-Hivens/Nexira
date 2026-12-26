package dev.hivens.mottie

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.TakenContributions
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.HostAccess
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LevelScope
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalScope
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.ModuleKeysResult
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.registerModuleKeys
import dev.hivens.scope.rememberChildScope
import dev.hivens.services.ContributedServices
import dev.hivens.services.Declarations
import dev.hivens.services.HostApi
import dev.hivens.services.ScopeLevel
import dev.hivens.services.declare
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import kotlin.reflect.KClass

/** Who declares what the application itself brings, beside the modules. */
private const val HOST = "nexira.host"

/**
 * Brings [modules] up with nothing around them but what they ask for, and no document and no widget among it.
 *
 * [host] declares what the application answers itself, [offered] says which of that every module may have, and
 * [underGates] which only a module that declares the name. [claimable] are the entries under [data] a module from after
 * the split may claim as its own. A module whose keys do not fit stops the start here, by name: half of the modules
 * would show something nobody can tell from a fault in what is drawn.
 */
@OptIn(HostApi::class)
class BroughtUp(
    modules: List<CompiledModule>,
    data: Path,
    claimable: Set<String> = emptySet(),
    offered: List<KClass<*>> = emptyList(),
    underGates: Map<String, List<KClass<*>>> = emptyMap(),
    host: Declarations.(CoroutineScope) -> Unit = {},
) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val services = ContributedServices(HOST)
    private val handle = services.host(scope.coroutineContext)
    private val sources = SourceRegistry()
    private val commands = CommandRegistry()
    private val access = HostAccess()

    /** The app level, which every key of the modules is read and fired at. */
    val app: LevelScope = LevelScope.app(sources, handle, scope.coroutineContext, commands, access = access)

    /** A service the application declared itself, for what it draws and no module answers. */
    fun <T : Any> own(type: KClass<T>): T = checkNotNull(access.servicesOf(app)).get(type)

    /** Makes these ahead of being asked for, off the thread that draws: a client of the network takes a third of a second. */
    fun makeAhead(vararg types: KClass<out Any>) {
        scope.launch(Dispatchers.IO) { types.forEach { own(it) } }
    }

    init {
        services.declare(HOST) { host(scope) }
        offered.forEach(services::expose)
        underGates.forEach { (gate, types) -> services.exposeUnder(gate, types) }
        services.see(
            dependsOn = { id -> modules.firstOrNull { it.id == id }?.let { it.requires.keys + it.uses.keys }.orEmpty() },
            providerOf = { name -> modules.firstOrNull { name in it.provides }?.id },
        )
        services.handOver(claimable)
        services.exposeFor(HostFiles::class) { id -> FilesUnder(data, id) { services.filesOf(id) } }
        services.exposeFor(TakenContributions::class) { id -> taken(modules, id) }
        modules.forEach { module ->
            module.contributions.filterIsInstance<KeyContribution>().forEach { keys ->
                val came = registerModuleKeys(module.id, keys, sources, commands, services)
                if (came is ModuleKeysResult.Refused) throw IllegalStateException("the module '${module.id}' brought no keys: ${came.reason}", came.cause)
            }
        }
        services.start(handle)
    }

    /** What the other modules contribute of the kinds the module [id] takes, each opened with what its own module sees. */
    private fun taken(modules: List<CompiledModule>, id: String): TakenContributions {
        val kinds = modules.first { it.id == id }.contributionKinds
        val all = modules.flatMap { from ->
            from.contributions.filter { item -> kinds.any { it.isInstance(item) } }.map { TakenContribution(from.id, it, services.viewOf(handle, from.id)) }
        }
        return object : TakenContributions {
            override val all = MutableStateFlow(all)
            override val compiledIn = all
        }
    }

    /** Draws [content] where the modules' keys are there to read, on a window's level under the app's. */
    @Composable
    fun Provide(content: @Composable () -> Unit) = CompositionLocalProvider(
        LocalScope provides rememberChildScope(app, ScopeLevel.Window), LocalSourceRegistry provides sources, LocalCommandRegistry provides commands, content = content,
    )

    override fun close() {
        app.close()
        handle.close()
        scope.cancel()
    }
}

/** A module's files with no more to them than where they are: its own folder, and what it claimed. */
private class FilesUnder(private val data: Path, id: String, private val claims: () -> Set<String>) : HostFiles {
    override val own: Path = data.resolve("modules").resolve(id)

    override fun claimed(name: String): Path {
        require(name in claims()) { "'$name' was not claimed" }
        return data.resolve(name)
    }

    override fun carried(name: String): Path? = null

    override fun publish(file: Path, content: String) {
        require((claims().map(data::resolve) + own).any { file.normalize().startsWith(it.normalize()) }) { "$file is none of this module's" }
        Files.createDirectories(file.parent)
        Files.writeString(file, content)
    }

    override fun write(what: String, block: () -> Unit) {
        writing.launch { runCatching(block).onFailure { log.warn("Could not save {}", what, it) } }
    }

    override fun newerBuild(file: Path, name: String) = Unit

    private companion object {
        val log = LoggerFactory.getLogger(FilesUnder::class.java)

        /** One at a time and in the order they were made: two choices turned quickly end as the last of them. */
        val writing = CoroutineScope(Dispatchers.IO.limitedParallelism(1))
    }
}
