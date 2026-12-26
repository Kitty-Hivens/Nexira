package dev.hivens.catalogue.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * What a project page was opened on.
 *
 * Two cases rather than one nullable id, because only one of them can always be
 * answered. A catalogue entry is addressed by its id and exists whether or not
 * anything is installed. A file in a pack is addressed by the file, and the catalogue
 * may never have indexed it.
 */
@Serializable
sealed interface ProjectTarget {
    /**
     * A project of a source, installed or not. [intoInstanceId] is the pack the person was
     * browsing from, which is what lets the page install: a project says what to
     * install and nothing about where.
     */
    @Serializable
    @SerialName("catalogue")
    data class Catalogue(val project: ProjectRef, val intoInstanceId: String? = null) : ProjectTarget

    /** A file inside a pack, which a source may or may not know. */
    @Serializable
    @SerialName("installed")
    data class Installed(val instanceId: String, val kind: ProjectKind, val fileName: String) : ProjectTarget

    /** Identity for a history entry and for state kept per page. */
    val key: String
        get() = when (this) {
            is Catalogue -> "catalogue:${project.source}:${project.id}:${intoInstanceId.orEmpty()}"
            is Installed -> "installed:$instanceId:${kind.name}:$fileName"
        }

    /** The pack behind the page: the one the person came from, or the one the file sits in. */
    val packId: String?
        get() = when (this) {
            is Catalogue -> intoInstanceId
            is Installed -> instanceId
        }
}

/** One of the author's own addresses, named by what it is rather than by its host. */
enum class ProjectLinkKind { Issues, Source, Wiki, Discord, Donate, Page }

/** [label] is the destination's own name where it has one: Patreon and Ko-fi rather than "donate" twice. */
data class ProjectLink(val kind: ProjectLinkKind, val url: String, val label: String? = null)

/** One person credited on a project, and what the project calls their part in it. */
data class ProjectCreator(
    val name: String,
    val role: String,
    val avatarUrl: String? = null,
    val owner: Boolean = false,
)

/**
 * One game version chip and the versions behind it. The label is a handle for a set:
 * `1.21.x` stands for every minor of that major a project supports.
 */
data class GameVersionGroup(val label: String, val versions: List<String>)

/** Something the author declares a project does, like telemetry or advertisements. */
data class Disclosure(
    val type: String,
    val note: String? = null,
    val consent: String? = null,
    val features: List<String> = emptyList(),
    val dataCollected: List<String> = emptyList(),
    val sources: List<DisclosureSource> = emptyList(),
) {
    companion object {
        const val TELEMETRY: String = "telemetry"
        const val ADVERTISEMENTS: String = "advertisements"
        const val PAID_FEATURES: String = "paid_features"
        const val AI_CONTENT: String = "ai_content"
        const val AI_FUNCTIONALITY: String = "ai_functionality"
        const val SYSTEM_INTERACTIONS: String = "system_interactions"
        const val EPILEPSY_TRIGGERS: String = "epilepsy_triggers"
        const val DERIVATIVE_WORK: String = "derivative_work"
    }
}

/** Where a declared thing comes from, with an address where the author gave one. */
data class DisclosureSource(val label: String = "", val link: String? = null, val note: String? = null)

/** One picture of a project or a pack, at a size to show in a strip and at its full size. */
data class GalleryItem(
    val full: String,
    val thumb: String,
    val title: String? = null,
    val description: String? = null,
    /** Whether the source leads with it. */
    val featured: Boolean = false,
)

/**
 * What the right rail knows about the project or pack the person is looking at, as
 * the page open in the window published it.
 *
 * A field nothing could fill stays empty or null, which the rail draws as not known
 * rather than as an answer. Times are RFC 3339, for the reader to put into words.
 */
