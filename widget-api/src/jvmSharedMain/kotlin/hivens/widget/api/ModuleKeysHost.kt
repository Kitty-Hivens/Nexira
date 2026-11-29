package hivens.widget.api

import hivens.widget.model.CommandKey
import hivens.widget.model.ScopeLevel
import hivens.widget.model.SourceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.slf4j.LoggerFactory
import kotlin.coroutines.CoroutineContext
import kotlin.reflect.KClass

private val log = LoggerFactory.getLogger("hivens.widget.api.ModuleKeysHost")

/** What registering a module's keys came to. */
@HostApi
sealed interface ModuleKeysResult {
    /** Everything the module declared is in, these source and command ids among it. */
    data class Registered(val sources: Set<String>, val commands: Set<String>) : ModuleKeysResult {
        /** Every key id the module brought. */
        val ids: Set<String> get() = sources + commands
    }

    /**
     * Nothing the module declared is in, for [reason]. [cause] is what the module's own
     * code threw, null when the declaration ran and did not fit, an id already taken.
     */
    data class Refused(val reason: String, val cause: Throwable? = null) : ModuleKeysResult
}

/**
 * Registers what [contribution] of the module [moduleId] declares, all of it or none.
 * For a module whose code never changes under the launcher, the ones compiled in.
 */
@HostApi
fun registerModuleKeys(
    moduleId: String,
    contribution: KeyContribution,
    sources: WidgetDataRegistry,
    commands: WidgetCommandRegistry,
    services: ContributedServices,
): ModuleKeysResult = registerModuleKeys(moduleId, { contribution }, sources, commands, services)

/**
 * Registers what the module [moduleId] declares into [sources], [commands] and
 * [services], all of it or none.
 *
 * [current] answers the module's contribution as it is now: null once the module is
 * gone, a fresh instance once it was loaded again. Every factory, service maker and
 * sample the module brought asks it at the moment it runs, and runs the declaration
 * of that instance, declared again when the instance changed. So a module loaded
 * again answers its keys with its new code, a module that left leaves its keys
 * missing, and neither runs code of a class loader that was closed. A key the new
 * code no longer declares, or declares at another level, is missing too.
 *
 * What the module's code throws is contained: the declaration's failure refuses the
 * module and is handed back as [ModuleKeysResult.Refused.cause] for the host to pin
 * on the module, and a factory's or a maker's failure leaves its key missing the way
 * a failing factory does. Only the errors after which the VM cannot go on are passed
 * through.
 *
 * Every module, compiled in or a jar, is held to the same rule: it sees its own services,
 * those of the modules it declared it depends on and the host types offered to it (see
 * [ContributedServices.see] and [ContributedServices.expose]), and nothing of the host's
 * own graph.
 *
 * Whoever the module is, the [SettingsStores] its factories and service makers find
 * answer only the settings domains it declared itself (see [ContributedServices.claimDomain]),
 * so no module reads or replaces another's.
 */
@HostApi
fun registerModuleKeys(
    moduleId: String,
    current: () -> KeyContribution?,
    sources: WidgetDataRegistry,
    commands: WidgetCommandRegistry,
    services: ContributedServices,
): ModuleKeysResult {
    val contribution = try {
        current()
    } catch (e: Throwable) {
        if (e.fatal()) throw e
        return ModuleKeysResult.Refused("it could not be read: ${e.message ?: e.javaClass.simpleName}", e)
    } ?: return ModuleKeysResult.Refused("it is not loaded")
    val first = try {
        Declaration.of(contribution)
    } catch (e: Throwable) {
        if (e.fatal()) throw e
        log.error("Module '{}' could not declare its keys", moduleId, e)
        return ModuleKeysResult.Refused("its keys could not be declared: ${e.message ?: e.javaClass.simpleName}", e)
    }
    first.fault(moduleId, sources, commands, services)?.let { return ModuleKeysResult.Refused(it) }
    val live = Live(moduleId, current, contribution, first, services)
    first.commit(moduleId, live, sources, commands, services)
    return ModuleKeysResult.Registered(
        sources = first.sources.keys + first.ownedSources.keys,
        commands = first.commands.keys + first.ownedCommands.keys,
    )
}

