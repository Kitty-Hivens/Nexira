package dev.hivens.source.mirror

import dev.hivens.catalogue.api.BuildContent
import dev.hivens.catalogue.api.BuildFile
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectBuilds
import dev.hivens.catalogue.api.ProjectDetails
import dev.hivens.catalogue.api.ProjectLink
import dev.hivens.catalogue.api.ProjectLinkKind
import dev.hivens.catalogue.api.ProjectListing
import dev.hivens.core.api.dto.smrt.SmrtModDetail
import dev.hivens.launcher.smrt.SmrtPackClient
import dev.hivens.cache.Cache
import kotlinx.coroutines.CancellationException

/**
 * What the mirror's registry says about a file.
 *
 * The mirror keeps a page for every jar it has seen, Modrinth's or not, so a mod pinned
 * from CurseForge or a release on GitHub, shipped in one of its packs, has a name, its
 * authors, its releases, what it requires and where else it ships. [packs] is the
 * mirror's listing, by pack id: the name each pack is listed by and the build it serves.
 */
class MirrorMod(
    val detail: SmrtModDetail,
    val sha1: String,
    val iconUrl: String?,
    val packs: Map<String, MirrorPackRef> = emptyMap(),
) {
    /** Where the file itself is published, when the mirror knows of a host beside itself. */
    val publishedOn: String?
        get() = fileOf()?.curseforge?.projectId?.let { CURSEFORGE }

    /** The project's page at the host that publishes it. */
    val links: List<ProjectLink>
        get() = listOfNotNull(
            fileOf()?.curseforge?.projectId?.let {
                ProjectLink(ProjectLinkKind.Page, "https://www.curseforge.com/projects/$it", CURSEFORGE)
            },
        )

    /** What the mod asks for, by name. */
    val requires: List<String>
        get() = detail.edges.filter { it.dir == OUT && it.kind == REQUIRES }.map { it.otherName }.distinct()

    /**
     * The mirror's packs whose current build ships the mod, by the name they are listed
     * under. Current, because the registry answers with the newest build of each pack it
     * ever saw the mod in, and a pack that dropped it three builds ago does not have it.
     * Without the listing there is no telling which build is current, so each build is
     * named with its version instead.
     */
    val usedBy: List<String>
        get() = if (packs.isEmpty()) {
            detail.usedBy.map { "${it.packId} ${it.packVersion}" }.distinct()
        } else {
            detail.usedBy.mapNotNull { u -> packs[u.packId]?.takeIf { it.latest == u.packVersion }?.name }.distinct()
        }

    /** Authors as a list. The registry carries them as the jar wrote them, one string. */
    val authors: List<String>
        get() = detail.author?.split(',')?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()

    private fun fileOf() = detail.releases.asSequence().flatMap { it.files }.firstOrNull { it.sha1 == sha1 }

    /**
     * The mod's releases as the versions table reads builds. A release the registry did
     * not grade reads as a release: a beta is a claim somebody has to make, and nobody
     * made it. The registry dates nothing, so the published column stays empty.
     */
    fun builds(): List<ProjectBuild> = detail.releases.map { r ->
        ProjectBuild(
            id = "release:${r.releaseId}",
            name = r.versionNumber,
            versionNumber = r.versionNumber,
            versionType = r.channel.takeIf { it in CHANNELS } ?: RELEASE,
            gameVersions = r.files.flatMap { it.mcVersions }.distinct(),
            loaders = r.files.flatMap { it.targets }.filter { it != ANY_LOADER }.distinct(),
            datePublished = "",
            // With no address: the mirror's files go in through its packs, and none is installed from here.
            files = r.files.map { f -> BuildFile(f.filename ?: f.sha1.take(12), f.sizeBytes, primary = f.sha1 == sha1, sha1 = f.sha1) },
            projectId = sha1,
            content = setOf(BuildContent.Mod),
        )
    }

    /** What a page is shown of it. */
    fun toDetails(): ProjectDetails = ProjectDetails(
        source = MirrorPackSource.ID,
        id = sha1,
        slug = "",
        title = detail.name,
        projectType = null,
        iconUrl = iconUrl,
        loaders = detail.loaders.filter { it != ANY_LOADER },
        gameVersions = detail.mcVersions,
        clientSide = detail.clientSide,
        serverSide = detail.serverSide,
        publishedOn = publishedOn,
        dated = false,
        links = links,
        authors = authors,
        requires = requires,
        usedBy = usedBy,
    )

    private companion object {
        const val CURSEFORGE = "CurseForge"
        const val OUT = "out"
        const val REQUIRES = "requires"
        const val RELEASE = "release"
        const val ANY_LOADER = "any"
        val CHANNELS = setOf("release", "beta", "alpha")
    }
}

/** A pack as the mirror lists it: its name, and the build it serves as current. */
data class MirrorPackRef(val name: String, val latest: String)

/**
 * The mirror's registry as a project source: it is not searched, and describes the mod a
 * file belongs to. It is asked by a file's sha1 and by nothing else, so the sha1 is the id
 * its projects go by. Its builds say where nothing is fetched, so nothing is installed from
 * them.
 *
 * One page asks whose the file is, what the mod is and what it released, which is one answer
 * of the registry, kept in [seen].
 */
class MirrorProjects(private val registry: MirrorRegistry, private val seen: Cache<MirrorMod>) : ProjectListing, ProjectBuilds {
    override val builds: ProjectBuilds get() = this

    override suspend fun project(id: String): ProjectDetails = known(id).toDetails()

    override suspend fun of(projectId: String): List<ProjectBuild> = known(projectId).builds()

    override suspend fun identify(sha1s: Collection<String>): Map<String, ProjectBuild> = buildMap {
        for (sha1 in sha1s) {
            val mod = try {
                known(sha1)
            } catch (_: UnknownFile) {
                continue
            }
            mod.builds().firstOrNull { b -> b.files.any { it.sha1 == sha1 } }?.let { put(sha1, it) }
        }
    }

    private suspend fun known(sha1: String): MirrorMod = seen.get(sha1) { registry.byFile(sha1) ?: throw UnknownFile(sha1) }

    private class UnknownFile(sha1: String) : Exception("the mirror has never seen the file $sha1")
}

/** How the registry is asked about a file. */
fun interface MirrorRegistry {
    /** The mod a file with [sha1] belongs to, or null where the mirror has never seen it. */
    suspend fun byFile(sha1: String): MirrorMod?
}

/**
 * The mirror client as a [MirrorRegistry]. The packs come from the listing the client
 * keeps on disk anyway, and a listing that cannot be read leaves the ids as they are
 * rather than losing the mod's page over them.
 */
fun SmrtPackClient.asRegistry(): MirrorRegistry = MirrorRegistry { sha1 ->
    val detail = modByFile(sha1) ?: return@MirrorRegistry null
    val packs = try {
        listPacks().packs.associate { it.packId to MirrorPackRef(it.displayName, it.latestPackVersion) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyMap()
    }
    MirrorMod(detail, sha1, jarIconUrl(sha1), packs)
}
