package dev.hivens.scope


import dev.hivens.services.HostApi
import dev.hivens.services.LevelServicesHost
import dev.hivens.services.LevelServices
import dev.hivens.services.ContributedLevelServices
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import dev.hivens.scope.Command
import dev.hivens.scope.DataSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.CoroutineContext

private val log = LoggerFactory.getLogger("dev.hivens.scope.LevelScope")

/** How a level makes its own source for a key. Run once per level, the first time the key is read there. */
typealias SourceFactory<T> = (LevelContext) -> DataSource<T>

/**
 * Told when a factory could not make the source or command of an id for a level, so
 * the key is left missing there and a widget reading it draws as if it stood where
 * the key has no answer. For the host, which has to make such a failure visible.
 *
 * Told once per key and level, and only once the key really is missing: a factory
 * that failed while another run of it for the same level succeeded is not told. A
 * level told to [LevelScope.retryFailed] tells a key that fails again once more.
 * Called on whichever thread read the key, which may be the composition's, so an
 * implementation hands anything slow elsewhere and returns at once.
 */
fun interface FactoryFailures {
    /** The factory for [id] could not make it for a level of kind [level], and threw [cause]. */
    fun failed(id: String, level: ScopeLevel, cause: Exception)

    companion object {
        /** Hears nothing. */
        val None: FactoryFailures = FactoryFailures { _, _, _ -> }
    }
}

/** What a level hands the factory making a source in it. */
interface LevelContext {
    /** The kind of level the source is made in. */
    val level: ScopeLevel

    /** Cancelled when the level is disposed, so the work a source started here stops with it. */
    val coroutineScope: CoroutineScope

    /**
     * The level's services, to read, as a module may see them. One declared for this
     * kind of level is made once per level and closed with it, and any other is seen
     * from the levels above. Making and closing them is the level's own business, not
     * the reader's.
     */
    val services: LevelServices

    /** Another key's source as this level sees it, read at that key's own level. Null where it is missing. */
    fun <T> find(key: SourceKey<T>): DataSource<T>?

    /** A command as this level sees it, fired at that key's own level. Null where it is missing. */
    fun <P> findCommand(key: CommandKey<P>): Command<P>?
}

/**
 * What a level hands the host's own factories: the level as [LevelContext] has it, with
 * the host's own services besides.
 *
 * Only a factory is handed one, made by the level for that call. A level itself is a
 * [LevelContext] and nothing more, so a widget holding a level has no host view to
 * read, and every module is handed a context without one.
 */
@HostApi
interface HostLevelContext : LevelContext {
    /** The host's own services at this level, and every service a module declared, those kept for the host among them. */
    val hostServices: LevelServices
}

/**
 * The host's own services at this level, where this context is a [HostLevelContext],
 * and the same as [LevelContext.services] anywhere else: in every module's factory, and
 * on a level a widget holds.
 */
@HostApi
val LevelContext.hostServices: LevelServices
    get() = (this as? HostLevelContext)?.hostServices ?: services

/**
 * The host's key to the host view of the levels of the trees it made with it, see
 * [LevelScope.app]. The host makes one and keeps it to itself: a level answers
 * [servicesOf] only for the access its tree was made with, so code that does not hold
 * it has no host view to ask for.
 *
 * In-process code can always reach past this by reflection, and isolating modules is
 * not this API's business. What it removes is every way the API itself offers.
 */
@HostApi
class HostAccess {
    /** [level]'s host view, or null for a level of a tree made with another access or none. */
    fun servicesOf(level: LevelScope): LevelServices? = level.takeIf { it.root.access === this }?.hostView

    /**
     * The services the host itself laid under [level], with nothing modules declared
     * over them, or null for a level of a tree made with another access or none. For
     * a host that keeps its own kind of service store under the levels.
     */
    fun ownServicesOf(level: LevelScope): LevelServices? =
        servicesOf(level)?.let { (it as? ContributedLevelServices)?.own ?: it }
}

