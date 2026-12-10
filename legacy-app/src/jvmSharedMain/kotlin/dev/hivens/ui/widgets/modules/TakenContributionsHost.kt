package dev.hivens.ui.widgets.modules

import dev.hivens.module.api.BootContext
import dev.hivens.module.api.CompiledModule
import dev.hivens.services.LevelServices
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.NoServices
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.TakenContributions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.slf4j.LoggerFactory
import kotlin.reflect.KClass

private val log = LoggerFactory.getLogger("TakenContributions")

/**
 * What [read] answers, module code read where nothing above catches: outside the per-module guards, in a
 * pass over every module at once. A module whose own list throws is left out of it, named in the log, and
 * [otherwise] stands in for what it would have said, so the others still reach whoever takes them.
 */
private fun <T> readOf(moduleId: String, what: String, otherwise: T, read: () -> T): T =
    try {
        read()
    } catch (e: Throwable) {
        if (e is VirtualMachineError) throw e
        log.warn("The module '{}' could not be read for its {}, and contributes none", moduleId, what, e)
        otherwise
    }

/**
 * What the modules brought in contribute of the kinds [compiled] take, as the host keeps it: the contributions of
 * every compiled module in [brought], the ones the document names and the ones brought in since, in the build's order,
 * then those of every jar [jars] carries, in the order they loaded. Each carries what its own module sees, [viewOf]
 * its id, which it is opened with.
 *
 * A compiled module's key contributions are the host's own business and never in it, and neither is anything of a
 * kind no compiled module takes. What every compiled module carries, brought in or not, is handed over beside it as
 * [TakenContributions.compiledIn]. A module is handed only the kinds it takes, see [forModule].
 */
internal class HostTakenContributions(
    brought: StateFlow<Set<String>>,
    private val compiled: List<CompiledModule>,
    jars: StateFlow<WidgetModules.Snapshot>,
    scope: CoroutineScope,
    viewOf: (moduleId: String) -> LevelServices,
) : TakenContributions {
    private val kinds = takenKinds(compiled)
    private val views = HashMap<String, LevelServices>()
    private val view: (String) -> LevelServices = { id -> synchronized(views) { views.getOrPut(id) { LazyView { viewOf(id) } } } }
    private val everyCompiled = compiledTaken(compiled, kinds) { id -> view(id) to null }

    private fun all(snapshot: WidgetModules.Snapshot, ids: Set<String>): List<TakenContribution<ModuleContribution>> =
        everyCompiled.filter { it.moduleId in ids } +
            snapshot.contributions.filter { item -> kinds.any { it.isInstance(item.item) } }.map { TakenContribution(it.moduleId, it.item, view(it.moduleId)) }

    override val all: StateFlow<List<TakenContribution<ModuleContribution>>> =
        combine(jars, brought, ::all).stateIn(scope, SharingStarted.Eagerly, all(jars.value, brought.value))

    override val compiledIn: List<TakenContribution<ModuleContribution>> = everyCompiled

    private val perModule = HashMap<String, TakenContributions>()

    /** What the module [moduleId] is handed: the kinds it takes and no other, nothing at all for one that takes none. */
    fun forModule(moduleId: String, scope: CoroutineScope): TakenContributions = synchronized(perModule) {
        perModule.getOrPut(moduleId) { only(this, kindsOf(compiled, moduleId), scope) }
    }
}

/**
 * What the host hands over before it is up, when no jar is loaded yet: the compiled modules of [named] alone, fixed,
 * each contribution carrying its own module's boot context, [bootOf] its id.
 */
internal fun bootTakenContributions(
    named: Set<String>,
    compiled: List<CompiledModule>,
    bootOf: (moduleId: String) -> BootContext?,
): TakenContributions {
    val everyCompiled = compiledTaken(compiled, takenKinds(compiled)) { id -> NoServices to bootOf(id) }
    val fromCompiled = MutableStateFlow(everyCompiled.filter { it.moduleId in named }).asStateFlow()
    return object : TakenContributions {
        override val all: StateFlow<List<TakenContribution<ModuleContribution>>> = fromCompiled
        override val compiledIn: List<TakenContribution<ModuleContribution>> = everyCompiled
    }
}

/** Fixed [taken], before the host is up, as a module that takes [kinds] is handed it: those kinds and no other. */
internal fun onlyFixed(taken: TakenContributions, kinds: List<Class<out ModuleContribution>>): TakenContributions {
    fun of(list: List<TakenContribution<ModuleContribution>>) = list.filter { item -> kinds.any { it.isInstance(item.item) } }
    return object : TakenContributions {
        override val all: StateFlow<List<TakenContribution<ModuleContribution>>> = MutableStateFlow(of(taken.all.value)).asStateFlow()
        override val compiledIn: List<TakenContribution<ModuleContribution>> = of(taken.compiledIn)
    }
}

/** [taken] as a module that takes [kinds] is handed it: those kinds and no other. */
internal fun only(taken: TakenContributions, kinds: List<Class<out ModuleContribution>>, scope: CoroutineScope): TakenContributions {
    fun of(list: List<TakenContribution<ModuleContribution>>) = list.filter { item -> kinds.any { it.isInstance(item.item) } }
    return object : TakenContributions {
        override val all: StateFlow<List<TakenContribution<ModuleContribution>>> =
            taken.all.map(::of).stateIn(scope, SharingStarted.Eagerly, of(taken.all.value))
        override val compiledIn: List<TakenContribution<ModuleContribution>> = of(taken.compiledIn)
    }
}

/** The kinds the module [moduleId] of [compiled] takes, none for a module that is not one of them. */
internal fun kindsOf(compiled: List<CompiledModule>, moduleId: String): List<Class<out ModuleContribution>> =
    compiled.firstOrNull { it.id == moduleId }?.let { module -> readOf(moduleId, "kinds", emptyList()) { module.contributionKinds } }.orEmpty()

private fun takenKinds(compiled: List<CompiledModule>): List<Class<out ModuleContribution>> =
    compiled.flatMap { module -> readOf(module.id, "kinds", emptyList()) { module.contributionKinds } }.distinct()

/** What every module of [compiled] carries of [kinds], in the build's order, each with what [opened] answers for its module. */
private fun compiledTaken(
    compiled: List<CompiledModule>,
    kinds: List<Class<out ModuleContribution>>,
    opened: (moduleId: String) -> Pair<LevelServices, BootContext?>,
): List<TakenContribution<ModuleContribution>> =
    compiled.flatMap { module ->
        val (services, boot) = opened(module.id)
        readOf(module.id, "contributions", emptyList<ModuleContribution>()) { module.contributions }
            .filter { item -> kinds.any { it.isInstance(item) } }
            .map { TakenContribution(module.id, it, services, boot) }
    }

/** A module's view, made the first time it is asked, once the levels it is a view of exist. */
private class LazyView(make: () -> LevelServices) : LevelServices {
    private val inner by lazy(make)

    override fun <T : Any> find(type: KClass<T>): T? = inner.find(type)

    override fun <T : Any> get(type: KClass<T>): T = inner.get(type)
}
