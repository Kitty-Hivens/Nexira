package dev.hivens.pack.mods

import dev.hivens.catalogue.api.BuildFile
import dev.hivens.pack.content.ContentRef
import dev.hivens.catalogue.api.BuildDependency
import dev.hivens.catalogue.api.DependencyKind
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.comparePublished

/** An available newer file for something already installed. */
internal data class ModUpdate(
    val ref: ContentRef,
    /** What the archive itself declared, for the "from" half of the label. */
    val installedVersion: String?,
    val projectId: String,
    val versionId: String,
    val versionNumber: String,
    val versionType: String,
    /** The file name the update lands under; usually differs from [ContentRef.fileName]. */
    val fileName: String,
    val url: String,
    val sha1: String,
    val sizeBytes: Long,
    /** When the build was published (ISO-8601, UTC), for comparing it with a pinned one. */
    val datePublished: String = "",
)

/**
 * Whether [candidates] hold an actual update for a file whose sha1 is
 * [installedSha1], and which one.
 *
 * Three rules, all load-bearing:
 *
 *  - The newest by publish date wins, ranked here rather than trusted from the
 *    response: the order is not part of the API contract.
 *  - An answer whose primary file IS the installed file is not an update. The
 *    endpoint answers "the newest version matching this instance", and for
 *    anything already current that is the file that was asked about -- taking
 *    every answer at face value would offer to re-download the whole folder and
 *    call it an update.
 *  - An answer published BEFORE the installed file is not an update either, and
 *    this is the rule that is easy to miss. Ask the release channel about a
 *    machine running a beta and the honest answer is a release from a year ago:
 *    a different hash, and older. Without [installedPublishedAt] that rollback
 *    is offered as an upgrade, once per check, for every mod on a prerelease
 *    build. Null means the file is unknown to the source and there is no date to
 *    compare against, so the hash alone decides.
 *
 * A build with no file to fetch is skipped rather than crashing the check: one
 * malformed project must not cost the other ninety-nine their answer.
 */
internal fun updateFrom(
    ref: ContentRef,
    installedSha1: String,
    installedVersion: String?,
    candidates: List<ProjectBuild>,
    installedPublishedAt: String? = null,
): ModUpdate? {
    val newest = candidates
        .filter { it.installable != null }
        .maxWithOrNull { a, b -> comparePublished(a.datePublished, b.datePublished) }
        ?: return null
    val file = newest.installable ?: return null
    if (file.sha1.equals(installedSha1, ignoreCase = true)) return null
    if (installedPublishedAt != null && comparePublished(newest.datePublished, installedPublishedAt) <= 0) return null
    return ModUpdate(
        ref              = ref,
        installedVersion = installedVersion,
        projectId        = newest.projectId,
        versionId        = newest.id,
        versionNumber    = newest.versionNumber,
        versionType      = newest.versionType,
        fileName         = file.filename,
        url              = file.url,
        sha1             = file.sha1,
        sizeBytes        = file.size,
        datePublished    = newest.datePublished,
    )
}

/**
 * The same swap an update describes, for a version somebody picked by hand.
 *
 * Choosing a version off the project's list is the identical operation with a
 * different way of arriving at the target -- fetch, verify against the published
 * hash, put it where the old file was -- so it becomes one of these rather than
 * a second install path with its own idea of what a successful swap looks like.
 * Older, newer and the same number all work: the picker offers rollbacks too.
 */
internal fun ProjectBuild.swapFor(ref: ContentRef, installedVersion: String?): ModUpdate? {
    val file = installable ?: return null
    return ModUpdate(
        ref              = ref,
        installedVersion = installedVersion,
        projectId        = projectId,
        versionId        = id,
        versionNumber    = versionNumber,
        versionType      = versionType,
        fileName         = file.filename,
        url              = file.url,
        sha1             = file.sha1,
        sizeBytes        = file.size,
        datePublished    = datePublished,
    )
}

/**
 * The dependencies of [version] that actually have to be fetched.
 *
 * Required only: an optional one is the author suggesting a companion mod, and
 * acting on a suggestion grows somebody's folder with things they did not pick.
 * An embedded one is already inside the jar, and an incompatible one is the opposite of a
 * thing to install.
 *
 * [present] is the set of project ids the instance already carries. A
 * dependency already there is not fetched again here: replacing a working build
 * because a newer one exists is the behaviour that took Sodium out from under
 * Iris. One the author pinned to a build newer than the installed one is a
 * different case, and [pinnedRequirements] with [isBehind] is how it is caught.
 */
internal fun requiredDependencies(
    version: ProjectBuild,
    present: Set<String>,
): List<BuildDependency> = version.dependencies.filter { dep ->
    dep.kind == DependencyKind.Required &&
        (dep.projectId != null || dep.buildId != null) &&
        dep.projectId !in present
}

/**
 * The required dependencies that name an exact build.
 *
 * The sources have no version ranges. A pin is the only way an author says which
 * build of a dependency theirs was made against, so it is the only thing a
 * dependency already installed can be held to.
 */
internal fun pinnedRequirements(dependencies: List<BuildDependency>): List<BuildDependency> =
    dependencies.filter { it.kind == DependencyKind.Required && it.projectId != null && it.buildId != null }

/**
 * Whether [installed] is an older build than [pinned], the one a dependent was
 * made against. Newer is left alone: a mod built against 4.0 runs on 4.1, and
 * stepping a dependency backwards would break whatever else needed the newer one.
 */
internal fun isBehind(installed: ProjectBuild, pinned: ProjectBuild): Boolean =
    installed.id != pinned.id && comparePublished(installed.datePublished, pinned.datePublished) < 0

/** The file of a build an install takes, with what fetches it and what proves it. */
internal data class InstallableFile(val filename: String, val url: String, val sha1: String, val size: Long)

/** [ProjectBuild.file] where its source says both where it is fetched and what its bytes have to be, else null. */
internal val ProjectBuild.installable: InstallableFile? get() = file?.installable

private val BuildFile.installable: InstallableFile?
    get() {
        return InstallableFile(filename, url ?: return null, sha1 ?: return null, size)
    }
