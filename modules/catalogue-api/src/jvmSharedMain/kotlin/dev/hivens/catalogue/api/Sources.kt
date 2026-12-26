package dev.hivens.catalogue.api

import dev.hivens.services.LevelServices
import dev.hivens.module.api.ModuleContribution
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.nio.file.Path

/**
 * A source of packs: what the catalogue lists packs from, shows a pack's page of and
 * reads a pack's builds from. One per source, brought by the module that knows it.
 *
 * [id] is the source's id, the string every pack record from it carries, so it never
 * changes: the library finds a pack's source by it, and a pack whose source module is
 * not brought in keeps it and says that its source is missing. The catalogue refuses an
 * id the core keeps for itself (`Local`, `Smartycraft`, `Unknown`), one a source compiled
 * into the launcher declares, and one another module already brought. [label] is the source's
 * name and every label in [filters] a key, all looked up in the words of the module that
 * brings the source.
 *
 * Carried like any other contribution: a jar lists it as a service under this
 * interface's name, `META-INF/services/dev.hivens.catalogue.api.PackSourceContribution`, and names
 * [CatalogueApi.ID] in its manifest's `Nexira-Module-Requires`, without which it cannot
 * see this interface. A module compiled into the launcher lists it among its
 * contributions. The catalogue takes every one the modules brought in carry, and
 * nothing else registers a source.
 */
interface PackSourceContribution : ModuleContribution {
    val icon: SourceIcon? get() = null

    /**
     * What the source is called in a sentence, a key into its module's words: a switch says `Hivens`, and a sentence says
     * that the Hivens mirror is not answering. [label] where one name does for both.
     */
    val place: String get() = label

    /**
     * Whether [PackListing.search] honours its page. False for a source that answers
     * with its whole listing whatever page is asked, where one answer is the entire list
     * and a later one replaces it rather than adding to it.
     */
    val paged: Boolean get() = true

    /** The ways the source splits its own list, which Browse offers while it lists this source. */
    val filters: List<SourceFilter> get() = emptyList()

    /**
     * The catalogue project type the source's packs are searched as ([ProjectTypes]),
     * where a project search lists them ([ProjectSourceContribution]) and its filters,
     * sorts and tags apply. Null lists them through [PackListing.search].
     */
    val packType: String? get() = null

    /**
     * What answers for the source, made once for the app. [services] are the app level's
     * services as the module that brings the source sees them: what that module declared
     * it depends on, the host's APIs among it, and its own settings domains. A source that
     * needs more of the launcher than that declares a service of its own through its key
     * contribution and reads it here. A module loaded again is opened again, and whatever
     * read the old listing reads the new one.
     */
    fun open(services: LevelServices): PackListing
}

/**
 * The pack sources the catalogue lists from, as a module installs from them: each opened
 * once, the one the catalogue reads, and only those it took. A source it refused, for a
 * reserved id, an id another module already brought or a declaration that could not be
 * read, is not here either. A service of the catalogue module's, so a module that does not
 * depend on the catalogue API has none.
 */
interface PackSources {
    /** What answers for the source with [id], or null where the catalogue lists no such source. */
    fun listing(id: String): PackListing?
}

/** What a [PackSourceContribution] answers. Every answer is in the catalogue's plain values. */
interface PackListing {
    /**
     * One page of the source's packs for [query], [page] counted from zero. A source
     * with no query of its own filters its listing. A blank [query] lists everything.
     */
    suspend fun search(query: String, page: Int = 0): List<CatalogueCard>

    /**
     * [search] as a stream: a kept answer at once and the fresh one behind it, or, for a
     * source that is watched, every change as it comes. The catalogue collects it only
     * while somebody is shown the list. The default is the single answer.
     */
    fun searchStream(query: String, page: Int = 0): Flow<List<CatalogueCard>> = flow { emit(search(query, page)) }

    /** A pack's page, with every build that can be installed. */
    suspend fun details(packId: String): PackDetails

    /** [details] as a stream, for the reason [searchStream] is one. The default is the single answer. */
    fun detailsStream(packId: String): Flow<PackDetails> = flow { emit(details(packId)) }

    /** A pack's builds, newest first where the source orders them. */
    suspend fun versions(packId: String): List<ProjectBuild>
}

/**
 * A source of projects: mods, resource packs, shaders and whatever else it files by a
 * catalogue project type. Browse searches a type of project, packs of a
 * [PackSourceContribution.packType] among them, in the first source brought in that
 * searches that type, and a project's page, its builds and its install are asked of the
 * source that found it.
 *
 * Carried like [PackSourceContribution], under this interface's name. Where a module brings
 * packs and projects of one place, both go by one id.
 */
interface ProjectSourceContribution : ModuleContribution {
    /** The catalogue project types it knows ([ProjectTypes]). */
    val types: Set<String>

    /**
     * Whether it can be searched. False for a source that only describes what it is asked
     * about, a registry of files say. Those are asked last whose a file is.
     */
    val searches: Boolean get() = true