data class OpenProject(
    /** Which page this describes, as its target's key, so a reader can tell it is about what they ask. */
    val targetKey: String,
    val title: String,
    val slug: String,
    /** The id of the source that answered for it, see [SourceView.id]. Null for a file only its own archive describes. */
    val source: String? = null,
    /** The page has not heard back yet, which is not an answer that came back empty. */
    val pending: Boolean = false,
    /** The catalogue's project type, so a tag can open a search of the same kind. Null for a file it does not know. */
    val projectType: String? = null,
    /** The pack behind the page, so a search opened from a tag installs where the page would. */
    val packId: String? = null,
    /** Game versions folded into chips, see [gameVersionChips]. */
    val gameVersions: List<GameVersionGroup> = emptyList(),
    val loaders: List<String> = emptyList(),
    /** The project's own tags, primary and additional together. */
    val categories: List<String> = emptyList(),
    val clientSide: String? = null,
    val serverSide: String? = null,
    val licenseId: String? = null,
    val licenseName: String? = null,
    val published: String? = null,
    val updated: String? = null,
    val links: List<ProjectLink> = emptyList(),
    val disclosures: List<Disclosure> = emptyList(),
    /** Who the catalogue credits, apart from [authors], which the archive itself declares. */
    val creators: List<ProjectCreator> = emptyList(),
    val authors: List<String> = emptyList(),
    val dependencies: List<String> = emptyList(),
    val sizeBytes: Long? = null,
    /** The runtime a pack starts on, as its source labels it. */
    val runtime: String? = null,
    /** The sign-in providers a pack asks for, by provider key. */
    val signIn: List<String> = emptyList(),
    /** How many mods a pack's current build lists. */
    val modsCount: Int? = null,
    /**
     * Whether the source has a licence and the dates to give at all. Where it has, its
     * silence is an answer, and where it has not there is nothing to say about them.
     */
    val answersLicence: Boolean = true,
    val answersPublished: Boolean = true,
    val answersUpdated: Boolean = true,
    /** The published packs whose current build ships the project, by name, where the source says. */
    val usedBy: List<String> = emptyList(),
)

/**
 * A project as its source describes it. A field the source has nothing to say for stays null or empty, which a page
 * draws as not known rather than as an answer.
 */
data class ProjectDetails(
    /** The id of the source, see [SourceView.id]. */
    val source: String,
    val id: String,
    /** The name the source files it under in an address, blank where it has none. */
    val slug: String,
    val title: String,
    /** What a search for more of its kind is for ([ProjectTypes]), null where no search lists it. */
    val projectType: String? = ProjectTypes.MOD,
    val description: String = "",
    /** Markdown. Blank where the author wrote none, null where the source keeps no descriptions. */
    val body: String? = null,
    val categories: List<String> = emptyList(),
    val additionalCategories: List<String> = emptyList(),
    val iconUrl: String? = null,
    val gallery: List<GalleryItem> = emptyList(),
    /** Null where the source does not count. */
    val downloads: Long? = null,
    val followers: Long? = null,
    val loaders: List<String> = emptyList(),
    val gameVersions: List<String> = emptyList(),
    val clientSide: String? = null,
    val serverSide: String? = null,
    /** The project's page at its source, for a browser. */
    val pageUrl: String? = null,
    /** Who publishes it, by name, where the source describes a project another host publishes. */
    val publishedOn: String? = null,
    val licenseId: String? = null,
    val licenseName: String? = null,
    /** Whether the source dates its projects at all. Where it does not, a page leaves the dates out. */
    val dated: Boolean = true,
    val publishedAt: String? = null,
    val updatedAt: String? = null,
    val links: List<ProjectLink> = emptyList(),
    /** Who the source credits, the owner first. */
    val creators: List<ProjectCreator> = emptyList(),
    /** Who the project's own file names, where the source read it there and credits nobody itself. */
    val authors: List<String> = emptyList(),
    val disclosures: List<Disclosure> = emptyList(),
    /** What it needs, by name, where the source says it of the project and not of each build. */
    val requires: List<String> = emptyList(),
    /** The published packs whose current build ships it, by name. */
    val usedBy: List<String> = emptyList(),
) {
    val ref: ProjectRef get() = ProjectRef(source, id)
}

/** What a file on disk declares about itself. */
data class InstalledFile(
    val displayName: String,
    val version: String? = null,
    val description: String? = null,
    val homepageUrl: String? = null,
)

/**
 * One file of a build. [primary] is the one an install takes, and only where the source says both where it is fetched,
 * [url], and what its bytes have to be, [sha1].
 */
data class BuildFile(
    val filename: String,
    val size: Long,
    val primary: Boolean,
    val url: String? = null,
    val sha1: String? = null,
)

/**
 * What a build is once it is put somewhere. One build may be several: a mod that ships as a data pack as well is both,
 * and which of them it is in a pack depends on what the pack runs.
 */
enum class BuildContent {
    /** A mod for the loaders the build names. */
    Mod,
    ResourcePack,
    ShaderPack,

    /** Read out of a world rather than out of a pack. */
    DataPack,

    /** A whole pack, installed as one of its own. */
    Modpack,

    /** A server's plugin, which a client has nowhere to load from. */
    Plugin,
}

/** What the author of a build says of another project: [buildId] is present only where an exact build was named. */
data class BuildDependency(
    val kind: DependencyKind,
    val projectId: String? = null,
    val buildId: String? = null,
    /** The file it names, where it names no project. */
    val fileName: String? = null,
)

/**
 * Where a build is fetched as one archive, the sha1 the source publishes for it and its
 * size, -1 where the source does not say. The archive carries the index that pins every
 * other file, so it is the one download nothing else vouches for.
 */
