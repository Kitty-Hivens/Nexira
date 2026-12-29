package dev.hivens.module.api


import dev.hivens.services.LevelServices
import kotlinx.coroutines.flow.StateFlow
import kotlin.reflect.KClass

/**
 * A contribution of a kind a module takes, with the module that brought it and what that module sees, which is what
 * the contribution is opened with: its code runs on its own module's rights, not on those of the module taking it.
 * The module's id is also the namespace what the contribution declares for a person to read is looked up in.
 *
 * [moduleName] is what the person knows the module by, a key into its words or the name itself.
 * [services] are the app level's services as [moduleId] sees them, its own settings domains and no other module's.
 * [boot] is that module's boot context before the host is up, and null once it is.
 */
class TakenContribution<out T : ModuleContribution>(
    val moduleId: String,
    val item: T,
    val services: LevelServices = NoServices,
    val boot: BootContext? = null,
    val moduleName: String = moduleId,
) {
    operator fun component1(): String = moduleId

    operator fun component2(): T = item
}

/** Services that answer nothing, for a contribution handed over with nothing to open it on. */
object NoServices : LevelServices {
    override fun <T : Any> find(type: KClass<T>): T? = null

    override fun <T : Any> get(type: KClass<T>): T = throw NoSuchElementException("no ${type.qualifiedName} here")
}

/**
 * What the modules brought in contribute of the kinds the module reading it takes
 * ([CompiledModule.contributionKinds]), as it changes: the contributions of every compiled
 * module, then those of every jar switched on, in the order they load.
 * A jar switched off, loaded again or taken away changes it.
 *
 * A service the host offers every module alike, each its own: a module finds here the kinds
 * it takes and no other, and a widget, which takes none, finds nothing. The module makes of
 * them what its API says. Nothing registers into it: a module is in it by carrying the
 * contribution, and out of it by not being brought in.
 */
interface TakenContributions {
    val all: StateFlow<List<TakenContribution<ModuleContribution>>>

    /**
     * What the modules compiled into the build carry of these kinds, for a module that has to
     * keep a jar from taking the place of one of them: a jar's source declaring the id a
     * compiled-in source carries, say. Empty by default.
     */
    val compiledIn: List<TakenContribution<ModuleContribution>> get() = emptyList()
}

/** The contributions of kind [T] among these, in the same order, each with what its module sees. */
inline fun <reified T : ModuleContribution> List<TakenContribution<ModuleContribution>>.ofKind(): List<TakenContribution<T>> =
    mapNotNull { taken -> (taken.item as? T)?.let { TakenContribution(taken.moduleId, it, taken.services, taken.boot, taken.moduleName) } }
