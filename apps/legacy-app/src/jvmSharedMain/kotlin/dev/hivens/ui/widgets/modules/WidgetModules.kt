package dev.hivens.ui.widgets.modules

import dev.hivens.files.AtomicFiles
import dev.hivens.files.readUtf8
import dev.hivens.files.setAside
import dev.hivens.module.api.CompiledModule
import dev.hivens.widget.api.CompositeWidgetRegistry
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.DerivedWidgets
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleEntry
import dev.hivens.module.api.ModuleList
import dev.hivens.module.api.nameOf
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.api.widgets
import dev.hivens.module.ModuleGraph
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import kotlin.time.Duration.Companion.seconds

/**
 * The widget modules this launcher has, and the registry they make with the
 * built-in widgets, changeable while the launcher runs.
 *
 * A module is a jar in the widgets folder. It can be switched off and on, the
 * folder can be read again to pick up a jar added, replaced or removed, and none
 * of it needs a restart: [state] carries a new registry, the composition reads it,
 * the widgets of a module that left are drawn as the unknown kind they now are,
 * with everything they carried kept in the layout, and they come back when the
 * module does.
 *
 * It is also the launcher's protection against a module that breaks. A failure
 * whose stack runs through a module's code is traced to that module by the name
 * its class loader carries, and the shell's recovery switches the module off
 * before it starts again, instead of retrying the same crash until safe mode.
 *
 * The widgets of the modules compiled into the launcher, [compiled], are in the
 * registry beside the built-in ones, after them and before every jar's. A compiled
 * module cannot be switched off, so they are always there, and they are named in
 * the words of the module that brought them, as a jar's are.
 *
 * A module that requires another runs only while that one does (see
 * [dev.hivens.module.ModuleGraph]). Until then it waits in the list with the reason.
 * Switching off a module others require is not refused: those wait too, and come back
 * with it.
 *
 * Every module ever loaded is remembered with the widget kinds it brought, until
 * somebody forgets it, so the list still names a module whose jar is gone. Its widgets
 * stay in the document either way: nothing removes a widget for being unknown.
 */