/** An error after which nothing in the VM can be relied on. A stack overflow is the module's alone. */
private fun Throwable.fatal(): Boolean = this is VirtualMachineError && this !is StackOverflowError

/**
 * Runs [block], module code, and turns whatever it throws that is not fatal and not an
 * ordinary exception into one, so the level that called it leaves the key missing
 * instead of crashing the frame on a `TODO()` or a linkage error.
 *
 * The thread's context class loader is [loader], the module's own, while it runs, so a
 * library the module bundles that finds its providers through it finds the module's.
 */
private inline fun <R> contained(moduleId: String, what: String, loader: ClassLoader?, block: () -> R): R =
    try {
        inModule(loader, block)
    } catch (e: Exception) {
        throw e
    } catch (e: Throwable) {
        if (e.fatal()) throw e
        throw IllegalStateException("module '$moduleId' failed making '$what': ${e.message ?: e.javaClass.simpleName}", e)
    }

/** Runs [block] with [loader] as the thread's context class loader, and puts the one before back. */
private inline fun <R> inModule(loader: ClassLoader?, block: () -> R): R {
    val thread = Thread.currentThread()
    val before = thread.contextClassLoader
    if (loader != null) thread.contextClassLoader = loader
    try {
        return block()
    } finally {
        if (loader != null) thread.contextClassLoader = before
    }
}

/**
 * The module's current declaration, declared again whenever [current] answers another
 * instance. A declaration of the module loaded again that names a settings domain another
 * module holds is refused, so the keys it would answer are missing rather than reaching
 * the other module's file.
 */
private class Live(
    private val moduleId: String,
    private val current: () -> KeyContribution?,
    private var instance: KeyContribution,
    private var declaration: Declaration,
    private val services: ContributedServices,
) {
    @Synchronized
    fun declaration(what: String): Declaration = contained(moduleId, what, instance.javaClass.classLoader) {
        val now = current() ?: error("module '$moduleId' is no longer loaded, so '$what' cannot be made")
        if (now !== instance) {
            val fresh = Declaration.of(now)
            fresh.domains.keys.forEach { id ->
                val owner = services.ownerOfDomain(id)
                check(owner == null || owner == moduleId) { "module '$moduleId' loaded again declares the settings domain '$id', which is '$owner's" }
            }
            fresh.files.forEach { name ->
                val owner = services.ownerOfFile(name)
                check(owner == moduleId) { "module '$moduleId' loaded again claims '$name', which it did not claim before" }
            }
            declaration = fresh
            instance = now
        }
        declaration
    }
}

/** What one [KeyContribution.declare] said, by id, and [loader], the class loader of the module that said it. */
private class Declaration(val loader: ClassLoader?) : ModuleKeys {

    class Source(val key: SourceKey<*>, val sample: (() -> Any?)?, val factory: SourceFactory<*>)
    class Command(val key: CommandKey<*>, val factory: CommandFactory<*>)
    class Service(val level: ScopeLevel, val make: (ServiceContext) -> Any)

    val sources = LinkedHashMap<String, Source>()
    val commands = LinkedHashMap<String, Command>()
    val ownedSources = LinkedHashMap<String, Pair<SourceKey<*>, (() -> Any?)?>>()
    val ownedCommands = LinkedHashMap<String, CommandKey<*>>()
    val services = LinkedHashMap<KClass<*>, Service>()
    val domains = LinkedHashMap<String, SettingsDomain<*>>()
    val files = LinkedHashSet<String>()

    /** The first thing the declaration said that cannot stand on its own. */
    private var flaw: String? = null

    private fun flaw(text: String) {
        if (flaw == null) flaw = text
    }

