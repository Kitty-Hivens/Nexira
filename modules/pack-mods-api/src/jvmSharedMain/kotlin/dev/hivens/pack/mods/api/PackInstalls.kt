package dev.hivens.pack.mods.api

import dev.hivens.catalogue.api.CandidateVerdict
import dev.hivens.catalogue.api.InstallProblem
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectBuilds
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.SkipReason

/**
 * Puts a project of a source into a pack, together with what it cannot run without. A service of the module that answers
 * [PackModsApi], and a build without one installs nothing into a pack.
 */
interface PackInstalls {
    /** The pack [packId] as somewhere to install into, or null where there is no such pack. Throws where it could not be read. */
    suspend fun targetOf(packId: String): PackTarget?

    /** The build of [listing] an install into [target] would take, or null when none runs there. */
    fun newest(target: PackTarget, listing: List<ProjectBuild>): ProjectBuild?

    /** The projects of [source] the pack holds, looked up by the digests of its files. */
    suspend fun present(target: PackTarget, source: ProjectBuilds): Set<String>

    /**
     * What the pack's folders look like now, for telling whether anything in them changed since the last look. Cheap, and
     * nothing is asked of a source. Null where they cannot be listed.
     */
    suspend fun stampOf(target: PackTarget): String?

    /**
     * Every pack with its answer for the project [projectId], whose builds are [listing]: those it fits first, then those
     * that have it, then the rest. No source is told what a pack holds.
     */
    suspend fun candidates(projectId: String, listing: List<ProjectBuild>): List<PackCandidate>

    /**
     * Installs [build] of [source] with its required dependencies. Another build of the project the pack has is replaced.
     * One install into a pack at a time, a second waits for the first.
     */
    suspend fun install(target: PackTarget, source: ProjectBuilds, build: ProjectBuild): ProjectInstall
}

/** A pack as somewhere to install into, as it was when it was read. */
data class PackTarget(
    val packId: String,
    val name: String,
    /** The game version it runs, blank where the pack has not said. */
    val mcVersion: String,
    /** Its loader as the catalogue names loaders, blank for none. */
    val loader: String,
    /** The loaders whose builds of a mod it runs, its own first. Empty for a pack that runs none. */
    val runs: List<String>,
    /** What it takes from the person. */
    val kinds: List<ProjectKind>,
)

/** One pack and whether a project can go into it. [build] is what an install would put in, where it fits. */
data class PackCandidate(val target: PackTarget, val verdict: CandidateVerdict, val build: ProjectBuild? = null)

/** What an install came to. */
data class ProjectInstall(
    /** Why the build asked for is not in the pack, or null when it is. One that was there already counts as in. */
    val problem: InstallProblem? = null,
    /** Every project of the source the pack holds afterwards. */
    val present: Set<String> = emptySet(),
    /** The required dependencies that did not come with it. The game refuses the mod until they are there. */
    val missing: List<String> = emptyList(),
    /** What was left out and why, the build asked for among them. What the pack already had is not named. */
    val leftOut: List<LeftOutProject> = emptyList(),
) {
    val landed: Boolean get() = problem == null
}

/** A project an install left out, [projectId] null where its source named none. */
data class LeftOutProject(val projectId: String?, val reason: SkipReason)