class WidgetModules(
    private val directory: Path,
    private val stateFile: Path,
    private val json: Json,
    private val builtIn: WidgetRegistry,
    private val scope: CoroutineScope,
    private val host: WidgetModuleHost,
    private val compiled: List<CompiledModule> = emptyList(),
) : ModuleList {
    private val log = LoggerFactory.getLogger("Widgets")
    private val lock = Any()

    /** What is switched off and why, and every module's kinds, as last written. */
    @Serializable
    private data class Saved(
        /** Module id to why it is off: blank when somebody switched it off, the failure when it crashed. */
        val disabled: Map<String, String> = emptyMap(),
        /** Module id to the widget kinds it brought the last time it loaded. */
        val known: Map<String, List<String>> = emptyMap(),
        /** What an earlier build set for the screen effects, left here for the module that carries it over. */
        val settings: Map<String, Map<String, String>> = emptyMap(),
    )

    /** The registry and the list, together, so a reader never sees one without the other. */
    data class Snapshot(
        val registry: WidgetRegistry,
        val entries: List<ModuleEntry>,
        val contributions: List<Contributed<ModuleContribution>> = emptyList(),
        /**
         * The modules whose words name each widget kind a module brought, by kind: the module it comes from, then the one
         * that made it of what that module brought ([DerivedWidgets]).
         */
        val widgetModules: Map<WidgetKind, List<String>> = emptyMap(),
        /** The words each loaded module ships, by module id, for the language module. */
        val words: Map<String, ModuleStrings> = emptyMap(),
        /** What each loaded module depends on, by module id: the names it asks for, which decide what of other modules it sees. */
        val dependsOn: Map<String, Set<String>> = emptyMap(),
        /** The modules of the folder by what they offer and require, which answers the jar that provides a name. */
        val graph: ModuleGraph = ModuleGraph.EMPTY,
    ) {
        /** What the person knows the module [id] by, its id where the list has no line for it. */
        fun nameOf(id: String): String = entries.nameOf(id)

        /** The contributions of one kind, in the order the modules load. */
        inline fun <reified T : ModuleContribution> of(): List<Contributed<T>> =
            contributions.mapNotNull { c -> (c.item as? T)?.let { Contributed(c.moduleId, c.moduleName, it) } }
    }

    /**
     * A contribution with the module that brought it. What it declares for a person to read is a
     * key into that module's words, looked up under [moduleId] as their namespace.
     */
    class Contributed<out T : ModuleContribution>(val moduleId: String, val moduleName: String, val item: T)

    /** A module that crashed and was switched off, for the notice the shell shows once it is back up. */
    data class CrashNotice(val name: String, val failure: String)

    private var saved: Saved = readSaved()
    private var live: List<LoadedModule> = emptyList()
    private val _state = MutableStateFlow(Snapshot(CompositeWidgetRegistry(listOf(builtIn) + compiled.map { it.widgets }), emptyList()))
    private val _crashNotice = MutableStateFlow<CrashNotice?>(null)

    val state: StateFlow<Snapshot> = _state.asStateFlow()

    override val entries: StateFlow<List<ModuleEntry>> = _state.map { it.entries }.stateIn(scope, SharingStarted.Eagerly, _state.value.entries)

    /** Set when a module was switched off after crashing, until the shell has said so. */
    val crashNotice: StateFlow<CrashNotice?> = _crashNotice.asStateFlow()

    /**
     * The registry for readers outside the composition, which always answers with
     * whatever is current. The composition reads [state] instead, so it hears the
     * change.
     */
    val registry: WidgetRegistry = object : WidgetRegistry {
        override fun all(): Map<WidgetKind, WidgetDescriptor> = _state.value.registry.all()
        override fun get(kind: WidgetKind): WidgetDescriptor? = _state.value.registry[kind]
    }

    init {
        reload()
    }

    /**
     * Reads the folder again. A jar added since is loaded, a replaced one is loaded
     * afresh, one taken away leaves, and what is switched off stays closed.
     *
     * The loaders of modules that left are closed after a grace period rather than
     * at once: the composition is still drawing their widgets until it has read the
     * new registry, and code it has not loaded yet would have nowhere to come from.
     */
    override fun reload() {
        synchronized(lock) {
            val scan = host.scan(saved.disabled.keys)
            val known = saved.known + scan.loaded.associate { m -> m.id to m.registry.all().keys.map { it.value }.sorted() }
            if (known != saved.known) {
                saved = saved.copy(known = known)
                write()
            }
            val leaving = live.filter { old -> scan.loaded.none { it.isSameLoad(old) } }
            live = scan.loaded
            _state.value = snapshotOf(scan)
            release(leaving)
        }
    }

    /** Switches a module on or off, and reads the folder again so it takes effect. */
    override fun setEnabled(id: String, enabled: Boolean) {
        synchronized(lock) {
            saved = saved.copy(disabled = if (enabled) saved.disabled - id else saved.disabled + (id to ""))
            write()
        }
        reload()
    }

    /** Forgets a module whose jar is gone, its line in the list. Its widgets stay in the document until somebody removes them. */
    override fun forget(id: String) {
        synchronized(lock) {
            saved = saved.copy(
                known = saved.known - id,
                disabled = saved.disabled - id,
            )
            write()
        }
        reload()
    }

    override val folder: Path get() = directory

    /** Every widget kind a remembered module brings, loaded or not. */
    fun knownKinds(): Set<WidgetKind> =
        synchronized(lock) { saved.known.values.flatten().mapTo(HashSet()) { WidgetKind(it) } }

    /** The loaded module whose code is on [failure]'s stack, or null when none is. */
    fun culpritOf(failure: Throwable): String? {
        val id = host.moduleIdIn(failure) ?: return null
        return id.takeIf { live.any { it.id == id } }
    }

    /**
     * Switches off the module [id] after it crashed the shell, remembering the
     * failure, and leaves a notice for the shell to show once it is back up.
     */
    fun switchOffAfterCrash(id: String, failure: Throwable) {
        val name = live.firstOrNull { it.id == id }?.name ?: id
        val summary = (failure.message ?: failure.javaClass.simpleName).take(MAX_FAILURE_LENGTH)
        synchronized(lock) {
            saved = saved.copy(disabled = saved.disabled + (id to summary))
            write()
        }
        log.warn("Widget module '{}' crashed the interface and was switched off: {}", id, summary)
        _crashNotice.value = CrashNotice(name, summary)
        reload()
    }

    /** The shell has shown the crash notice. */
    fun consumeCrashNotice() {
        _crashNotice.value = null
    }

    private fun snapshotOf(scan: ModuleScan): Snapshot {
        // What a compiled module makes of a jar's contributions is the jar's own, so it joins the registry beside the jar's.
        val derived = scan.loaded.associate { module -> module.id to derivedOf(module) }
        val sources = listOf(builtIn) + compiled.map { it.widgets } + scan.loaded.flatMap { module -> listOf(module.registry) + derived.getValue(module.id).map { it.second } }
        val labels = listOf("built-in") + compiled.map { it.id } + scan.loaded.flatMap { module -> listOf(module.id) + derived.getValue(module.id).map { "${module.id} by ${it.first}" } }
        val composite = CompositeWidgetRegistry(sources)
        log.info("Widget registry: {} kinds from {} source(s) [{}]", composite.all().size, sources.size, labels.joinToString(", "))
        // A contribution that loses its id loses it silently otherwise: the widget
        // simply never appears. The composite has no logger of its own.
        composite.shadowed.forEach {
            log.warn("Widget '{}' from '{}' is shadowed by '{}' and will not be used", it.kind.value, labels[it.bySource], labels[it.heldBy])
        }
        // Effects are told apart by module, so two modules may use one id. An id repeated inside a
        // module is refused by the loader before it gets here.
        val contributions = scan.loaded.flatMap { module ->
            module.contributions.map { Contributed(module.id, module.name, it) }
        }
        val present = (scan.loaded.map { it.id } + scan.disabled.map { it.id } + scan.waiting.map { it.id }).toSet()
        val names = scan.loaded.associate { it.id to it.name }
        val entries = buildList {
            scan.loaded.forEach { module ->
                val stops = scan.graph.dependantsOf(module.id).mapNotNull(names::get)
                add(ModuleEntry.Loaded(module.id, module.name, module.file, module.registry.all().size, module.contributions.size, stops))
            }
            scan.waiting.forEach { add(ModuleEntry.Waiting(it.id, it.name, it.file, it.reasons)) }
            scan.disabled.forEach { add(ModuleEntry.Off(it.id, it.name, it.file, saved.disabled[it.id]?.takeIf { s -> s.isNotBlank() })) }
            scan.rejected.forEach { add(ModuleEntry.Refused(it.file, it.reason)) }
            (saved.known.keys + saved.disabled.keys).filter { it !in present }.sorted().forEach { add(ModuleEntry.Gone(it)) }
        }
        // A kind a jar shadows is drawn by the compiled module that holds it, so it is named by that module too.
        val widgetModules = scan.loaded.flatMap { module ->
            module.registry.all().keys.map { it to listOf(module.id) } +
                derived.getValue(module.id).flatMap { (maker, widgets) -> widgets.all().keys.map { it to listOf(module.id, maker) } }
        }.toMap() + compiled.flatMap { module -> module.widgets.all().keys.map { it to listOf(module.id) } }.toMap()
        return Snapshot(
            registry      = composite,
            entries       = entries,
            contributions = contributions,
            widgetModules = widgetModules,
            words         = scan.loaded.associate { it.id to it.strings },
            dependsOn     = scan.loaded.associate { it.id to it.dependsOn },
            graph         = scan.graph,
        )
    }

    /** What each compiled module makes of what [module] brings, by the id of the one that makes it. One that throws makes nothing. */
    private fun derivedOf(module: LoadedModule): List<Pair<String, WidgetRegistry>> =
        compiled.flatMap { maker ->
            maker.contributions.filterIsInstance<DerivedWidgets>().mapNotNull { made ->
                try {
                    maker.id to made.widgetsOf(module.id, module.contributions)
                } catch (e: Exception) {
                    log.warn("The module '{}' could not make widgets of what '{}' brings", maker.id, module.id, e)
                    null
                } catch (e: LinkageError) {
                    // A jar built against another version of an API it brings a part for. It costs that part and not the start.
                    log.warn("What '{}' brings does not fit the module '{}'", module.id, maker.id, e)
                    null
                }
            }
        }

    private fun release(leaving: List<LoadedModule>) {
        if (leaving.isEmpty()) return
        scope.launch {
            delay(RELEASE_GRACE)
            leaving.forEach { module ->
                runCatching { module.close() }
                    .onFailure { log.debug("could not close the loader of widget module '{}'", module.id, it) }
            }
            sweepShadows()
        }
    }

    /** Whatever the host keeps beside the modules that no live module reads from any more. */
    private fun sweepShadows() {
        val inUse = synchronized(lock) { live.flatMapTo(HashSet()) { it.filesInUse } }
        host.sweepUnused(inUse)
    }

    private fun readSaved(): Saved =
        if (!Files.exists(stateFile)) Saved() else runCatching { json.decodeFromString(Saved.serializer(), readUtf8(stateFile)) }.getOrElse {
            // Written back at once, and with it would go what was switched off and why.
            setAside(stateFile)
                .onSuccess { kept -> log.error("{} could not be read and is kept as {}. Every module is on", stateFile, kept.fileName, it) }
                .onFailure { failed -> log.error("{} could not be read, nor set aside: {}", stateFile, failed.toString(), it) }
            Saved()
        }

    private fun write() {
        runCatching { AtomicFiles.writeString(stateFile, json.encodeToString(Saved.serializer(), saved)) }
            .onFailure { log.warn("Could not save the widget module list to {}", stateFile, it) }
    }

    companion object {
        /**
         * The folder a person drops module jars into, read at every start with no install step. This is what scans
         * it, so the name is its own.
         */
        const val DIRECTORY: String = "widgets"

        /** Long enough for the composition to have drawn a frame without the module. */
        val RELEASE_GRACE = 3.seconds

        /** A failure is shown in the module list and a notice, so it is kept to a line. */
        const val MAX_FAILURE_LENGTH = 300
    }
}