    private fun takenSource(id: String) = id in sources || id in ownedSources
    private fun takenCommand(id: String) = id in commands || id in ownedCommands

    override fun <T> source(key: SourceKey<T>, sample: (() -> T)?, factory: SourceFactory<T>) {
        if (takenSource(key.id)) return flaw("it declares the source '${key.id}' twice")
        sources[key.id] = Source(key, sample, factory)
    }

    override fun <P> command(key: CommandKey<P>, factory: CommandFactory<P>) {
        if (takenCommand(key.id)) return flaw("it declares the command '${key.id}' twice")
        commands[key.id] = Command(key, factory)
    }

    override fun <T> owned(key: SourceKey<T>, sample: (() -> T)?) {
        if (key.level == ScopeLevel.App) return flaw("app source '${key.id}' is made by a factory, not owned")
        if (takenSource(key.id)) return flaw("it declares the source '${key.id}' twice")
        ownedSources[key.id] = key to sample
    }

    override fun owned(key: CommandKey<*>) {
        if (key.level == ScopeLevel.App) return flaw("app command '${key.id}' is made by a factory, not owned")
        if (takenCommand(key.id)) return flaw("it declares the command '${key.id}' twice")
        ownedCommands[key.id] = key
    }

    override fun <T : Any> service(level: ScopeLevel, type: KClass<T>, make: (ServiceContext) -> T) {
        if (type in services) return flaw("it declares the service ${type.qualifiedName} twice")
        services[type] = Service(level, make)
    }

    // The value is read and changed through the store the host keeps, held to this module's
    // own domains and looked up when the key is made, so a module loaded again reads through
    // the domain its new code declared.
    override fun <T : Any> settings(domain: SettingsDomain<T>, source: SourceKey<T>, update: CommandKey<SettingsChange<T>>) {
        SettingsDomain.faultIn(domain.id)?.let { return flaw(it) }
        if (domain.id in domains) return flaw("it declares the settings domain '${domain.id}' twice")
        if (source.level != ScopeLevel.App) return flaw("settings source '${source.id}' is not an app key")
        if (update.level != ScopeLevel.App) return flaw("settings command '${update.id}' is not an app key")
        domains[domain.id] = domain
        source(source, sample = { domain.defaults() }) { app -> flowSource(app.services.get<SettingsStores>().of(domain).value) }
        command(update) { app ->
            val store = app.services.get<SettingsStores>().of(domain)
            command { change -> store.update(change) }
        }
    }

    override fun files(vararg names: String) {
        names.forEach { name ->
            if (name.isBlank() || '/' in name || '\\' in name || name == "." || name == "..") return flaw("'$name' is no entry directly under the data directory")
            if (!files.add(name)) return flaw("it claims '$name' twice")
        }
    }

    /**
     * Why these cannot all be registered beside what [sources], [commands] and
     * [services] hold, or null when they can.
     */
    fun fault(
        moduleId: String,
        sources: WidgetDataRegistry,
        commands: WidgetCommandRegistry,
        services: ContributedServices,
    ): String? {
        flaw?.let { return it }
        (this.sources.keys + ownedSources.keys).firstOrNull { sources.declarationOf(it) != null }
            ?.let { return "the source '$it' is already answered elsewhere" }
        (this.commands.keys + ownedCommands.keys).firstOrNull { commands.declarationOf(it) != null }
            ?.let { return "the command '$it' is already answered elsewhere" }
        this.services.keys.firstNotNullOfOrNull { type -> services.ownerOf(type)?.let { type to it } }
            ?.let { (type, owner) -> return "the service ${type.qualifiedName} is already declared by '$owner'" }
        this.services.keys.firstOrNull(services::offersItself)
            ?.let { return "the host offers the service ${it.qualifiedName} itself" }
        domains.keys.firstNotNullOfOrNull { id -> services.ownerOfDomain(id)?.let { id to it } }
            ?.let { (id, owner) -> return "the settings domain '$id' is already declared by '$owner'" }
        files.firstOrNull { !services.handsOver(it) }
            ?.let { return "it claims '$it', which the host does not hand over" }
        files.firstNotNullOfOrNull { name -> services.ownerOfFile(name)?.takeIf { it != moduleId }?.let { name to it } }
            ?.let { (name, owner) -> return "'$name' is already claimed by '$owner'" }
        if (moduleId.isBlank()) return "it has no id"
        return null
    }

