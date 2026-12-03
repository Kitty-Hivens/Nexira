package dev.hivens.ui

import dev.hivens.widget.model.StandardDocument
import dev.hivens.widget.model.DocumentCodec
import dev.hivens.config.Storage
import dev.hivens.ui.host.LauncherHostAccess
import dev.hivens.ui.settings.SettingsDomainFiles
import dev.hivens.ui.widgets.modules.WidgetModules
import dev.hivens.ui.widgets.modules.broughtIn
import dev.hivens.ui.widgets.modules.HostTakenContributions
import dev.hivens.ui.widgets.modules.hostTakenWords
import dev.hivens.ui.widgets.modules.offerAsLauncher
import dev.hivens.widget.api.BringIn
import dev.hivens.widget.api.CompiledModule
import dev.hivens.services.ContributedServices
import dev.hivens.services.LevelServices
import dev.hivens.services.LevelServicesHost
import dev.hivens.services.SettingsStores
import dev.hivens.widget.api.TakenContributions
import dev.hivens.widget.api.TakenWords
import dev.hivens.widget.api.WidgetCommandRegistry
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.current
import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.reflect.KClass
import kotlin.test.assertNotNull

/**
 * The app level the launcher makes over [dataDir], with the keys of the modules in [compiled] that
 * [named] names and the jar modules [jars] carries: what the host offers every module, made the way
 * the launcher's services make it, and nothing else of the launcher.
 *
 * For the tests that read what a module answers once its keys are up, beside what it answered
 * before the boot from the same files.
 */
internal class ModuleAppLevel(
    dataDir: Path,
    compiled: List<CompiledModule>,
    scope: CoroutineScope,
    val jars: MutableStateFlow<WidgetModules.Snapshot> = MutableStateFlow(noJars()),
    named: Set<String> = compiled.map { it.id }.toSet(),
    words: TakenWords? = null,
) : AutoCloseable {

    /** The modules' settings, under [dataDir], read and written directly. */
    val settings = SettingsDomainFiles(dataDir.resolve(Storage.SETTINGS_DIR), dataDir.resolve(Storage.SETTINGS_FILE))

    /** The compiled modules in: the ones [named] names, what those require, and the ones brought in since. */
    val modulesIn = ModulesIn(broughtIn(named, compiled))

    private val taken = HostTakenContributions(modulesIn.ids, compiled, jars, scope) { id -> keys.moduleView(id) }

    // What the host offers every module and what each sees, as UiModule offers it.
    private val keys: HostKeys = HostKeys(WidgetDataRegistry(), WidgetCommandRegistry(), ContributedServices().also { services ->
        offerAsLauncher(services, compiled, { jars.value }, dataDir, takenFor = { moduleId -> taken.forModule(moduleId, scope) })
    }).also { keys ->
        moduleKeys(keys, broughtIn(named, compiled), compiled, jars = emptyList())
    }

    /** The app's source registry, which the host provides at its composition root. */
    val registry: WidgetDataRegistry get() = keys.sources

    /** The app's command registry, which the host provides at its composition root. */
    val commands: WidgetCommandRegistry get() = keys.commands


    /** How a module brings in one of [compiled] that [named] leaves out, as the launcher's services make it. */
    val bringIn = HostBringIn(keys, compiled, modulesIn, app = { app })

    private val host = FixedHost(
        mapOf(
            SettingsStores::class to settings,
            TakenWords::class to (words ?: hostTakenWords(compiled, jars, scope)),
            TakenContributions::class to taken,
            BringIn::class to bringIn,
        ),
    )

    val app: WidgetScope = WidgetScope.app(
        registry = keys.sources,
        services = keys.appServices(keys.services.host(host, scope.coroutineContext)),
        context  = scope.coroutineContext,
        commands = keys.commands,
        access   = LauncherHostAccess,
    )

    /** The app level's services as the module [moduleId] sees them. */
    fun moduleView(moduleId: String): LevelServices = keys.moduleView(moduleId)

    /** What the app level answers for [key] now, failing where nothing does. */
    fun <T> value(key: SourceKey<T>): T = assertNotNull(app.current(key), "${key.id} has no answer at the app level")

    /** Fires [key] at the app level with [payload], failing where nothing answers it. */
    fun <P> fire(key: CommandKey<P>, payload: P) = assertNotNull(app.findCommand(key), "${key.id} has no answer at the app level").run(payload)

    override fun close() {
        app.close()
        keys.close()
    }

    /** The host's own services, which are [byType] and nothing else, at every level. */
    private class FixedHost(private val byType: Map<KClass<*>, Any>) : LevelServicesHost {
        override val services: LevelServices = object : LevelServices {
            @Suppress("UNCHECKED_CAST")
            override fun <T : Any> find(type: KClass<T>): T? = byType[type] as T?

            override fun <T : Any> get(type: KClass<T>): T = find(type) ?: throw NoSuchElementException("no ${type.qualifiedName} here")
        }

        override fun child(level: ScopeLevel): LevelServicesHost = this

        override fun close() = Unit
    }

    companion object {
        /** A module list with no jar loaded. */
        fun noJars(): WidgetModules.Snapshot = WidgetModules.Snapshot(NoWidgets, emptyList())

        /** Writes the person's document under [dataDir]: the standard interface, naming [modules]. */
        fun writeDocument(dataDir: Path, modules: List<String>) {
            dataDir.resolve(Storage.INTERFACE_FILE).writeText(DocumentCodec.write(StandardDocument.load().copy(modules = modules)))
        }
    }

    private object NoWidgets : WidgetRegistry {
        override fun all(): Map<WidgetKind, WidgetDescriptor> = emptyMap()
        override fun get(kind: WidgetKind): WidgetDescriptor? = null
    }
}
