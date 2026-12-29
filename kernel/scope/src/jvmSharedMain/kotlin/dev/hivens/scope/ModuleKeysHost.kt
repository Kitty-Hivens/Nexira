package dev.hivens.scope


import dev.hivens.services.get
import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import dev.hivens.services.HostApi
import dev.hivens.services.SettingsChange
import dev.hivens.services.ContributedServices
import dev.hivens.services.LevelServices
import dev.hivens.services.Offer
import dev.hivens.services.ServiceContext
import dev.hivens.services.SettingsDomain
import dev.hivens.services.SettingsStores
import org.slf4j.LoggerFactory
import kotlin.reflect.KClass

private val log = LoggerFactory.getLogger("dev.hivens.widget.api.ModuleKeysHost")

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
    sources: SourceRegistry,
    commands: CommandRegistry,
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
    sources: SourceRegistry,
    commands: CommandRegistry,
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

    class DeclaredSource(val key: SourceKey<*>, val sample: (() -> Any?)?, val factory: SourceFactory<*>)
    class DeclaredCommand(val key: CommandKey<*>, val factory: CommandFactory<*>)
    class DeclaredService(val level: ScopeLevel, val offer: Offer, val make: (ServiceContext) -> Any)

    val sources = LinkedHashMap<String, DeclaredSource>()
    val commands = LinkedHashMap<String, DeclaredCommand>()
    val ownedSources = LinkedHashMap<String, Pair<SourceKey<*>, (() -> Any?)?>>()
    val ownedCommands = LinkedHashMap<String, CommandKey<*>>()
    val services = LinkedHashMap<KClass<*>, DeclaredService>()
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
        sources[key.id] = DeclaredSource(key, sample, factory)
    }

    override fun <P> command(key: CommandKey<P>, factory: CommandFactory<P>) {
        if (takenCommand(key.id)) return flaw("it declares the command '${key.id}' twice")
        commands[key.id] = DeclaredCommand(key, factory)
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

    override fun <T : Any> service(level: ScopeLevel, type: KClass<T>, make: (ServiceContext) -> T) = service(level, type, Offer.Dependents, make)

    override fun <T : Any> service(level: ScopeLevel, type: KClass<T>, offer: Offer, make: (ServiceContext) -> T) {
        if (type in services) return flaw("it declares the service ${type.qualifiedName} twice")
        services[type] = DeclaredService(level, offer, make)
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
        sources: SourceRegistry,
        commands: CommandRegistry,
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
        sources: SourceRegistry,
        commands: CommandRegistry,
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
            services.declare(declared.level, type as KClass<Any>, moduleId, declared.offer) { context ->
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
private fun LevelContext.forModule(moduleId: String, services: ContributedServices): LevelContext =
    ModuleContext(this, services.moduleViewOf((this as? HostLevelContext)?.hostServices, this.services, moduleId))

private class ModuleContext(private val inner: LevelContext, override val services: LevelServices) : LevelContext by inner
