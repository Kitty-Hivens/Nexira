package hivens.ui.widgets.modules

import hivens.core.io.AtomicFiles
import hivens.core.io.readUtf8
import hivens.widget.api.CompiledModule
import hivens.widget.api.CompositeWidgetRegistry
import hivens.widget.api.ModuleSetting
import hivens.widget.api.ModuleStrings
import hivens.widget.api.ParticleContribution
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ScreenEffect
import hivens.widget.api.WidgetDescriptor
import hivens.widget.api.WidgetRegistry
import hivens.widget.model.ModuleGraph
import hivens.widget.model.ModuleWait
import hivens.widget.model.WidgetKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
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
 * [hivens.widget.model.ModuleGraph]). Until then it waits in the list with the reason.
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
) {
    private val log = LoggerFactory.getLogger("Widgets")
    private val lock = Any()

    /** What is switched off and why, and every module's kinds, as last written. */
    @Serializable
    private data class Saved(
        /** Module id to why it is off: blank when somebody switched it off, the failure when it crashed. */
        val disabled: Map<String, String> = emptyMap(),
        /** Module id to the widget kinds it brought the last time it loaded. */
        val known: Map<String, List<String>> = emptyMap(),
        /**
         * What the person set for each screen effect, as module id, slash, effect id, then the setting
         * key, with [EFFECT_ENABLED] for whether the effect is on. Kept for a module that is off or gone,
         * so it comes back set the way it was left.
         */
        val settings: Map<String, Map<String, String>> = emptyMap(),
    )

    /** One line of the module list. */
    sealed interface Entry {
        /** Loaded and in the registry. */
        data class Loaded(
            val id: String,
            val name: String,
            val file: Path,
            val kinds: Int,
            val contributions: Int = 0,
            /** The names of the modules that stop when this one is switched off, since they require it. */
            val stops: List<String> = emptyList(),
        ) : Entry

        /**
         * On, and waiting for what it requires, with every reason. Its widgets are kept, as those of a
         * module that is off are.
         */
        data class Waiting(val id: String, val name: String, val file: Path, val reasons: List<ModuleWait>) : Entry

        /** Switched off. [crash] is the failure that switched it off, null when a person did. */
        data class Off(val id: String, val name: String, val file: Path, val crash: String?) : Entry

        /** A jar in the folder that is not a module this launcher can load, and why. */
        data class Refused(val file: Path, val reason: String) : Entry

        /** Remembered, with no jar in the folder any more. Its widgets are kept until it is forgotten. */
        data class Gone(val id: String) : Entry
    }

    /** The registry and the list, together, so a reader never sees one without the other. */
    data class Snapshot(
        val registry: WidgetRegistry,
        val entries: List<Entry>,
        val contributions: List<Contributed<ModuleContribution>> = emptyList(),
        /** The module each widget kind a module brought comes from, by kind: the namespace its names are looked up in. */
        val widgetModules: Map<WidgetKind, String> = emptyMap(),
        /** The words each loaded module ships, by module id, for the language module. */
        val words: Map<String, ModuleStrings> = emptyMap(),
        /** What the loaded modules do not run without, by the names they ask for it by. */
        val requires: Set<String> = emptySet(),
        /** What each loaded module depends on, by module id: the names it asks for, which decide what of other modules it sees. */
        val dependsOn: Map<String, Set<String>> = emptyMap(),
        /** The modules of the folder by what they offer and require, which answers the jar that provides a name. */
        val graph: ModuleGraph = ModuleGraph.EMPTY,
    ) {
        /** What the person knows the module [id] by, its id where the list has no line for it. */
        fun nameOf(id: String): String = entries.firstNotNullOfOrNull { entry ->
            when (entry) {
                is Entry.Loaded -> entry.name.takeIf { entry.id == id }
                is Entry.Waiting -> entry.name.takeIf { entry.id == id }
                is Entry.Off -> entry.name.takeIf { entry.id == id }
                is Entry.Refused, is Entry.Gone -> null
            }
        } ?: id

        /** The contributions of one kind, in the order the modules load. */
        inline fun <reified T : ModuleContribution> of(): List<Contributed<T>> =
            contributions.mapNotNull { c -> (c.item as? T)?.let { Contributed(c.moduleId, c.moduleName, it) } }

        val effects: List<Contributed<ScreenEffect>> get() = of<ScreenEffect>()
    }

    /**
     * A contribution with the module that brought it. What it declares for a person to read is a
     * key into that module's words, looked up under [moduleId] as their namespace.
     */
    class Contributed<out T : ModuleContribution>(val moduleId: String, val moduleName: String, val item: T) {
        /** The key the person's choices for this contribution are stored under. */
        val scope: String get() = "$moduleId/${item.id}"
    }

    /** A module that crashed and was switched off, for the notice the shell shows once it is back up. */
    data class CrashNotice(val name: String, val failure: String)

    private var saved: Saved = readSaved()
    private var live: List<LoadedModule> = emptyList()
    private val _state = MutableStateFlow(Snapshot(CompositeWidgetRegistry(listOf(builtIn) + compiled.map { it.widgets }), emptyList()))
    private val _crashNotice = MutableStateFlow<CrashNotice?>(null)
    private val _settings = MutableStateFlow(saved.settings)

    val state: StateFlow<Snapshot> = _state.asStateFlow()

    /** What is set for each screen effect, by [Contributed.scope]. Read in the composition, so a change is drawn at once. */
    val settings: StateFlow<Map<String, Map<String, String>>> = _settings.asStateFlow()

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
    fun reload() {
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
    fun setEnabled(id: String, enabled: Boolean) {
        synchronized(lock) {
            saved = saved.copy(disabled = if (enabled) saved.disabled - id else saved.disabled + (id to ""))
            write()
        }
        reload()
    }

    /** Stores one value of a screen effect, under [scope] and [key], and applies it without reading the folder again. */
    fun setEffectSetting(scope: String, key: String, value: String) {
        synchronized(lock) {
            saved = saved.copy(settings = saved.settings + (scope to (saved.settings[scope].orEmpty() + (key to value))))
            _settings.value = saved.settings
            write()
        }
    }

    /**
     * Forgets a module whose jar is gone, its line in the list and its settings. Its
     * widgets stay in the document until somebody removes them.
     */
    fun forget(id: String) {
        synchronized(lock) {
            saved = saved.copy(
                known = saved.known - id,
                disabled = saved.disabled - id,
                settings = saved.settings.filterKeys { !it.startsWith("$id/") },
            )
            _settings.value = saved.settings
            write()
        }
        reload()
    }

    /** The folder the modules are read from. */
    val folder: Path get() = directory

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
        // A module's particle fields are widgets of its own, so they join the registry beside its others.
        val particleWidgets = scan.loaded.associate { module ->
            module.id to ModuleParticleWidgets(module.contributions.filterIsInstance<ParticleContribution>().map {
                Contributed(module.id, module.name, it)
            })
        }
        val sources = listOf(builtIn) + compiled.map { it.widgets } + scan.loaded.flatMap { listOf(it.registry, particleWidgets.getValue(it.id)) }
        val labels = listOf("built-in") + compiled.map { it.id } + scan.loaded.flatMap { listOf(it.id, "${it.id} particles") }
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
                add(Entry.Loaded(module.id, module.name, module.file, module.registry.all().size, module.contributions.size, stops))
            }
            scan.waiting.forEach { add(Entry.Waiting(it.id, it.name, it.file, it.reasons)) }
            scan.disabled.forEach { add(Entry.Off(it.id, it.name, it.file, saved.disabled[it.id]?.takeIf { s -> s.isNotBlank() })) }
            scan.rejected.forEach { add(Entry.Refused(it.file, it.reason)) }
            (saved.known.keys + saved.disabled.keys).filter { it !in present }.sorted().forEach { add(Entry.Gone(it)) }
        }
        // A kind a jar shadows is drawn by the compiled module that holds it, so it is named by that module too.
        val widgetModules = scan.loaded.flatMap { module ->
            (module.registry.all().keys + particleWidgets.getValue(module.id).all().keys).map { it to module.id }
        }.toMap() + compiled.flatMap { module -> module.widgets.all().keys.map { it to module.id } }.toMap()
        return Snapshot(
            registry      = composite,
            entries       = entries,
            contributions = contributions,
            widgetModules = widgetModules,
            words         = scan.loaded.associate { it.id to it.strings },
            requires      = scan.loaded.flatMapTo(HashSet()) { it.requires },
            dependsOn     = scan.loaded.associate { it.id to it.requires.toSet() },
            graph         = scan.graph,
        )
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
        runCatching { json.decodeFromString(Saved.serializer(), readUtf8(stateFile)) }
            .getOrElse { Saved() }

    private fun write() {
        runCatching { AtomicFiles.writeString(stateFile, json.encodeToString(Saved.serializer(), saved)) }
            .onFailure { log.warn("Could not save the widget module list to {}", stateFile, it) }
    }

    companion object {
        /** The reserved key under an effect's scope for whether it is on, which no module can declare. */
        const val EFFECT_ENABLED = ModuleSetting.RESERVED_ENABLED

        /** Long enough for the composition to have drawn a frame without the module. */
        val RELEASE_GRACE = 3.seconds

        /** A failure is shown in the module list and a notice, so it is kept to a line. */
        const val MAX_FAILURE_LENGTH = 300
    }
}