    /**
     * Registers every key and service through [live], so each runs the module's
     * declaration as it is when it runs, not this one.
     */
    @Suppress("UNCHECKED_CAST")
    fun commit(
        moduleId: String,
        live: Live,
        sources: WidgetDataRegistry,
        commands: WidgetCommandRegistry,
        services: ContributedServices,
    ) {
        this.sources.values.forEach { declared ->
            val key: SourceKey<Any?> = declared.key
            val factory: SourceFactory<Any?> = { context ->
                val declaration = live.declaration(key.id)
                val now = declaration.sources[key.id]?.takeIf { it.key.level == key.level }
                    ?: error("module '$moduleId' no longer declares the source '${key.id}' at ${key.level}")
                contained(moduleId, key.id, declaration.loader) { now.factory(context.forModule(moduleId, services)) }
            }
            if (declared.sample == null) {
                sources.registerFactory(key, factory)
            } else {
                sources.registerFactory(key, {
                    val declaration = live.declaration(key.id)
                    val now = declaration.sources[key.id]?.sample
                        ?: error("module '$moduleId' no longer has a sample for '${key.id}'")
                    contained(moduleId, key.id, declaration.loader) { now() }
                }, factory)
            }
        }
        this.commands.values.forEach { declared ->
            val key = declared.key as CommandKey<Any?>
            commands.registerFactory(key) { context ->
                val declaration = live.declaration(key.id)
                val now = declaration.commands[key.id]?.takeIf { it.key.level == key.level }
                    ?: error("module '$moduleId' no longer declares the command '${key.id}' at ${key.level}")
                contained(moduleId, key.id, declaration.loader) { (now.factory as CommandFactory<Any?>)(context.forModule(moduleId, services)) }
            }
        }
        ownedSources.values.forEach { (key, sample) ->
            if (sample == null) {
                sources.declare(key)
            } else {
                sources.declare(key) {
                    val declaration = live.declaration(key.id)
                    val now = declaration.ownedSources[key.id]?.second
                        ?: error("module '$moduleId' no longer has a sample for '${key.id}'")
                    contained(moduleId, key.id, declaration.loader) { now() }
                }
            }
        }
        ownedCommands.values.forEach { commands.declare(it) }
        domains.keys.forEach { services.claimDomain(it, moduleId) }
        files.forEach { services.claimFile(it, moduleId) }
        this.services.forEach { (type, declared) ->
            val name = type.simpleName ?: "a service"
            services.declare(declared.level, type as KClass<Any>, moduleId) { context ->
                val declaration = live.declaration(name)
                val now = declaration.services[type]?.takeIf { it.level == declared.level }
                    ?: error("module '$moduleId' no longer declares the service $name at ${declared.level}")
                contained(moduleId, name, declaration.loader) { now.make(context) }
            }
        }
    }

    companion object {
        /**
         * [contribution]'s declaration, run with the module's class loader as the thread's
         * context class loader. Throws what the module's code threw.
         */
        fun of(contribution: KeyContribution): Declaration {
            val loader = contribution.javaClass.classLoader
            return Declaration(loader).also { inModule(loader) { contribution.declare(it) } }
        }
    }
}

/**
 * [this] as the module [moduleId] sees it, the way every module does: the level without
 * its host view, and in place of the host's [SettingsStores], one that answers only the
 * domains the module declared.
 */