data class BuildDownload(val url: String, val sha1: String? = null, val size: Long = -1L)

/**
 * One build of a project or of a pack, as a version table, a changelog and a build's
 * own page read it. A field a source does not publish stays null.
 */
data class ProjectBuild(
    val id: String,
    val name: String,
    val versionNumber: String,
    /** `release`, `beta` or `alpha`. */
    val versionType: String,
    val gameVersions: List<String>,
    val loaders: List<String>,
    /** RFC 3339, or blank where the source does not date the build. */
    val datePublished: String,
    val downloads: Long? = null,
    val changelog: String? = null,
    /** What the build ships. Empty where the source does not list files. */
    val files: List<BuildFile> = emptyList(),
    val modsCount: Int? = null,
    val sizeBytes: Long? = null,
    /** The one archive an install fetches, where the source serves a build as one. */
    val download: BuildDownload? = null,
    /** The project it is a build of, by its id at the source. Blank for a pack's build. */
    val projectId: String = "",
    /** What it is in a pack. Empty where the source does not say, and then it has no place in one. */
    val content: Set<BuildContent> = emptySet(),
    val dependencies: List<BuildDependency> = emptyList(),
) {
    /** The name a row shows: the number where there is one. */
    val label: String get() = versionNumber.ifBlank { name }

    /** The file an install takes: the one marked so, else the first, null where the build lists none. */
    val file: BuildFile? get() = files.firstOrNull { it.primary } ?: files.firstOrNull()

    /**
     * Whether it runs on a pack of [mcVersion] that loads mods made for [modLoaders]. Both have to be known to say no:
     * a blank version and null loaders hold it to nothing. Resource and shader packs run under any loader and under none.
     */
    fun runsOn(mcVersion: String, modLoaders: List<String>?): Boolean =
        (mcVersion.isBlank() || mcVersion in gameVersions) &&
            (modLoaders == null || BuildContent.ResourcePack in content || BuildContent.ShaderPack in content || loaders.any { it in modLoaders })
}

/** The things an author can say about another project, in reading order. */
enum class DependencyKind { Required, Optional, Incompatible, Embedded }

/**
 * How one build depends on another project, with the project named. [versionNumber]
 * is present only where the author pinned an exact build. [title] is blank for a
 * dependency that names neither a project nor a file.
 */
data class VersionDependency(
    val project: ProjectRef?,
    val title: String,
    val iconUrl: String?,
    val versionNumber: String?,
    val kind: DependencyKind,
)

/**
 * What a project page can do about putting the project into a pack. "Cannot" and
 * "already there" are different answers, and the pack's name rides along so a button
 * can say where it is going.
 */
sealed interface InstallOffer {
    /** No pack behind the page, and nothing to install into. */
    data object None : InstallOffer

    /** No pack behind the page, so the install asks which one, see [CatalogueKeys.ChooseInstall]. */
    data object Choose : InstallOffer

    data class Install(val packName: String) : InstallOffer

    data class Present(val packName: String) : InstallOffer
}

/** One project an install left out: its name, and the reason. */
data class LeftOut(val title: String, val reason: SkipReason)

/**
 * What a search listed a project or a pack as: its name, its line and its picture. A page opened from a card has these
 * from the first frame, and its source's own answer replaces them.
 */
data class ListedAs(val title: String, val tagline: String = "", val iconUrl: String? = null)

/**
 * Everything one project page has found out, and what its install came to.
 *
 * A page belongs to one visit, [visit], which the page names as it is shown: a page
 * kept for a later visit reads as the start of a new one until that visit is shown.
 */