    /** What answers for the source, made once for the app, see [PackSourceContribution.open]. */
    fun open(services: LevelServices): ProjectListing
}

/**
 * What a [ProjectSourceContribution] answers. Every answer is in the catalogue's plain
 * values. A question that could not be asked throws: "it has none" and "it did not answer"
 * are different answers to the person reading them.
 */
interface ProjectListing {
    /**
     * One page of projects of [type] for [query], narrowed by [filters] ([SearchFilter]), from
     * [offset] in [sort]'s order ([BrowseSort]). The default finds nothing, for a source that
     * is not searched ([ProjectSourceContribution.searches]).
     */
    suspend fun search(type: String, query: String, filters: Set<SearchFilter>, offset: Int, limit: Int, sort: BrowseSort): List<ProjectHit> = emptyList()

    /** The game versions, categories and loaders the filters are built from. */
    suspend fun tags(): CatalogueTags = CatalogueTags()

    /** The game versions alone, newest first, for folding a version list. The default reads every list. */
    suspend fun gameVersions(): List<GameVersionTag> = tags().gameVersions

    /**
     * The project [id], which may be its id or the name it goes by in an address. The answer
     * carries the id, and is what a name, an icon or a link needs: what the source keeps apart,
     * the people and what the author declares, may be missing from it.
     */
    suspend fun project(id: String): ProjectDetails

    /**
     * The project [id] whole, for its page: [project]'s answer first and what the source keeps
     * apart behind it. The default is the single answer.
     */
    fun projectStream(id: String): Flow<ProjectDetails> = flow { emit(project(id)) }

    /** The builds of its projects, or null for a source that has none to give. What is installed is installed from these. */
    val builds: ProjectBuilds? get() = null
}

/** The builds of a source's projects, as a [ProjectListing] answers for them. */
interface ProjectBuilds {
    /** Every build of the project [projectId]. No order is promised. */
    suspend fun of(projectId: String): List<ProjectBuild>

    /** One build of it. The default finds it among all of them. */
    suspend fun build(projectId: String, buildId: String): ProjectBuild =
        of(projectId).firstOrNull { it.id == buildId } ?: throw NoSuchElementException("the project $projectId has no build $buildId")

    /** Which builds the files with these digests are, by the digest. A file the source does not know is absent. */
    suspend fun identify(sha1s: Collection<String>): Map<String, ProjectBuild>

    /**
     * For each file, the newest builds of its project that run on [runtime] in one of
     * [channels], by the digest. The file's own build may be among them, and a file the source
     * does not know is absent. The default offers nothing newer.
     */
    suspend fun newer(sha1s: Collection<String>, runtime: BuildRuntime, channels: Set<VersionChannel>): Map<String, List<ProjectBuild>> = emptyMap()
}

/** What a build of [kind] has to run on: the game's version and, for a mod, the loaders whose mods are loaded there. */
data class BuildRuntime(val kind: ProjectKind, val mcVersion: String, val modLoaders: List<String>)

/** A project source brought in: what answers for it, and whether it is searched ([ProjectSourceContribution.searches]). */
class ProjectSourceEntry(val id: String, val searches: Boolean, val listing: ProjectListing)

/**
 * The project sources brought in, for a module that reads projects without going through a
 * page, each opened once, the one the catalogue reads. A service of the catalogue module's,
 * like [PackSources].
 */
interface ProjectSources {
    /** What answers for the project source with [id], or null where none is brought in. */
    fun projects(id: String): ProjectListing?

    /** Every source that knows projects of [type], those that are searched first. */
    fun knowing(type: String): List<ProjectSourceEntry>

    /** The source Browse searches [type] in, or null where none is brought in. */
    fun searching(type: String): ProjectSourceEntry? = knowing(type).firstOrNull { it.searches }
}

/**
 * A file as its project is looked for: by [project] where whoever lists the file knows it, and otherwise by its digest
 * [sha1] at the source projects of [type] are searched in ([ProjectSources.searching]).
 */
data class ProjectFile(val type: String, val sha1: String, val project: ProjectRef? = null)

/**
 * The pictures of the projects files are of, for whoever lists files and not projects: what a pack holds, what changed
 * between two of its builds. A source answers, each file is asked about once, and the answers are kept across starts. A service of the catalogue module's, like [ProjectSources].
 */
interface ProjectIcons {
    /**
     * The address of the picture, or null where no source knows the file or its project has none. Throws where the
     * source could not be asked, which is not an answer to write down.
     */
    suspend fun of(file: ProjectFile): String?

    /** The same for [file] on disk, a project of [type] ([ProjectTypes]). Null as well where it cannot be read. */
    suspend fun of(file: Path, type: String): String?

    /** What [of] has answered in this run, asking nothing, for a row to draw in its first frame. Null where it has not. */
    fun known(file: ProjectFile): String?
}