private fun LevelContext.forModule(moduleId: String, services: ContributedServices): LevelContext {
    val host = (this as? HostLevelContext)?.hostServices
    val offered = if (host == null) services.offeredTo(this.services, this.services, moduleId) else services.offeredTo(host, this.services, moduleId)
    return ModuleContext(this, offered, OwnedStores.of(this as? HostLevelContext, moduleId, services))
}

private class ModuleContext(private val inner: LevelContext, offered: LevelServices, stores: SettingsStores?) : LevelContext by inner {
    override val services: LevelServices = WithStores(offered, stores)
}

/** [inner] answering [stores] for [SettingsStores], or nothing where the host keeps no stores. */
private class WithStores(private val inner: LevelServices, private val stores: SettingsStores?) : LevelServices {
    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> find(type: KClass<T>): T? = if (type == SettingsStores::class) stores as T? else inner.find(type)

    override fun <T : Any> get(type: KClass<T>): T =
        find(type) ?: if (type == SettingsStores::class) throw NoSuchElementException("the host keeps no settings") else inner.get(type)
}

/** The host's [stores] as the module [owner] may use them: the domains it declared, and no other. */
private class OwnedStores(
    private val stores: SettingsStores,
    private val owner: String,
    private val services: ContributedServices,
) : SettingsStores {
    override fun <T : Any> of(domain: SettingsDomain<T>): SettingsStore<T> {
        val holder = services.ownerOfDomain(domain.id)
        check(holder == owner) {
            if (holder == null) "module '$owner' did not declare the settings domain '${domain.id}'"
            else "the settings domain '${domain.id}' is '$holder's, not '$owner's"
        }
        return stores.of(domain)
    }

    companion object {
        /** The stores the host keeps at [level], held to [owner]'s domains, or null where it keeps none. */
        fun of(level: HostLevelContext?, owner: String, services: ContributedServices): SettingsStores? =
            level?.hostServices?.find(SettingsStores::class)?.let { OwnedStores(it, owner, services) }

        /** The same over a level's [host] view. */
        fun of(host: LevelServices, owner: String, services: ContributedServices): SettingsStores? =
            host.find(SettingsStores::class)?.let { OwnedStores(it, owner, services) }
    }
}

/**
 * The services modules declared, by type, the levels they are made for, and the host
 * types the modules may resolve.
 *
 * What a module sees is decided by what it declared it depends on, the same rule for
 * every module, compiled in or a jar ([see]): its own services, those of the modules
 * whose APIs it depends on, the host types offered to every module ([expose]), those the
 * host offers under an API of its own to the modules that depend on it ([exposeUnder]),
 * and what the host makes for it alone ([exposeFor]). So a module that depends on nothing
 * finds nothing of another's, a secret among it.
 *
 * The host lays these over its own services with [host], which gives every level three
 * views: a module's, the one above; a level's `services`, which a widget reads, which
 * answers the host types offered to every module and no module's service; and its
 * `hostServices`, the host's alone, which
 * answers the host's own services first and then every declared one. A module's service
 * is made lazily, once per level of its kind, and closed with that level's services.
 */
@HostApi
class ContributedServices {

    private class Declared(
        val level: ScopeLevel,
        val owner: String,
        val make: (ServiceContext) -> Any,
    )

    private val declared = HashMap<KClass<*>, Declared>()

    private val exposed = HashSet<KClass<*>>()

    private val exposedPerModule = HashMap<KClass<*>, (String) -> Any>()

    private val exposedUnder = HashMap<KClass<*>, String>()

    // What each module depends on, and which module answers a name: the host's answer.
    private var dependsOn: (String) -> Set<String> = { emptySet() }
    private var providerOf: (String) -> String? = { null }

    /**
     * How the host tells what a module sees: [dependsOn] answers the API and module ids a module declared it depends
     * on, and [providerOf] the module that answers a name, by its API or its id. A module sees another's services where
     * it depends on that module, by its id or an API it provides. Until the host says, a module sees no other's.
     */
    fun see(dependsOn: (moduleId: String) -> Set<String>, providerOf: (name: String) -> String?) {
        synchronized(declared) {
            this.dependsOn = dependsOn
            this.providerOf = providerOf
        }
    }

