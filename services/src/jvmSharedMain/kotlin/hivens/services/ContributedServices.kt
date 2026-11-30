package hivens.services

import hivens.widget.model.ScopeLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.slf4j.LoggerFactory
import kotlin.coroutines.CoroutineContext
import kotlin.reflect.KClass

private val log = LoggerFactory.getLogger("hivens.services.ContributedServices")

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
 *
 * The host declares its own services here too, under [host], its node in the module graph, by the same rule: each
 * with its [Offer], made lazily and closed with its level, and made from the host's view of the level, since the host
 * is the host. Where it declares all of them, it lays them over [NoServices].
 */
@HostApi
class ContributedServices(
    /** The id the host declares its own services under, null where it declares none. */
    private val host: String? = null,
) {

    private class Declared(
        val level: ScopeLevel,
        val owner: String,
        val offer: Offer,
        val eager: Boolean,
        val close: ((Any) -> Unit)?,
        val make: (ServiceContext) -> Any,
    )

    // In the order declared, which is the order the eager ones are made in at start.
    private val declared = LinkedHashMap<KClass<*>, Declared>()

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

    /**
     * What [declaration] of [type] is offered to: what it was declared with, or for one of the host's own, what [expose]
     * and [exposeUnder] said of its type, which is where the host lists what it offers.
     */
    private fun offerOf(type: KClass<*>, declaration: Declared): Offer {
        if (declaration.owner != host) return declaration.offer
        return synchronized(declared) {
            when (type) {
                in exposed -> Offer.Everyone
                in exposedUnder -> Offer.Under(exposedUnder.getValue(type))
                else -> declaration.offer
            }
        }
    }

    /** Whether [reader], a module or null for a widget, sees the service [declaration] of [type] declared. */
    private fun sees(reader: String?, type: KClass<*>, declaration: Declared): Boolean {
        if (reader == declaration.owner) return true
        val (wanted, provider) = synchronized(declared) { dependsOn to providerOf }
        return when (val offer = offerOf(type, declaration)) {
            Offer.Everyone -> true
            Offer.Owner -> false
            is Offer.Under -> reader != null && offer.api in wanted(reader)
            Offer.Dependents -> reader != null && wanted(reader).any { it == declaration.owner || provider(it) == declaration.owner }
        }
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
                requireNotAModule(type)
                exposedUnder[type] = api
            }
        }
    }

    /** Refuses to offer [type] as the host's where a module declared it. */
    private fun requireNotAModule(type: KClass<*>) {
        val owner = declared[type]?.owner ?: return
        require(owner == host) { "the service ${type.qualifiedName} is declared by '$owner', so the host cannot offer it too" }
    }

    /** Whether the host offers a service of [type] of its own, which no module may then declare. */
    fun offersItself(type: KClass<*>): Boolean = synchronized(declared) { type in exposed || type in exposedUnder || type in exposedPerModule }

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

    /**
     * Declares [type] as made by [make] once per level of kind [level], on behalf of module [owner], read by whom [offer]
     * names besides [owner]. An [eager] one is made by [start], before anything asks for it, and is declared for the app
     * level only. [close] is what closes it with its level, where closing it is more than [AutoCloseable.close] or it is
     * no [AutoCloseable].
     */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> declare(
        level: ScopeLevel,
        type: KClass<T>,
        owner: String,
        offer: Offer = Offer.Dependents,
        eager: Boolean = false,
        close: ((T) -> Unit)? = null,
        make: (ServiceContext) -> T,
    ) {
        require(!eager || level == ScopeLevel.App) { "the service ${type.qualifiedName} is made at start, which only an app service can be" }
        synchronized(declared) {
            require(type !in declared) { "the service ${type.qualifiedName} is already declared by '${declared.getValue(type).owner}'" }
            // The host offers its own declared services through expose and exposeUnder, so only a module is refused here.
            require(owner == host || (type !in exposed && type !in exposedUnder)) { "the host offers the service ${type.qualifiedName} itself" }
            require(type !in exposedPerModule) { "the host makes the service ${type.qualifiedName} for each module itself" }
            declared[type] = Declared(level, owner, offer, eager, close as ((Any) -> Unit)?, make)
        }
    }

    /**
     * Makes every service declared [eager] at the app level [app], a handle [host] made, in the order they were
     * declared: what runs from the start whether anything asks for it, a collector that must hear the first event say.
     * A maker that fails stops the start and is thrown, naming its type.
     */
    fun start(app: LevelServicesHost) {
        val shelf = app as? Shelf ?: throw IllegalArgumentException("not a level these services were laid over")
        val eager = synchronized(declared) { declared.filterValues { it.eager }.keys.toList() }
        eager.forEach { type ->
            try {
                shelf.hostServices.find(type)
            } catch (e: Exception) {
                throw IllegalStateException("the service ${type.qualifiedName}, made at start, failed: ${e.message ?: e.javaClass.simpleName}", e)
            }
        }
    }

    /** Every service declared, by type, with the kind of level it is made for: for a host's check that each can be made. */
    fun declaredLevels(): Map<KClass<*>, ScopeLevel> = synchronized(declared) { declared.mapValues { it.value.level } }

    /**
     * Offers the host's own service of [type] to every module alike through `services`, one it keeps beside these or
     * one it declared here. A type left off this list is the host's alone, whatever a module asks.
     */
    fun expose(type: KClass<*>) {
        synchronized(declared) {
            requireNotAModule(type)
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
    private fun offeredTo(host: LevelServices, fallback: LevelServices, moduleId: String): LevelServices =
        (host as? ContributedLevelServices)?.viewFor?.invoke(moduleId)?.let { PerModule(it, moduleId) } ?: PerModule(fallback, moduleId)

    private inner class PerModule(private val inner: LevelServices, private val moduleId: String) : LevelServices {
        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> find(type: KClass<T>): T? = perModule(type)?.let { it(moduleId) as T } ?: inner.find(type)

        override fun <T : Any> get(type: KClass<T>): T = find(type) ?: inner.get(type)
    }

    /**
     * A level's services as the module [moduleId] sees them where one of its factories runs: the level whose host view
     * is [host], or the level's plain [services] where it shows the host none, without its host view, with what is
     * offered to the module alone, and in place of the host's [SettingsStores] one that answers only the domains the
     * module declared.
     */
    fun moduleViewOf(host: LevelServices?, services: LevelServices, moduleId: String): LevelServices =
        WithStores(offeredTo(host ?: services, services, moduleId), host?.let { OwnedStores.of(it, moduleId, this) })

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

    /** The app level's handle where every service is declared here, the host's own among them. See [host]. */
    fun host(context: CoroutineContext = Dispatchers.Default): LevelServicesHost = host(NoServices, context)

    /** One level's handle: the host's services for it and the declared services made for it. */
    private inner class Shelf(
        private val inner: LevelServicesHost,
        private val level: ScopeLevel,
        private val parent: Shelf?,
        context: CoroutineContext,
    ) : LevelServicesHost {

        private val job = SupervisorJob(context[Job])
        private val scope = CoroutineScope(context.minusKey(Job) + job)
        private val made = LinkedHashMap<KClass<*>, Made>()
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
            override val services: LevelServices = if (declaration.owner == host) hostServices else moduleView(declaration.owner)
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
            if (!host && !sees(reader, type, declaration)) return null
            standInFor(type)?.let { return it }
            if (declaration.level != level) return parent?.contributed(type, reader, host)
            val gate = synchronized(lock) {
                if (closed) return null
                made[type]?.let { return it.value }
                gates.getOrPut(type) { Gate() }
            }
            synchronized(gate) {
                synchronized(lock) {
                    if (closed) return null
                    made[type]?.let { return it.value }
                }
                check(!gate.making) { "the maker of ${type.simpleName} asks for its own service" }
                gate.making = true
                val fresh = try {
                    declaration.make(contextFor(declaration))
                } finally {
                    gate.making = false
                }
                val kept = synchronized(lock) {
                    if (closed) null else fresh.also { made[type] = Made(it, declaration.close) }
                }
                if (kept == null) Made(fresh, declaration.close).closeLogged("a ${type.simpleName} made as its level closed")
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
            toClose.asReversed().forEach { it.closeLogged("a declared service") }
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
    /** The host's own services for this level, which only the host reaches. */
    val own: LevelServices,
    private val contributed: (KClass<*>) -> Any?,
    private val reachable: (KClass<*>) -> Boolean,
    /** The same level as a module of an id sees it. */
    internal val viewFor: (String?) -> ContributedLevelServices,
) : LevelServices {

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> find(type: KClass<T>): T? =
        (if (reachable(type)) own.find(type) else null) ?: contributed(type) as T?

    // A miss on the host's side is the host's own miss, which throws what the contract
    // names. A type the host keeps to itself is missing the way the contract says too.
    override fun <T : Any> get(type: KClass<T>): T =
        find(type) ?: if (reachable(type)) own.get(type) else throw NoSuchElementException("no ${type.qualifiedName} a module may reach")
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
        /** The stores the host keeps at the level whose host view is [host], held to [owner]'s domains, or null where it keeps none. */
        fun of(host: LevelServices, owner: String, services: ContributedServices): SettingsStores? =
            host.find(SettingsStores::class)?.let { OwnedStores(it, owner, services) }
    }
}

/** A service made at a level, with what closes it. */
private class Made(val value: Any, private val close: ((Any) -> Unit)?) {
    /** Closes [value] its declared way, or as an [AutoCloseable], logging what it throws so the rest still close. */
    fun closeLogged(what: String) {
        val close = close
        if (close == null) {
            (value as? AutoCloseable)?.closeLogged(what)
            return
        }
        try {
            close(value)
        } catch (e: Exception) {
            log.error("Closing {} failed", what, e)
        }
    }
}

/**
 * Who reads a declared service besides the module that declared it. A widget reads a service only where it is offered
 * to [Everyone].
 */
sealed interface Offer {
    /** The modules that declared they depend on the one that declared it, by its id or an API it provides. A module's service is offered so. */
    data object Dependents : Offer

    /** Every module and every widget alike. */
    data object Everyone : Offer

    /** The modules that declared they depend on the API [api], a host API say, and no other. */
    data class Under(val api: String) : Offer

    /** The module that declared it alone. */
    data object Owner : Offer
}

/** A level's own services where the host keeps none apart from those declared in [ContributedServices]. */
@HostApi
object NoServices : LevelServicesHost {
    override val services: LevelServices = object : LevelServices {
        override fun <T : Any> find(type: KClass<T>): T? = null

        override fun <T : Any> get(type: KClass<T>): T = throw NoSuchElementException("no ${type.qualifiedName} at this level")
    }

    override fun child(level: ScopeLevel): LevelServicesHost = this

    override fun close() = Unit
}

/** Closes this, logging what it throws rather than passing it on, so the rest still close. */
private fun AutoCloseable.closeLogged(what: String) {
    try {
        close()
    } catch (e: Exception) {
        log.error("Closing {} failed", what, e)
    }
}
