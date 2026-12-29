package dev.hivens.launch.runtime.loader

import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.launch.api.loader.LoaderContribution
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.ofKind
import dev.hivens.services.LevelServices
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.slf4j.LoggerFactory
import java.util.Collections
import java.util.IdentityHashMap

private val log = LoggerFactory.getLogger("dev.hivens.launch.Loaders")

/**
 * The mod loaders the modules brought in, as a launch reaches them: every [LoaderContribution] in [taken], in the
 * order they came.
 *
 * A loader is opened once for the app, the first time a launch needs it, with the services its own module sees,
 * which the host hands over with it, and with [setupFor] its name, which is what the launch offers it to read its
 * upstream and keep what it read. A loader whose module leaves leaves with it, and one whose module is loaded
 * again is opened again.
 *
 * A loader is refused, and logged with the reason, when the name is one a loader compiled into the launcher
 * brings ([compiledIn], brought in or not) and the module bringing it is not that one, and when another module
 * already brought the same name for the same Minecraft version, where the first brought in wins. A loader whose
 * own code throws, an exception or a class its module cannot link, is left out and logged by name, so one broken
 * module does not take the others with it. One that could not be opened is not opened again, and not logged
 * again, until its module brings another instance of it.
 */
class LoaderShelf(
    private val taken: StateFlow<List<TakenContribution<ModuleContribution>>>,
    /** What one loader is opened with, by the id its contribution carries, which is what it keeps its own files under. */
    private val setupFor: (contributionId: String) -> LoaderSetup,
    /** What every module compiled into the launcher carries of the loader kind, brought in or not. */
    compiledIn: List<TakenContribution<ModuleContribution>> = emptyList(),
) : LoadersBrought {

    private val opened = IdentityHashMap<LoaderContribution, LoaderResolver>()

    /** Loaders whose opening failed, kept until their module brings another instance. */
    private val failed: MutableSet<LoaderContribution> = Collections.newSetFromMap(IdentityHashMap())

    /** The name each loader compiled into the launcher brings, to the module that brings it. */
    private val compiledNames: Map<String, String> = compiledIn.ofKind<LoaderContribution>().mapNotNull { each ->
        guarded("read the loader of '${each.moduleId}'") { each.item.loader.trim().lowercase() to each.moduleId }
    }.toMap()

    /**
     * What installs [loader] for [mcVersion], opened, or null where no module brings it, none that does serves
     * this Minecraft version, or it could not be opened.
     */
    override fun resolver(loader: String, mcVersion: String): LoaderResolver? {
        val found = find(loader, mcVersion) ?: return null
        return open(found.item, loader.trim().lowercase(), found.moduleId, found.services)
    }

    override fun contribution(loader: String, mcVersion: String): LoaderContribution? = find(loader, mcVersion)?.item

    /** The one contribution that answers for [loader] on [mcVersion], the others left out and logged. */
    private fun find(loader: String, mcVersion: String): TakenContribution<LoaderContribution>? {
        val name = loader.trim().lowercase()
        val all = taken.value
        letGo(all)
        val brought = all.ofKind<LoaderContribution>()
            .filter { each ->
                guarded("read the loader of '${each.moduleId}'") {
                    each.item.loader.trim().lowercase() == name && each.item.serves(mcVersion)
                } == true
            }
            .filter { each ->
                val claimedBy = compiledNames[name]
                val claimed = claimedBy != null && claimedBy != each.moduleId
                if (claimed) {
                    log.warn(
                        "The module '{}' brings the loader '{}', which the module '{}' compiled into the launcher brings, and it is left out",
                        each.moduleId, name, claimedBy,
                    )
                }
                !claimed
            }
        brought.drop(1).forEach { each ->
            log.warn(
                "The modules '{}' and '{}' both bring the loader '{}' for Minecraft {}, and the one from '{}' is left out",
                brought.first().moduleId, each.moduleId, name, mcVersion, each.moduleId,
            )
        }
        return brought.firstOrNull()
    }

    /**
     * The loaders a person can pick for [mcVersion], by [LoaderContribution.rank], each named by the
     * module that brought it so whoever shows one looks its label up in that module's words. Nothing is opened
     * to answer this: a declaration is read, and a loader whose declaration cannot be read is left out.
     */
    override fun choices(mcVersion: String): List<LoaderChoice> = listed { it.serves(mcVersion) }

    override fun all(): List<LoaderChoice> = listed { true }

    /** [all] as it changes with the modules, for as long as [scope] lives. */
    fun watched(scope: CoroutineScope): StateFlow<List<LoaderChoice>> =
        taken.map { all() }.stateIn(scope, SharingStarted.Eagerly, all())

    private fun listed(which: (LoaderContribution) -> Boolean): List<LoaderChoice> {
        val all = taken.value
        letGo(all)
        val seen = HashSet<String>()
        val ranked = all.ofKind<LoaderContribution>().sortedBy { each -> guarded("read the rank of the loader of '${each.moduleId}'") { each.item.rank } ?: Int.MAX_VALUE }
        return ranked.mapNotNull { each ->
            guarded("read the loader of '${each.moduleId}'") {
                val name = each.item.loader.trim().lowercase()
                if (!which(each.item)) return@guarded null
                val claimedBy = compiledNames[name]
                if (claimedBy != null && claimedBy != each.moduleId) return@guarded null
                if (!seen.add(name)) return@guarded null
                LoaderChoice(
                    loader = name,
                    label = each.item.label,
                    brought = each.moduleId,
                    needsVersion = each.item.needsVersion,
                    alsoCalled = each.item.alsoCalled,
                    look = each.item.look,
                )
            }
        }
    }

    /** [item] opened once, or null where it could not be, which is remembered with the instance that failed. */
    private fun open(
        item: LoaderContribution,
        loader: String,
        module: String,
        services: LevelServices,
    ): LoaderResolver? = synchronized(opened) {
        opened[item] ?: if (item in failed) {
            null
        } else {
            guarded("open the loader '$loader' of '$module'") { item.open(services, setupFor(item.id)) }
                .also { if (it == null) failed += item else opened[item] = it }
        }
    }

    /**
     * Lets go of what a module that left brought, so the shelf does not hold on to the code of a jar the module
     * list has closed.
     */
    private fun letGo(all: List<TakenContribution<ModuleContribution>>) {
        val present = all.map { it.item }
        synchronized(opened) {
            opened.keys.retainAll { kept -> present.any { it === kept } }
            failed.retainAll { kept -> present.any { it === kept } }
        }
    }
}

private inline fun <T> guarded(what: String, block: () -> T?): T? = try {
    block()
} catch (e: Throwable) {
    if (e is CancellationException || !(e is Exception || e is LinkageError)) throw e
    log.warn("Could not {}, and it is left out", what, e)
    null
}