    /** Whether [reader], a module or null for a widget, sees what the module [owner] declared. */
    private fun sees(reader: String?, owner: String): Boolean {
        if (reader == null) return false
        if (reader == owner) return true
        val (wanted, provider) = synchronized(declared) { dependsOn to providerOf }
        return wanted(reader).any { it == owner || provider(it) == owner }
    }

    /** Whether [reader] reaches the host's own service of [type]. */
    private fun reaches(type: KClass<*>, reader: String?): Boolean {
        val (api, wanted) = synchronized(declared) {
            if (type in exposed) return true
            (exposedUnder[type] ?: return false) to dependsOn
        }
        return reader != null && api in wanted(reader)
    }

    /**
     * Offers the host's own services of [types] under the API [api], to the modules that declare they depend on it and
     * to no other: what a module has to ask for to be handed, the engine's or the credentials' say.
     */
    fun exposeUnder(api: String, types: Collection<KClass<*>>) {
        synchronized(declared) {
            types.forEach { type ->
                require(type !in declared) { "the service ${type.qualifiedName} is declared by '${declared.getValue(type).owner}', so the host cannot offer it too" }
                exposedUnder[type] = api
            }
        }
    }

    /** Whether the host offers a service of [type] of its own, which no module may then declare. */
    internal fun offersItself(type: KClass<*>): Boolean = synchronized(declared) { type in exposed || type in exposedUnder || type in exposedPerModule }

    // What the host stands in for a module's own service, by type.
    private val standIns = HashMap<KClass<*>, Any>()

    /**
     * Stands [value] in for the service of [type] a module declares, wherever that module's service would be made: for
     * a host that runs a module over a stand-in of its own, a test of the host say. Every reader that sees the module's
     * service gets [value] instead, and the module's maker never runs.
     */
    fun <T : Any> standIn(type: KClass<T>, value: T) {
        synchronized(declared) { standIns[type] = value }
    }

    private fun standInFor(type: KClass<*>): Any? = synchronized(declared) { standIns[type] }

    /** Declares [type] as made by [make] once per level of kind [level], on behalf of module [owner]. */
    fun <T : Any> declare(
        level: ScopeLevel,
        type: KClass<T>,
        owner: String,
        make: (ServiceContext) -> T,
    ) {
        synchronized(declared) {
            require(type !in declared) { "the service ${type.qualifiedName} is already declared by '${declared.getValue(type).owner}'" }
            declared[type] = Declared(level, owner, make)
        }
    }

    /**
     * Offers the host's own service of [type] to every module alike through `services`.
     * A type left off this list is the host's alone, whatever a module asks.
     */
    fun expose(type: KClass<*>) {
        synchronized(declared) {
            require(type !in declared) { "the service ${type.qualifiedName} is declared by '${declared.getValue(type).owner}', so the host cannot offer it too" }
            exposed += type
        }
    }

    /**
     * Offers every module a service of [type] of its own, which [make] makes for the module's id: the same rule for
     * each, with what each is handed depending on what it declared, the contributions of the kinds it takes say. A
     * widget, which is no module, is handed none.
     */
    fun <T : Any> exposeFor(type: KClass<T>, make: (moduleId: String) -> T) {
        synchronized(declared) {
            require(type !in declared) { "the service ${type.qualifiedName} is declared by '${declared.getValue(type).owner}', so the host cannot offer it too" }
            exposedPerModule[type] = make
        }
    }

    private fun perModule(type: KClass<*>): ((String) -> Any)? = synchronized(declared) { exposedPerModule[type] }

    /**
     * The services of the level whose host view is [host] as the module [moduleId] sees them, or [fallback] where
     * [host] is no level these services were laid over.
     */
    internal fun offeredTo(host: LevelServices, fallback: LevelServices, moduleId: String): LevelServices =
        (host as? ContributedLevelServices)?.viewFor?.invoke(moduleId)?.let { PerModule(it, moduleId) } ?: PerModule(fallback, moduleId)