/**
 * One live level of the scope tree: the app, a window, a composition or a page.
 *
 * The owner of a level creates it under its parent with [child] and disposes it
 * with [close], which takes everything the level made along: its children first,
 * then the sources its factories made, its coroutines and its services. Nothing
 * here knows who the owners are, so a shell, a window registry or an outlet can
 * own levels the same way.
 *
 * A key is answered at the level it declares. [find] climbs from this level to the
 * nearest one of the key's kind and reads it there: a source the owner provided to
 * that level, the app registry's value at the app level, or else a source made on
 * the spot from the registry's factory for the key. Two levels of one kind never
 * see each other's sources, so a page cannot read its sibling's, nor a window the
 * window above it. A value a widget
 * subtree put over a level with [ProvideScoped] lives in the composition and is
 * seen by [rememberScopedSource] only, not by [find].
 *
 * Commands live on the same tree by the same rules: [findCommand] climbs to the
 * key's level and answers with what the owner provided there, the app registry's
 * command at the app level, or one the registry's factory made for this level.
 *
 * Safe to read from any thread. A factory runs outside the level's lock, so it may
 * read other keys of the same level, and one that fails or reads its own key
 * leaves the key missing in this level and says so once, in the log and to the
 * tree's [FactoryFailures].
 */
class LevelScope private constructor(
    override val level: ScopeLevel,
    val parent: LevelScope?,
    private val registry: SourceRegistry,
    private val commands: CommandRegistry,
    private val host: LevelServicesHost,
    context: CoroutineContext,
    private val failures: FactoryFailures,
    /** The host's key to this tree's host view. Kept on the root only. */
    internal val access: HostAccess?,
) : LevelContext {

    override val services: LevelServices = host.services

    /** The host's view of this level, which only a factory's context and [HostAccess] hand on. */
    internal val hostView: LevelServices = host.hostServices

    /** The app level this one stands under, or itself. */
    internal val root: LevelScope get() = parent?.root ?: this

    /**
     * What this level hands a factory: the level, with its host view. Made for the
     * factory alone, so nothing that holds the level itself gets the host view.
     */
    private val factoryContext: HostLevelContext = object : HostLevelContext, LevelContext by this {
        override val hostServices: LevelServices get() = hostView
    }

    private val job = SupervisorJob(context[Job])

    override val coroutineScope: CoroutineScope = CoroutineScope(context.minusKey(Job) + job)

    private val lock = Any()

    private val made = HashMap<String, DataSource<*>>()

    private val madeCommands = HashMap<String, Command<*>>()

    // Ids of both kinds, a command's carrying COMMAND_MARK, so a source and a
    // command that share an id fail apart.
    private val failed = HashSet<String>()

    // Runs of a factory under way on this level, and the first failure among the
    // runs of one key, by the same marked ids. A failure is told only when the last
    // run ends with nothing stored, so a run that lost to a sibling run that made the
    // key is not reported as a missing key.
    private val runs = HashMap<String, Int>()

    private val causes = HashMap<String, Exception>()

    private val children = ArrayList<LevelScope>()

    private var pageTable: PageLevels? = null

    // Plain maps, deliberately, with [changes] as the only snapshot state here.
    //
    // There used to be one state object per key, made on the first read of it, so that a widget reading a key
    // woke for that key alone. A state object belongs to the snapshot it was made in, though, and a level is
    // read from any thread: one made after a composition's snapshot was taken is unreadable to that
    // composition, whatever thread made it, and Compose answers the read with "a state that was created after
    // the snapshot was taken". That is what took the Android shell down on its first frame, where the look is
    // built on a thread of its own while the Activity composes at once. Making it on the providing side moves
    // the race without closing it, since a composition already under way reads in the snapshot it began in.
    //
    // So nothing here is made after the level is. What a reader pays for it is waking on any provision in its
    // level rather than on its own key, which is a setup-time event and not a per-frame one.
    private val provided = ConcurrentHashMap<String, DataSource<*>>()

    private val providedCommands = ConcurrentHashMap<String, Command<*>>()

    /**
     * What every read of this level observes: bumped whenever its answers change, by a provision, a
     * withdrawal, or what a factory made being dropped.
     *
     * Made with the level, which is the whole point. A read from any thread then creates nothing, and a reader
     * is woken by the first change after it looked, in a snapshot new enough to see what changed.
     */
    private val changes: MutableIntState = mutableIntStateOf(0)

    // The keys this thread is making a source for right now, to catch a factory
    // that reads its own key before it recurses into a stack overflow.
    private val making = ThreadLocal<HashSet<String>>()

    /** True once [close] has run. A closed level answers nothing and takes no children. */
    @Volatile
    var closed: Boolean = false
        private set

    /**
     * Creates a level of kind [level] owned by this one. Whoever asked closes it, and
     * this level's own close does too. Any kind but the app can stand under any level:
     * a window a composition opened stands under that composition and goes with it.
     */
    fun child(level: ScopeLevel): LevelScope {
        require(level != ScopeLevel.App) { "an App level is the root of a tree and cannot sit inside a ${this.level} level" }
        synchronized(lock) {
            check(!closed) { "a ${this.level} level that was disposed cannot take a $level level" }
            val own = host.child(level)
            return LevelScope(level, this, registry, commands, own, coroutineScope.coroutineContext, failures, access = null).also { children += it }
        }
    }

    /**
     * The page levels this level keeps, one per history entry, made on first use.
     * Owned here rather than by whoever draws the pages, so a router that leaves
     * the composition and comes back finds them, and none of them outlives this level.
     */
    val pages: PageLevels
        get() = synchronized(lock) {
            check(!closed) { "a ${this.level} level that was disposed keeps no pages" }
            pageTable ?: PageLevels(this).also { pageTable = it }
        }

    /**
     * This level or the nearest one above it of kind [level], or null when there is none.
     * A nearer level of the kind hides the ones above it, so a window a composition
     * opened is the window of everything below it.
     */
    fun nearest(level: ScopeLevel): LevelScope? {
        var at: LevelScope? = this
        while (at != null) {
            if (at.level == level) return at
            at = at.parent
        }
        return null
    }

    override fun <T> find(key: SourceKey<T>): DataSource<T>? = nearest(key.level)?.sourceAt(key)

    /** Provides [value] for [key] as a constant until the returned handle is closed. See [provideSource]. */
    fun <T> provide(key: SourceKey<T>, value: T): AutoCloseable =
        provideSource(key, flowSource(MutableStateFlow(value).asStateFlow()))

    /**
     * Provides [source] for [key] in this level until the returned handle is
     * closed. For an owner outside the composition handing the level what no
     * factory could make. A subtree that builds a value for the widgets below it
     * uses [ProvideScoped] instead, which writes nothing.
     *
     * A second provision replaces the first, and closing the first one's handle
     * then leaves the second in place.
     */
    fun <T> provideSource(key: SourceKey<T>, source: DataSource<T>): AutoCloseable {
        require(key.level == level) { "widget data source '${key.id}' lives at ${key.level}, not at $level" }
        require(level != ScopeLevel.App) { "app-wide source '${key.id}' belongs in the SourceRegistry" }
        require(registry.factoryFor(key) == null) { "widget data source '${key.id}' is made by its factory" }
        synchronized(lock) {
            check(!closed) { "widget data source '${key.id}' provided to a $level level that was disposed" }
            provided[key.id] = source
        }
        changes.intValue += 1
        return AutoCloseable {
            synchronized(lock) { provided.remove(key.id, source) }
            changes.intValue += 1
        }
    }

    /**
     * What this level holds for [id] right now, with [changes] read so that a reader finding nothing is woken
     * when something arrives. Reads make nothing: see [provided].
     */
    private fun readSlot(id: String): DataSource<*>? {
        val _ = changes.intValue
        return provided[id]
    }

    /** [readSlot] for a command. */
    private fun readCommandSlot(id: String): Command<*>? {
        val _ = changes.intValue
        return providedCommands[id]
    }

    // Unchecked casts: every path into these maps ties a SourceKey<T> to a
    // DataSource<T>, the same seam as SourceRegistry.get.
    @Suppress("UNCHECKED_CAST")
    private fun <T> sourceAt(key: SourceKey<T>): DataSource<T>? {
        if (closed) return null
        // Reads [changes] on the way in, so a reader that finds nothing here, or finds no factory below, is
        // woken by the next provision or the next drop in this level.
        (readSlot(key.id) as DataSource<T>?)?.let { return it }
        if (level == ScopeLevel.App) registry.find(key)?.let { return it }
        val factory = registry.factoryFor(key) ?: return null
        synchronized(lock) {
            if (closed) return null
            made[key.id]?.let { return it as DataSource<T> }
            if (key.id in failed) return null
            runs[key.id] = (runs[key.id] ?: 0) + 1
        }
        val mine = making.get() ?: HashSet<String>().also { making.set(it) }
        if (!mine.add(key.id)) {
            val cause = IllegalStateException("the factory for '${key.id}' reads its own key")
            return endRun(key.id, key.id, made, null, cause, "source") as DataSource<T>?
        }
        val fresh: DataSource<T> = try {
            factory(factoryContext)
        } catch (e: Exception) {
            return endRun(key.id, key.id, made, null, e, "source") as DataSource<T>?
        } finally {
            mine.remove(key.id)
        }
        return endRun(key.id, key.id, made, fresh, null, "source") as DataSource<T>?
    }

    /**
     * Ends one run of the factory for [id], counted under [marked]: [fresh] is what
     * the run made, or null with [cause] when it threw. Answers what the level holds
     * for the key afterwards. The first value stored is the answer for the level's
     * whole life, and one made meanwhile by another thread is closed unseen.
     *
     * A failure is logged and told only when the last run under way has ended and
     * nothing was stored, so a run that failed beside one that made the key says
     * nothing about a key that works.
     */
    private fun <V : Any> endRun(id: String, marked: String, store: HashMap<String, V>, fresh: V?, cause: Exception?, what: String): V? {
        var report: Exception? = null
        val kept = synchronized(lock) {
            val left = (runs[marked] ?: 1) - 1
            if (left > 0) runs[marked] = left else runs.remove(marked)
            if (cause != null) causes.putIfAbsent(marked, cause)
            val kept = when {
                closed -> null
                fresh != null -> store.getOrPut(id) { fresh }
                else -> store[id]
            }
            if (left == 0) {
                val first = causes.remove(marked)
                if (kept == null && first != null && !closed && failed.add(marked)) report = first
            }
            kept
        }
        if (fresh != null && kept !== fresh && fresh is AutoCloseable) fresh.closeLogged("a duplicate $what for '$id'")
        report?.let { e ->
            log.error("No {} for '{}' in a {} level: its factory failed", what, id, level, e)
            tell(id, e)
        }
        return kept
    }

    // A listener that throws must not turn a missing key into a failed read.
    private fun tell(id: String, cause: Exception) {
        try {
            failures.failed(id, level, cause)
        } catch (e: Exception) {
            log.error("Telling the host that '{}' failed failed itself", id, e)
        }
    }

    override fun <P> findCommand(key: CommandKey<P>): Command<P>? = nearest(key.level)?.commandAt(key)

    /**
     * Provides [command] for [key] in this level until the returned handle is
     * closed, the way [provideSource] does for a source: for an owner outside the
     * composition. A subtree uses [ProvideScopedCommand] instead.
     */
    fun <P> provideCommand(key: CommandKey<P>, command: Command<P>): AutoCloseable {
        require(key.level == level) { "widget command '${key.id}' lives at ${key.level}, not at $level" }
        require(level != ScopeLevel.App) { "app-wide command '${key.id}' belongs in the CommandRegistry" }
        require(commands.factoryFor(key) == null) { "widget command '${key.id}' is made by its factory" }
        synchronized(lock) {
            check(!closed) { "widget command '${key.id}' provided to a $level level that was disposed" }
            providedCommands[key.id] = command
        }
        changes.intValue += 1
        return AutoCloseable {
            synchronized(lock) { providedCommands.remove(key.id, command) }
            changes.intValue += 1
        }
    }

    // The same three answers in the same order as sourceAt, under the same cast seam.
    @Suppress("UNCHECKED_CAST")
    private fun <P> commandAt(key: CommandKey<P>): Command<P>? {
        if (closed) return null
        (readCommandSlot(key.id) as Command<P>?)?.let { return it }
        if (level == ScopeLevel.App) commands.find(key)?.let { return it }
        val factory = commands.factoryFor(key) ?: return null
        val marked = COMMAND_MARK + key.id
        synchronized(lock) {
            if (closed) return null
            madeCommands[key.id]?.let { return it as Command<P> }
            if (marked in failed) return null
            runs[marked] = (runs[marked] ?: 0) + 1
        }
        val fresh: Command<P> = try {
            factory(factoryContext)
        } catch (e: Exception) {
            return endRun(key.id, marked, madeCommands, null, e, "command") as Command<P>?
        }
        return endRun(key.id, marked, madeCommands, fresh, null, "command") as Command<P>?
    }

    /**
     * Gives every key whose factory failed in this level another try at its next
     * read, instead of leaving it missing for the level's whole life.
     *
     * For the owner of a level that outlives what reads it. The app level stays for
     * the process, so a part of the host that could not start the first time stayed
     * missing through every crash reload, which rebuilds everything below it. The
     * owner calls this when it builds what reads the level again.
     *
     * At most once per level per second: a call sooner than that after the last one
     * that took effect does nothing. A caller asking on every frame would
     * otherwise run every failing factory, and log its failure, on every frame.
     */
    @HostApi
    fun retryFailed() {
        synchronized(lock) {
            val now = clock()
            val last = lastRetry
            if (last != null && now - last < RETRY_INTERVAL_MS * 1_000_000L) return
            lastRetry = now
            failed.clear()
        }
    }

    /**
     * Drops what the factories of [ids], sources and commands alike, made in this level
     * and every level below, closes it, and forgets that any of them failed, so the
     * next read makes them afresh. A composable that read one of them reads it again.
     *
     * For the host when the code behind a factory changed under a live tree: a module
     * loaded again, whose old sources would otherwise go on running code of a class
     * loader that is closed. And when a factory was registered under a live tree, a
     * module brought in, so a reader that found the key missing reads it again.
     */
    @HostApi
    fun forgetMade(ids: Set<String>) {
        if (ids.isEmpty()) return
        val dropped = ArrayList<Any>()
        val kids = synchronized(lock) {
            ids.forEach { id ->
                made.remove(id)?.let(dropped::add)
                madeCommands.remove(id)?.let(dropped::add)
                failed.remove(id)
                failed.remove(COMMAND_MARK + id)
            }
            children.toList()
        }
        dropped.forEach { if (it is AutoCloseable) it.closeLogged("a source of a module that changed") }
        changes.intValue += 1
        kids.forEach { it.forgetMade(ids) }
    }

    // When retryFailed last took effect, on [clock], null before it ever did.
    private var lastRetry: Long? = null

    /** The level's clock in nanoseconds, for the tests that step it past [RETRY_INTERVAL_MS]. */
    internal var clock: () -> Long = System::nanoTime

    /**
     * Reads how often what was made for [id], as a source or a command, was dropped here, as snapshot
     * state, so a composable that asked whether [id] is answered asks again after [forgetMade].
     */
    internal fun watch(id: String) {
        val _ = changes.intValue
    }

    /** Where [id] lives and what answers it, as the registries of this tree have it. Sources first. */
    fun declarationOf(id: String): KeyDeclaration? = registry.declarationOf(id) ?: commands.declarationOf(id)

    /** The sample declared for [id], in the sense of [SourceRegistry.declare], or null. Sources first. */
    fun sampleOf(id: String): (() -> Any?)? =
        if (registry.declarationOf(id) != null) registry.sampleOf(id) else commands.sampleOf(id)

    /**
     * Whether the level of [declaration]'s kind nearest this one answers it, short
     * of a [ProvideScoped] overlay, which only the composition can see. A factory is
     * taken at its word rather than run. Reads the provided slot as snapshot state,
     * so a composable asking is told again when the owner provides or withdraws it.
     */
    internal fun answers(declaration: KeyDeclaration): Boolean {
        val at = nearest(declaration.level) ?: return false
        if (at.closed) return false
        return when (declaration.origin) {
            KeyOrigin.Registered, KeyOrigin.Factory -> true
            KeyOrigin.Owner -> when (declaration.kind) {
                KeyKind.Source -> at.readSlot(declaration.id) != null
                KeyKind.Command -> at.readCommandSlot(declaration.id) != null
            }
        }
    }

    /**
     * Disposes this level and everything it made, in this order: its children,
     * newest first, then the sources and commands its factories made, then its
     * coroutines, then its services, and last it leaves its parent. The services go
     * after everything that may still read them. Every part is attempted even
     * when one fails, and the first failure is thrown afterwards with the rest
     * attached, so one broken source cannot keep the others or the services alive.
     * An owner closing from inside a frame uses [closeLogged] instead, because a
     * throw there takes the window down.
     *
     * A level is deliberately not an [AutoCloseable], so that this call carries the
     * host marker: a marker on an override of [AutoCloseable.close] would not reach a
     * call made through the interface.
     */
    @HostApi
    fun close() {
        val kids: List<LevelScope>
        val sources: List<Any>
        synchronized(lock) {
            if (closed) return
            closed = true
            kids = children.toList()
            children.clear()
            sources = made.values.toList() + madeCommands.values.toList()
            made.clear()
            madeCommands.clear()
            provided.clear()
            providedCommands.clear()
        }
        changes.intValue += 1
        val failures = ArrayList<Throwable>()
        // Newest first, the way they were stacked on.
        kids.asReversed().forEach { kid -> runCatching { kid.close() }.onFailure(failures::add) }
        sources.forEach { source ->
            if (source is AutoCloseable) runCatching { source.close() }.onFailure(failures::add)
        }
        job.cancel()
        // The app level's services belong to whoever handed them to app().
        if (parent != null) runCatching { host.close() }.onFailure(failures::add)
        parent?.forget(this)
        failures.firstOrNull()?.let { first ->
            failures.drop(1).forEach(first::addSuppressed)
            throw first
        }
    }

    private fun forget(child: LevelScope) {
        synchronized(lock) { children.remove(child) }
    }

    /** Whether [child] is still among this level's children, for the tests that pin when a closing child leaves. */
    internal fun holds(child: LevelScope): Boolean = synchronized(lock) { child in children }

    companion object {
        /**
         * The root of a tree: the app level, answering app keys from [registry] and
         * the app factories in it, and app commands from [commands]. [services] is
         * the host's handle for the app, which every level below gets its own from,
         * which the levels keep to themselves and which stays the caller's to close.
         * [context] is the coroutine context every level's coroutines run under, so
         * cancelling its job stops them all. [failures] hears of every factory in the
         * tree that could not make what it was asked for. [access] is the host's key to
         * the tree's host view outside its factories, see [HostAccess]: without one,
         * only the factories ever see it.
         */
        @HostApi
        fun app(
            registry: SourceRegistry,
            services: LevelServicesHost,
            context: CoroutineContext = Dispatchers.Default,
            commands: CommandRegistry = CommandRegistry(),
            access: HostAccess? = null,
            failures: FactoryFailures = FactoryFailures.None,
        ): LevelScope = LevelScope(ScopeLevel.App, null, registry, commands, services, context, failures, access)
    }
}

/** Prefixed to a command's id where it shares a set with source ids. */
private const val COMMAND_MARK = "command:"

/** How long after one [LevelScope.retryFailed] that took effect the next one does nothing. */
internal const val RETRY_INTERVAL_MS: Long = 1_000L

/**
 * Closes this and logs a failure instead of throwing it, for an owner that
 * closes from inside a frame and must go on to close the rest. [what] names it in
 * the log.
 */
internal fun AutoCloseable.closeLogged(what: String) {
    try {
        close()
    } catch (e: Exception) {
        log.error("Closing {} failed", what, e)
    }
}

/** [AutoCloseable.closeLogged] for a level, which is not an AutoCloseable so that its close can carry the host marker. */
internal fun LevelScope.closeLogged(what: String) {
    try {
        close()
    } catch (e: Exception) {
        log.error("Closing {} failed", what, e)
    }
}
