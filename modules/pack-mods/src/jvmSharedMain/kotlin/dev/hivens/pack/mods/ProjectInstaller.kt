package dev.hivens.pack.mods

import dev.hivens.catalogue.api.CandidateVerdict
import dev.hivens.catalogue.api.InstallProblem
import dev.hivens.catalogue.api.InstallRefusal
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectBuilds
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.SkipReason
import dev.hivens.pack.content.ContentKind
import dev.hivens.pack.content.PackFileRecord
import dev.hivens.pack.content.folderName
import dev.hivens.pack.mods.api.LeftOutProject
import dev.hivens.pack.mods.api.PackCandidate
import dev.hivens.pack.mods.api.PackInstalls
import dev.hivens.pack.mods.api.PackTarget
import dev.hivens.pack.mods.api.ProjectInstall
import dev.hivens.packs.api.InstanceFolders
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.util.stream.Collectors

/** [PackInstalls] over the installer and the reading of what each pack holds, in the plain values of the API. */
internal class ProjectInstaller(
    private val packs: PackRepository,
    private val installer: ModInstaller,
    private val targets: InstallTargets,
    private val dataDir: Path,
    private val keepsMods: (PackOrigin) -> Boolean,
    private val buildsFor: (loader: String, mcVersion: String) -> List<String>,
) : PackInstalls {
    override suspend fun targetOf(packId: String): PackTarget? = withContext(Dispatchers.IO) {
        packs.get(packId)?.let { pack -> targetOf(pack, ContentDestination.Pack.of(pack, InstanceFolders.under(dataDir), keepsMods, buildsFor)) }
    }

    private fun targetOf(pack: PackInstance, at: ContentDestination.Pack): PackTarget =
        PackTarget(pack.id, pack.displayName, at.mcVersion, at.loader, at.runs, kindsFor(at))

    override fun newest(target: PackTarget, listing: List<ProjectBuild>): ProjectBuild? = chooseBuild(listing, target.mcVersion, target.runs)

    override suspend fun present(target: PackTarget, source: ProjectBuilds): Set<String> =
        folderOf(target)?.let { installer.presentProjects(it, source) }.orEmpty()

    override suspend fun stampOf(target: PackTarget): String? = withContext(Dispatchers.IO) { folderOf(target)?.let(::contentStampOf) }

    override suspend fun candidates(projectId: String, listing: List<ProjectBuild>): List<PackCandidate> =
        targets.forProject(projectId, listing).map { found ->
            val fits = found.verdict as? InstallTargets.Verdict.Fits
            PackCandidate(targetOf(found.pack, found.destination), found.verdict.toView(), fits?.build)
        }

    override suspend fun install(target: PackTarget, source: ProjectBuilds, build: ProjectBuild): ProjectInstall {
        val folder = folderOf(target) ?: return ProjectInstall(problem = InstallProblem.NotLanded)
        return installer.install(folder, source, build, target.mcVersion, target.loader).toView(build.projectId)
    }

    private suspend fun folderOf(target: PackTarget): Path? = packs.get(target.packId)?.let { InstanceFolders.under(dataDir).resolve(it.instanceDirName) }
}

/**
 * The kinds a pack takes from the player, in the order they are listed. A pack whose source keeps its mods never takes
 * one, and a pack with no loader runs none.
 */
internal fun kindsFor(target: ContentDestination.Pack): List<ProjectKind> {
    val keepsRecord = Files.isDirectory(target.dir) && PackFileRecord.placedIn(target.dir) != null
    return ContentKind.entries
        .filter { kind -> target.takesFromPlayer(kind, keepsRecord) && (kind != ContentKind.Mod || target.runs.isNotEmpty()) }
        .map { it.toProjectKind() }
}

/**
 * What [instanceDir]'s content folders look like, as names, sizes and change times. Null when they cannot be listed,
 * which never matches a stamp taken before.
 */
internal fun contentStampOf(instanceDir: Path): String? = runCatching {
    ContentKind.entries.joinToString("|") { kind ->
        val dir = instanceDir.resolve(kind.folderName())
        if (!Files.isDirectory(dir)) "" else Files.list(dir).use { files ->
            files.map { "${it.fileName}:${Files.size(it)}:${Files.getLastModifiedTime(it).toMillis()}" }.sorted().collect(Collectors.toList()).joinToString(",")
        }
    }
}.getOrNull()

private fun ContentKind.toProjectKind(): ProjectKind = when (this) {
    ContentKind.Mod -> ProjectKind.Mod
    ContentKind.ResourcePack -> ProjectKind.ResourcePack
    ContentKind.ShaderPack -> ProjectKind.ShaderPack
}

private fun InstallTargets.Verdict.toView(): CandidateVerdict = when (this) {
    is InstallTargets.Verdict.Fits -> CandidateVerdict.Fits
    is InstallTargets.Verdict.Present -> CandidateVerdict.Present
    is InstallTargets.Verdict.NotFit -> when (reason) {
        InstallTargets.Unfit.NoBuild -> CandidateVerdict.NoBuild
        InstallTargets.Unfit.NotTaken -> CandidateVerdict.NotTaken
    }
    InstallTargets.Verdict.Unknown -> CandidateVerdict.Unknown
}

/** The outcome of installing a build of [headProject] as the API tells it. */
internal fun ModInstaller.Outcome.toView(headProject: String): ProjectInstall = ProjectInstall(
    problem = when {
        ok -> null
        refusal != null -> InstallProblem.Refused(refusal.toView())
        headLeftOut != null -> InstallProblem.LeftOut(headLeftOut.toReason())
        else -> InstallProblem.NotLanded
    },
    present = present,
    missing = missing,
    leftOut = skips
        .filter { it !is ContentInstaller.Skip.Present && it !is ContentInstaller.Skip.AlreadyInstalled && (it.projectId != headProject || it === headLeftOut) }
        .map { LeftOutProject(it.projectId, it.toReason()) },
)

private fun ContentInstaller.Refusal.toView(): InstallRefusal = when (this) {
    ContentInstaller.Refusal.GameRunning -> InstallRefusal.GameRunning
    is ContentInstaller.Refusal.Busy -> InstallRefusal.Busy
}

private fun ContentInstaller.Skip.toReason(): SkipReason = when (this) {
    is ContentInstaller.Skip.Present -> SkipReason.Present
    is ContentInstaller.Skip.AlreadyInstalled -> SkipReason.AlreadyInstalled
    is ContentInstaller.Skip.NoBuild -> SkipReason.NoBuild
    is ContentInstaller.Skip.LookupFailed -> SkipReason.LookupFailed
    is ContentInstaller.Skip.NotPlaceable -> SkipReason.NotPlaceable
    is ContentInstaller.Skip.NotAllowed -> SkipReason.NotAllowed
    is ContentInstaller.Skip.NameTaken -> SkipReason.NameTaken
    is ContentInstaller.Skip.Failed -> SkipReason.Failed
    is ContentInstaller.Skip.NotAttempted -> SkipReason.NotAttempted
    is ContentInstaller.Skip.TooDeep -> SkipReason.TooDeep
    is ContentInstaller.Skip.PackOwned -> SkipReason.PackOwned
    is ContentInstaller.Skip.SwitchedOff -> SkipReason.SwitchedOff
}
