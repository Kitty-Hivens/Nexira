package dev.hivens.catalogue

import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectBuilds
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.pack.mods.api.PackCandidate
import dev.hivens.pack.mods.api.PackInstalls
import dev.hivens.pack.mods.api.PackTarget
import dev.hivens.pack.mods.api.ProjectInstall

/** A pack that takes everything, as the installer reads it. */
internal fun target(id: String, mc: String = "1.21.1", loader: String = "neoforge", kinds: List<ProjectKind> = ProjectKind.entries) =
    PackTarget(id, id, mc, loader, listOf(loader), kinds)

/** An installer over the packs a test names, which lands nothing until a test says how. */
internal open class Installs(private vararg val targets: PackTarget) : PackInstalls {
    override suspend fun targetOf(packId: String): PackTarget? = targets.firstOrNull { it.packId == packId }
    override fun newest(target: PackTarget, listing: List<ProjectBuild>): ProjectBuild? = listing.firstOrNull()
    override suspend fun present(target: PackTarget, source: ProjectBuilds): Set<String> = emptySet()
    override suspend fun stampOf(target: PackTarget): String? = null
    override suspend fun candidates(projectId: String, listing: List<ProjectBuild>): List<PackCandidate> = emptyList()
    override suspend fun install(target: PackTarget, source: ProjectBuilds, build: ProjectBuild): ProjectInstall = error("not installed here")
}
