package dev.hivens.catalogue

import dev.hivens.catalogue.api.PackListing
import dev.hivens.catalogue.api.PackSourceContribution
import dev.hivens.catalogue.api.PackSources
import dev.hivens.catalogue.api.ProjectListing
import dev.hivens.catalogue.api.ProjectSourceContribution
import dev.hivens.catalogue.api.ProjectSourceEntry
import dev.hivens.catalogue.api.ProjectSources
import dev.hivens.catalogue.api.SourceAbility
import dev.hivens.catalogue.api.SourceView
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.SourceOperation
import dev.hivens.packs.api.SourcePackWork
import dev.hivens.packs.api.operations
import dev.hivens.services.LevelServices
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.ofKind
import java.util.Collections
import java.util.IdentityHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("dev.hivens.catalogue.Sources")

/**
 * Whether [this] is what a source's own code can throw and the catalogue answers by
 * leaving that source out: an exception, or a class the source's module cannot link, a
 * jar built against another launcher say. Cancellation is not a fault, and an error of
 * the virtual machine is not the source's to answer for.
 */
internal val Throwable.isSourceFault: Boolean
    get() = this !is CancellationException && (this is Exception || this is LinkageError)

/** A pack source opened for the app: what answers for it, and whether its search pages. */
class OpenPackSource(val listing: PackListing, val paged: Boolean)

/**
 * The sources the modules brought in, as the catalogue lists, searches and reads from
 * them: every [PackSourceContribution] and [ProjectSourceContribution] in [taken], in the
 * order they came.
 *
 * A source is opened once for the app, the first time it is asked for, with the services
 * its own module sees, which the host hands over with it, and opened again only when its module brings
 * another instance of it, a jar loaded again say, which [generation] counts. A source
 * whose module leaves leaves with it.
 *
 * A source is refused, and logged with the reason, when its id is one the core keeps
 * ([PackOrigin.Reserved]), one a source compiled into the launcher declares from another
 * module ([compiledIn], brought in or not), or one a module before it already brought. A
 * source whose own code throws, an exception or a class its module cannot link, is left
 * out and logged by name, so one broken module does not take the others with it. A source
 * that could not be opened is not opened again, and not logged again, until its module
 * brings another instance of it.
 *
 * What is done to a source's packs beyond listing them is the source's work ([SourcePackWork]),
 * which its listing does, whichever module brought it. A view says what the work holds ([SourceView.abilities]), which is why a
 * source is opened as soon as it is listed.
 */
