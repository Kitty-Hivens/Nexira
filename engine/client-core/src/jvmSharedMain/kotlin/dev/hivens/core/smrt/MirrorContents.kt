package dev.hivens.core.smrt

import dev.hivens.core.api.dto.smrt.SmrtAssetEntry
import dev.hivens.core.api.dto.smrt.SmrtDisplay
import dev.hivens.core.api.dto.smrt.SmrtModEntry
import dev.hivens.core.api.dto.smrt.SmrtPackManifest
import dev.hivens.core.api.dto.smrt.SmrtPresence
import dev.hivens.core.api.dto.smrt.SmrtSource
import dev.hivens.core.api.dto.smrt.toDomain
import dev.hivens.packs.api.BuildContents
import dev.hivens.packs.api.BuildEntry
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.EntryProject
import dev.hivens.packs.api.EntrySide

private const val MODS = "mods/"

/** The sources a manifest names a file's project at, by the ids the entries carry. */
object EntrySources {
    const val MODRINTH: String = "Modrinth"
    const val CURSEFORGE: String = "CurseForge"
    const val GITHUB: String = "GitHub"
}

/**
 * What the build of this manifest contains, as every source says it.
 *
 * A reference among the mods names a file, which moves with every build, or a stable key, which does not and may be several
 * files. Here each is the paths it comes to, and one to a mod the manifest does not carry is dropped, as is a dependency a
 * mod works without.
 */
fun SmrtPackManifest.contents(): BuildContents {
    val names = mods.mapTo(HashSet()) { it.filename }
    val byKey = mods.groupBy({ it.stableKey }, { it.filename })
    fun paths(references: List<String>) = references.flatMap { if (it in names) listOf(it) else byKey[it].orEmpty() }.distinct().map { MODS + it }
    // Two resource packs of one project would be one choice under their stable key, so each goes by its own path.
    val shared = assets.filter { it.toggleable }.groupingBy { it.stableKey }.eachCount().filterValues { it > 1 }.keys
    return BuildContents(
        entries = mods.map { it.entry(::paths) } + assets.map { it.entry(if (it.stableKey in shared) it.pathKey else it.stableKey) },
        runsOn = CachedManifestSnapshot(
            minecraftVersion = minecraft.version,
            loaderName = loader.name,
            loaderVersion = loader.version,
            javaMajor = java.major,
            javaDeclared = true,
            authRequirement = auth?.toDomain(),
        ),
        fingerprint = fingerprint,
    )
}

private fun SmrtModEntry.entry(paths: (List<String>) -> List<String>) = BuildEntry(
    path = MODS + filename,
    key = stableKey,
    formerKeys = listOf(filename),
    sha1 = sha1,
    size = sizeBytes,
    optional = !required,
    defaultOn = defaultEnabled,
    role = display?.role,
    requires = paths(display?.requires.orEmpty().filterNot { it.optional }.map { it.filename }),
    excludes = paths(display?.incompatibleWith.orEmpty()),
    title = display?.name,
    about = display?.description,
    iconUrl = display?.iconUrl,
    project = source.project(),
    side = display?.side(),
)

private fun SmrtAssetEntry.entry(key: String) = BuildEntry(
    path = dest,
    key = key,
    formerKeys = listOf(pathKey),
    sha1 = sha1,
    size = sizeBytes,
    optional = toggleable,
    title = display?.name,
    about = display?.description,
    iconUrl = display?.iconUrl,
    project = source.project(),
    side = display?.side(),
)

private fun SmrtSource.project(): EntryProject? = when (this) {
    is SmrtSource.Modrinth -> EntryProject(EntrySources.MODRINTH, projectId)
    is SmrtSource.CurseForge -> EntryProject(EntrySources.CURSEFORGE, projectId.toString())
    is SmrtSource.Github -> EntryProject(EntrySources.GITHUB, repo)
    is SmrtSource.SmrtCache, is SmrtSource.SmrtStatic, SmrtSource.Unknown -> null
}

private fun SmrtDisplay.side(): EntrySide? = when (presenceClass) {
    SmrtPresence.OptionalClient -> EntrySide.Client
    SmrtPresence.OptionalServer -> EntrySide.Server
    SmrtPresence.OptionalBoth -> EntrySide.Both
    SmrtPresence.Coremod -> EntrySide.Coremod
    SmrtPresence.Required, null -> null
}