    private inner class PerModule(private val inner: LevelServices, private val moduleId: String) : LevelServices {
        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> find(type: KClass<T>): T? = perModule(type)?.let { it(moduleId) as T } ?: inner.find(type)

        override fun <T : Any> get(type: KClass<T>): T = find(type) ?: inner.get(type)
    }

    /**
     * The services of [level], a handle [host] made, as the module [moduleId] sees them: what every module sees, with
     * what is offered to it alone and its own settings domains. What the host opens a module's contribution with.
     */
    fun viewOf(level: LevelServicesHost, moduleId: String): LevelServices =
        (level as? Shelf)?.moduleView(moduleId) ?: throw IllegalArgumentException("not a level these services were laid over")

    /** The module that declared [type], or null when none did. */
    fun ownerOf(type: KClass<*>): String? = synchronized(declared) { declared[type]?.owner }

    // Settings domain ids to the module that declared each. Kept beside the services
    // because a domain is one of the things a module declares that no other may.
    private val domains = HashMap<String, String>()

    /** The module that declared the settings domain [id], or null when none did. */
    fun ownerOfDomain(id: String): String? = synchronized(declared) { domains[id] }

    /** Records that [owner] declared the settings domain [id]. */
    fun claimDomain(id: String, owner: String) {
        synchronized(declared) {
            require(id !in domains) { "the settings domain '$id' is already declared by '${domains.getValue(id)}'" }
            domains[id] = owner
        }
    }

    // The entries under the data directory the host hands over from before the modules, and who claimed each.
    private val handedOver = HashSet<String>()
    private val files = HashMap<String, String>()

    /** Lets a module claim the entries [names] under the data directory, the ones from before the modules a module now keeps. */
    fun handOver(names: Collection<String>) {
        synchronized(declared) { handedOver += names }
    }

    /** Whether a module may claim the entry [name]. */
    fun handsOver(name: String): Boolean = synchronized(declared) { name in handedOver }

    /** The module that claimed the entry [name], or null where none did. */
    fun ownerOfFile(name: String): String? = synchronized(declared) { files[name] }

    /** The entries the module [owner] claimed. */
    fun filesOf(owner: String): Set<String> = synchronized(declared) { files.filterValues { it == owner }.keys.toSet() }

    /** Records that [owner] claimed the entry [name]. */
    fun claimFile(name: String, owner: String) {
        synchronized(declared) {
            val holder = files[name]
            require(holder == null || holder == owner) { "'$name' is already claimed by '$holder'" }
            files[name] = owner
        }
    }

    private fun declaredFor(type: KClass<*>): Declared? = synchronized(declared) { declared[type] }

    /**
     * The app level's handle: [inner], the host's own services, with the declared ones
     * laid over it. [context] is what the services' coroutines run under. The handle is
     * the caller's to close, which closes the app's services and then [inner].
     */
    fun host(inner: LevelServicesHost, context: CoroutineContext = Dispatchers.Default): LevelServicesHost =
        Shelf(inner, ScopeLevel.App, null, context)