class SourceShelf(
    private val taken: StateFlow<List<TakenContribution<ModuleContribution>>>,
    scope: CoroutineScope,
    /** What every module compiled into the launcher carries of the source kinds, brought in or not. */
    compiledIn: List<TakenContribution<ModuleContribution>> = emptyList(),
) : PackSources, ProjectSources {
    /** One pack source as read once off its contribution, with what its own module sees. */
    private class Declared(val source: PackSourceContribution, val view: SourceView, val paged: Boolean, val services: LevelServices)

    // Keyed by the contribution itself, so a module loaded again is a new source.
    private val declared = IdentityHashMap<PackSourceContribution, Declared?>()
    private val packs = IdentityHashMap<PackSourceContribution, OpenPackSource>()
    private val projects = IdentityHashMap<ProjectSourceContribution, ProjectListing>()

    /** What each source taken holds of work, read once it is taken. */
    private val abilities = IdentityHashMap<PackSourceContribution, Declared>()

    /** Pack sources whose opening failed, kept until their module brings another instance. */
    private val failed: MutableSet<PackSourceContribution> = Collections.newSetFromMap(IdentityHashMap())

    /** Project sources refused and logged, so each is told of once. */
    private val refusedProjects: MutableSet<ProjectSourceContribution> = Collections.newSetFromMap(IdentityHashMap())

    /** The id each source compiled into the launcher carries, to the module that carries it. */
    private val compiledIds: Map<String, String> = compiledIn.filter { it.item is PackSourceContribution || it.item is ProjectSourceContribution }.mapNotNull { each ->
        guarded("read the id of the source of '${each.moduleId}'") { each.item.id to each.moduleId }
    }.toMap()

    /** Every pack source brought in, as a widget is shown it, as the modules change. */
    val views: StateFlow<List<SourceView>> =
        taken.map { all -> declaredOf(all).map { it.view } }.stateIn(scope, SharingStarted.Eagerly, declaredOf(taken.value).map { it.view })

    private val _generation = MutableStateFlow(0)

    /**
     * Counts the times the sources the modules bring were exchanged for other instances of
     * them: a module brought in, taken away or loaded again. What reads a source reads it
     * again on a change, so nothing goes on reading code its module's loader let go.
     */
    val generation: StateFlow<Int> = _generation.asStateFlow()

    init {
        var last = sourcesIn(taken.value)
        scope.launch {
            taken.collect { all ->
                val now = sourcesIn(all)
                if (now.size != last.size || now.zip(last).any { (a, b) -> a !== b }) {
                    last = now
                    _generation.value += 1
                }
            }
        }
    }

    private fun sourcesIn(all: List<TakenContribution<ModuleContribution>>): List<ModuleContribution> =
        all.map { it.item }.filter { it is PackSourceContribution || it is ProjectSourceContribution }

    /** The pack source with [id], opened, or null where none is brought in, it was refused, or it could not be opened. */
    fun pack(id: String): OpenPackSource? {
        val found = declaredOf(taken.value).firstOrNull { it.view.id == id } ?: return null
        return open(found.source, id, found.view.module, found.paged, found.services)
    }

    /** [source] opened once on [services], or null where it could not be, which is remembered with the instance that failed. */
    private fun open(source: PackSourceContribution, id: String, module: String, paged: Boolean, services: LevelServices): OpenPackSource? = synchronized(packs) {
        packs[source] ?: if (source in failed) {
            null
        } else {
            guarded("open the source '$id' of '$module'") { OpenPackSource(source.open(services), paged) }
                .also { if (it == null) failed += source else packs[source] = it }
        }
    }

    override fun listing(id: String): PackListing? = pack(id)?.listing

    override fun projects(id: String): ProjectListing? = openProjects { it.id == id }.firstOrNull()?.listing

    override fun knowing(type: String): List<ProjectSourceEntry> = openProjects { type in it.types }.sortedByDescending { it.searches }.toList()

    /** The first project source that is searched, for the lists its filters are built from. */
    fun anySearched(): ProjectListing? = openProjects { it.searches }.firstOrNull()?.listing

    /**
     * Whether the project source [id] of [module] is refused, by the rules a pack source is, [first] being the module
     * that brought the id before it. A project is asked of the source it names, so one that took another's id would
     * answer for its projects.
     */
    private fun refuses(source: ProjectSourceContribution, id: String, module: String, first: String?): Boolean {
        val why = when {
            PackOrigin(id) in PackOrigin.Reserved -> "the launcher keeps it for itself"
            compiledIds[id].let { it != null && it != module } -> "the module '${compiledIds[id]}' compiled into the launcher declares it"
            first != null -> "the module '$first' brought it first"
            else -> return false
        }
        if (synchronized(refusedProjects) { refusedProjects.add(source) }) {
            log.warn("The module '{}' brings a project source with the id '{}', and it is left out: {}", module, id, why)
        }
        return true
    }

    /** The project sources brought in that [matches] takes, each opened once, in the order they came. */
    private fun openProjects(matches: (ProjectSourceContribution) -> Boolean): Sequence<ProjectSourceEntry> = sequence {
        val firstBy = HashMap<String, String>()
        for (each in taken.value.ofKind<ProjectSourceContribution>()) {
            val source = each.item
            val id = guarded("read the project source of '${each.moduleId}'") { source.id } ?: continue
            if (refuses(source, id, each.moduleId, firstBy.put(id, firstBy[id] ?: each.moduleId))) continue
            val searches = guarded("read the project source of '${each.moduleId}'") { if (matches(source)) source.searches else null } ?: continue
            val opened = synchronized(projects) {
                projects[source] ?: guarded("open the project source '$id' of '${each.moduleId}'") { source.open(each.services) }
                    ?.also { projects[source] = it }
            }
            opened?.let { yield(ProjectSourceEntry(id, searches, it)) }
        }
    }

    /**
     * The pack sources in [all] as they declare themselves, the first of each id, read once
     * per contribution, and none the rules above refuse. What a module that left brought is
     * let go here, so the shelf does not hold on to the code of a jar the module list has
     * closed.
     */
    private fun declaredOf(all: List<TakenContribution<ModuleContribution>>): List<Declared> {
        val present = all.map { it.item }
        synchronized(declared) { declared.keys.retainAll { kept -> present.any { it === kept } } }
        synchronized(packs) {
            packs.keys.retainAll { kept -> present.any { it === kept } }
            failed.retainAll { kept -> present.any { it === kept } }
        }
        synchronized(projects) { projects.keys.retainAll { kept -> present.any { it === kept } } }
        synchronized(refusedProjects) { refusedProjects.retainAll { kept -> present.any { it === kept } } }
        synchronized(abilities) { abilities.keys.retainAll { kept -> present.any { it === kept } } }
        val firstBy = HashMap<String, String>()
        return all.ofKind<PackSourceContribution>().mapNotNull { taken ->
            val one = synchronized(declared) {
                if (declared.containsKey(taken.item)) declared[taken.item] else declare(taken).also { declared[taken.item] = it }
            } ?: return@mapNotNull null
            val id = one.view.id
            val first = firstBy[id]
            if (first != null) {
                log.warn("The modules '{}' and '{}' both bring a source with the id '{}', the one from '{}' is left out", first, one.view.module, id, one.view.module)
                return@mapNotNull null
            }
            firstBy[id] = one.view.module
            withAbilities(one)
        }
    }

    private fun declare(taken: TakenContribution<PackSourceContribution>): Declared? = guarded("read the source of '${taken.moduleId}'") {
        val source = taken.item
        val id = source.id
        if (PackOrigin(id) in PackOrigin.Reserved) {
            log.warn("The module '{}' brings a source with the id '{}', which the launcher keeps for itself, and it is left out", taken.moduleId, id)
            return@guarded null
        }
        val claimedBy = compiledIds[id]
        if (claimedBy != null && claimedBy != taken.moduleId) {
            log.warn("The module '{}' brings a source with the id '{}', which the module '{}' compiled into the launcher declares, and it is left out", taken.moduleId, id, claimedBy)
            return@guarded null
        }
        val paged = source.paged
        Declared(
            source = source,
            view = SourceView(
                id = id,
                module = taken.moduleId,
                label = source.label,
                icon = source.icon,
                filters = source.filters,
                packType = source.packType,
                place = source.place,
            ),
            paged = paged,
            services = taken.services,
        )
    }

    /**
     * [one] with what its work holds on its view ([SourceView.abilities]), which is read by opening it: so a source is
     * opened as soon as it is listed, and one refused, for an id another brought first say, is never opened.
     */
    private fun withAbilities(one: Declared): Declared = synchronized(abilities) {
        abilities.getOrPut(one.source) {
            val work = open(one.source, one.view.id, one.view.module, one.paged, one.services)?.listing as? SourcePackWork
            Declared(one.source, one.view.copy(abilities = work?.operations.orEmpty().mapTo(LinkedHashSet()) { it.ability }), one.paged, one.services)
        }
    }

    private inline fun <T> guarded(what: String, block: () -> T?): T? = try {
        block()
    } catch (e: Throwable) {
        if (!e.isSourceFault) throw e
        log.warn("Could not {}, and it is left out", what, e)
        null
    }
}

/** The same operation as the catalogue names it to a widget. */
private val SourceOperation.ability: SourceAbility
    get() = when (this) {
        SourceOperation.Install -> SourceAbility.Install
        SourceOperation.Update -> SourceAbility.Update
        SourceOperation.Reattach -> SourceAbility.Reattach
        SourceOperation.Repair -> SourceAbility.Repair
    }