data class ProjectPageView(
    val target: ProjectTarget,
    val visit: String,
    val loading: Boolean = true,
    /** The lookup itself did not run, never the same as a source that has no entry. */
    val failed: Boolean = false,
    /** The project as the source that knows it describes it, null until one answers and for a file none of them knows. */
    val project: ProjectDetails? = null,
    /** What a search listed it as, for the page to stand on until [project] is read. Null where none did. */
    val listed: ListedAs? = null,
    /** The archive on disk, for a page opened on an installed file. */
    val file: InstalledFile? = null,
    val install: InstallOffer = InstallOffer.None,
    val installing: Boolean = false,
    /** The last install went wrong, and trying it again may work. One that was refused is [installRefusal]'s to say. */
    val installFailed: Boolean = false,
    /** The project has nothing that runs on the pack, which a retry will not change. */
    val installNoBuild: Boolean = false,
    /** Required dependencies the last install had no build for. */
    val installMissing: List<String> = emptyList(),
    val installLeftOut: List<LeftOut> = emptyList(),
    /** Why the last install did not run at all, when it did not. */
    val installRefusal: InstallRefusal? = null,
    /** Whether an install could ever be offered here, known before anything loads. */
    val installPossible: Boolean = false,
    /** What the pack behind the page runs, blank where it is not known. */
    val packMcVersion: String = "",
    val packLoader: String = "",
    /** The loaders whose mods the pack runs, see [ProjectBuild.runsOn]. Null where it is not known what it runs. */
    val packLoaders: List<String>? = null,
    /** Every build the source has, or null until something asks with [CatalogueKeys.LoadVersions]. */
    val versions: List<ProjectBuild>? = null,
    val versionsFailed: Boolean = false,
    val versionsLoading: Boolean = false,
    /** The catalogue's version list, for folding a build's versions, empty until something asks. */
    val gameVersionTags: List<GameVersionTag> = emptyList(),
) {
    /** The title the header shows, from whichever side can answer. */
    val title: String
        get() = project?.title
            ?: listed?.title
            ?: file?.displayName
            ?: when (target) {
                is ProjectTarget.Catalogue -> target.project.id
                is ProjectTarget.Installed -> target.fileName
            }

    val description: String? get() = (project?.description ?: listed?.tagline)?.takeIf { it.isNotBlank() } ?: file?.description

    val iconUrl: String? get() = if (project != null) project.iconUrl else listed?.iconUrl

    val body: String? get() = project?.body?.takeIf { it.isNotBlank() }

    val packId: String? get() = target.packId
}

/** One build of the project a page is on, resolved for its own page. */
data class BuildPageView(
    val versionId: String,
    val visit: String,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val build: ProjectBuild? = null,
    /** Named rather than listed by id, and grouped by what the author was saying. */
    val dependencies: List<VersionDependency> = emptyList(),
)

/** A pack's page as its source describes it. */
data class PackDetails(
    val origin: String,
    val id: String,
    val title: String,
    val tagline: String,
    val iconUrl: String? = null,
    val bannerUrl: String? = null,
    val gallery: List<GalleryItem> = emptyList(),
    /** Markdown, null where the source has none. */
    val bodyMarkdown: String? = null,
    /** Every build that can be installed, newest first where the source orders them. */
    val versions: List<ProjectBuild> = emptyList(),
    val tags: List<String> = emptyList(),
    val runtimeLabel: String? = null,
    val slug: String? = null,
    val pageUrl: String? = null,
    val projectType: String? = null,
    val downloads: Long? = null,
    val followers: Long? = null,
    val gameVersions: List<String> = emptyList(),
    val loaders: List<String> = emptyList(),
    val clientSide: String? = null,
    val serverSide: String? = null,
    val licenseId: String? = null,
    val licenseName: String? = null,
    val publishedAt: String? = null,
    val updatedAt: String? = null,
    val links: List<ProjectLink> = emptyList(),
    val creators: List<ProjectCreator> = emptyList(),
    /** The build an install with no choice made reaches for, null to leave it to [versions]. */
    val latestVersionId: String? = null,
    /** The sign-in providers the pack asks for, by provider key. */
    val signIn: List<String> = emptyList(),
) {
    /** The build an install with no choice made takes: the source's pointer, else the newest. */
    val latest: ProjectBuild? get() = versions.firstOrNull { it.id == latestVersionId } ?: versions.firstOrNull()
}

/** Where a pack page stands. */
sealed interface PackPageStatus {
    data object Loading : PackPageStatus

    data class Loaded(val details: PackDetails) : PackPageStatus

    /** Not read. [message] is the machine's own words, for a log and not for a screen, null where there were none. */
    data class Failed(val message: String? = null) : PackPageStatus
}

/** One pack page, for the visit [visit] names, see [ProjectPageView]. */
data class PackPageView(
    val origin: String,
    val packId: String,
    val visit: String,
    val status: PackPageStatus = PackPageStatus.Loading,
    /** What a search listed it as, for the page to stand on until it is read. Null where none did. */
    val listed: ListedAs? = null,
) {
    val details: PackDetails? get() = (status as? PackPageStatus.Loaded)?.details
}

/** A project page shown for the visit [visit], on the page level it is drawn in. */
data class ProjectVisit(val target: ProjectTarget, val visit: String)

/** A build's page shown for the visit [visit], over the project page of the same level. */
data class BuildVisit(val versionId: String, val visit: String)

/** A pack page shown for the visit [visit]. */
data class PackVisit(val origin: String, val packId: String, val visit: String)

/** What a catalogue pack's page is known by to the rail and in [CatalogueKeys.Names], as a project page is by its target's key. */
fun packTargetKey(origin: String, packId: String): String = "pack:$origin:$packId"

/** An install from a project page: [versionId] by name, or null for the newest build that runs on the pack. */
data class ProjectInstall(val versionId: String? = null)