    /** One level's handle: the host's services for it and the declared services made for it. */
    private inner class Shelf(
        private val inner: LevelServicesHost,
        private val level: ScopeLevel,
        private val parent: Shelf?,
        context: CoroutineContext,
    ) : LevelServicesHost {

        private val job = SupervisorJob(context[Job])
        private val scope = CoroutineScope(context.minusKey(Job) + job)
        private val made = LinkedHashMap<KClass<*>, Any>()
        private val lock = Any()
        private var closed = false

        override val hostServices: ContributedLevelServices =
            ContributedLevelServices(inner.hostServices, { contributed(it, reader = null, host = true) }, { true }, ::viewFor)

        override val services: ContributedLevelServices = viewFor(null)

        /** This level's services as [reader], a module or null for a widget, sees them. */
        fun viewFor(reader: String?): ContributedLevelServices =
            ContributedLevelServices(inner.hostServices, { contributed(it, reader) }, { reaches(it, reader) }, ::viewFor)

        private fun contextFor(declaration: Declared) = object : ServiceContext {
            override val level: ScopeLevel get() = this@Shelf.level
            override val coroutineScope: CoroutineScope get() = scope
            override val services: LevelServices = moduleView(declaration.owner)
        }

        /** This level's services as the module [moduleId] sees them, with what is offered to it alone and its own settings domains. */
        fun moduleView(moduleId: String): LevelServices =
            WithStores(PerModule(viewFor(moduleId), moduleId), OwnedStores.of(hostServices, moduleId, this@ContributedServices))

        // One gate per service type, held while its maker runs.
        private val gates = HashMap<KClass<*>, Gate>()

        // What a module declared for this level's kind, made here, or else the nearest
        // level above's.
        //
        // Exactly one maker runs per level and type: a service may start work as it is
        // made, a sign-in say, and a second one made beside it would do it twice. The
        // maker runs under the type's own gate and not the level's lock, so it may ask
        // for a service of another type. One that asks for its own type fails.
        fun contributed(type: KClass<*>, reader: String?, host: Boolean = false): Any? {
            val declaration = declaredFor(type) ?: return null
            if (!host && !sees(reader, declaration.owner)) return null
            standInFor(type)?.let { return it }
            if (declaration.level != level) return parent?.contributed(type, reader, host)
            val gate = synchronized(lock) {
                if (closed) return null
                made[type]?.let { return it }
                gates.getOrPut(type) { Gate() }
            }
            synchronized(gate) {
                synchronized(lock) {
                    if (closed) return null
                    made[type]?.let { return it }
                }
                check(!gate.making) { "the maker of ${type.simpleName} asks for its own service" }
                gate.making = true
                val fresh = try {
                    declaration.make(contextFor(declaration))
                } finally {
                    gate.making = false
                }
                val kept = synchronized(lock) {
                    if (closed) null else fresh.also { made[type] = it }
                }
                if (kept == null && fresh is AutoCloseable) fresh.closeLogged("a ${type.simpleName} made as its level closed")
                return kept
            }
        }

        private inner class Gate {
            var making = false
        }

        override fun child(level: ScopeLevel): LevelServicesHost {
            val own = inner.child(level)
            return Shelf(own, level, this, scope.coroutineContext)
        }

        override fun close() {
            val toClose = synchronized(lock) {
                if (closed) return
                closed = true
                made.values.toList().also { made.clear() }
            }
            // Newest first, since a later service may have been made from an earlier one.
            toClose.asReversed().forEach { if (it is AutoCloseable) it.closeLogged("a module service") }
            scope.cancel()
            inner.close()
        }
    }
}

/**
 * A level's services as the host lays modules' services over its own. A type
 * [reachable] lets through is answered by [inner], the host's own, first. Any other
 * type is looked up among the services modules declared and nowhere else.
 */
@HostApi
class ContributedLevelServices internal constructor(
    /** The host's own services for this level. The host reaches them through [HostAccess.ownServicesOf]. */
    internal val inner: LevelServices,
    private val contributed: (KClass<*>) -> Any?,
    private val reachable: (KClass<*>) -> Boolean,
    /** The same level as a module of an id sees it. */
    internal val viewFor: (String?) -> ContributedLevelServices,
) : LevelServices {

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> find(type: KClass<T>): T? =
        (if (reachable(type)) inner.find(type) else null) ?: contributed(type) as T?

    // A miss on the host's side is the host's own miss, which throws what the contract
    // names. A type the host keeps to itself is missing the way the contract says too.
    override fun <T : Any> get(type: KClass<T>): T =
        find(type) ?: if (reachable(type)) inner.get(type) else throw NoSuchElementException("no ${type.qualifiedName} a module may reach")
}
