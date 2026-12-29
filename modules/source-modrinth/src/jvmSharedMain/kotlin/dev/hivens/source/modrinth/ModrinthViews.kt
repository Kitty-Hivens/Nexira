package dev.hivens.source.modrinth

import dev.hivens.catalogue.api.BuildContent
import dev.hivens.catalogue.api.BuildDependency
import dev.hivens.catalogue.api.BuildFile
import dev.hivens.catalogue.api.BuildRuntime
import dev.hivens.catalogue.api.DependencyKind
import dev.hivens.catalogue.api.Disclosure
import dev.hivens.catalogue.api.DisclosureSource
import dev.hivens.catalogue.api.GalleryItem
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectCreator
import dev.hivens.catalogue.api.ProjectDetails
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.ProjectLink
import dev.hivens.catalogue.api.ProjectLinkKind
import dev.hivens.core.api.dto.modrinth.ModrinthDependency
import dev.hivens.core.api.dto.modrinth.ModrinthDisclosure
import dev.hivens.core.api.dto.modrinth.ModrinthGalleryImage
import dev.hivens.core.api.dto.modrinth.ModrinthProject
import dev.hivens.core.api.dto.modrinth.ModrinthTeamMember
import dev.hivens.core.api.dto.modrinth.ModrinthVersion

// Modrinth's records as the catalogue API carries them, for its projects and its packs alike.

internal fun ModrinthProject.toDetails(): ProjectDetails = ProjectDetails(
    source = ModrinthPackSource.ID,
    id = id,
    slug = slug,
    title = title,
    projectType = projectType,
    description = description,
    body = body,
    categories = categories,
    additionalCategories = additionalCategories,
    iconUrl = iconUrl,
    gallery = gallery.toGallery(),
    downloads = downloads,
    followers = followers,
    loaders = loaders,
    gameVersions = gameVersions,
    clientSide = clientSide,
    serverSide = serverSide,
    pageUrl = pageUrl,
    licenseId = license?.id,
    licenseName = license?.name,
    publishedAt = published?.takeIf { it.isNotBlank() },
    updatedAt = updated?.takeIf { it.isNotBlank() },
    links = linksOf(this),
)

/** The project's page on Modrinth. */
internal val ModrinthProject.pageUrl: String get() = "https://modrinth.com/$projectType/$slug"

internal fun ModrinthVersion.toBuild(): ProjectBuild = ProjectBuild(
    id = id,
    name = name,
    versionNumber = versionNumber,
    versionType = versionType,
    gameVersions = gameVersions,
    loaders = loaders,
    datePublished = datePublished,
    downloads = downloads,
    changelog = changelog,
    files = files.map { BuildFile(it.filename, it.size, it.primary, it.url, it.hashes.sha1) },
    projectId = projectId,
    content = contentOf(this),
    dependencies = dependencies.map { it.toView() },
)

private fun ModrinthDependency.toView(): BuildDependency = BuildDependency(
    kind = when (dependencyType) {
        "required" -> DependencyKind.Required
        "incompatible" -> DependencyKind.Incompatible
        "embedded" -> DependencyKind.Embedded
        else -> DependencyKind.Optional
    },
    projectId = projectId,
    buildId = versionId,
    fileName = fileName,
)

/**
 * What a build is in a pack, which Modrinth has no field for: it derives a project's type
 * from the loaders its builds are published for. `minecraft` is a resource pack, `iris` and
 * `optifine` are shader packs, `canvas` and `vanilla` are shaders that ship as resource
 * packs, `datapack` is a data pack, `mrpack` is a modpack, and the rest are mod loaders or
 * server plugin platforms. The table is Modrinth's own, from its loader seed data.
 *
 * A modpack is told by its file before its loaders: the v2 API lists a modpack's build under
 * the loaders its pack runs rather than `mrpack`.
 */
internal fun contentOf(version: ModrinthVersion): Set<BuildContent> {
    val file = version.files.firstOrNull { it.primary } ?: version.files.firstOrNull()
    if (file != null && file.filename.endsWith(MODPACK_EXTENSION, ignoreCase = true)) return setOf(BuildContent.Modpack)
    return contentOf(version.loaders)
}

internal fun contentOf(loaders: List<String>): Set<BuildContent> {
    val named = loaders.mapTo(HashSet()) { it.lowercase() }
    val shader = named.any { it in SHADER_PACK_LOADERS }
    return buildSet {
        if (named.any { it in MOD_LOADERS }) add(BuildContent.Mod)
        // A shader published for Iris as well as for the game itself is a shader pack.
        if (RESOURCE_PACK_LOADER in named || (!shader && named.any { it in RESOURCE_PACK_SHADER_LOADERS })) add(BuildContent.ResourcePack)
        if (shader) add(BuildContent.ShaderPack)
        if (DATAPACK_LOADER in named) add(BuildContent.DataPack)
        if (MODPACK_LOADER in named) add(BuildContent.Modpack)
        if (named.any { it in PLUGIN_LOADERS }) add(BuildContent.Plugin)
    }
}

/**
 * The loaders Modrinth files what [runtime] takes under. Asked for a resource pack under
 * `neoforge` it answers that there is none, which reads on screen as "no updates".
 */
internal fun loadersOf(runtime: BuildRuntime): List<String> = when (runtime.kind) {
    ProjectKind.Mod -> runtime.modLoaders
    ProjectKind.ResourcePack -> listOf(RESOURCE_PACK_LOADER) + RESOURCE_PACK_SHADER_LOADERS
    ProjectKind.ShaderPack -> SHADER_PACK_LOADERS.toList()
}

internal fun ModrinthDisclosure.toView(): Disclosure = Disclosure(
    type = type,
    note = note,
    consent = consent,
    features = features,
    dataCollected = dataCollected,
    sources = sources.map { DisclosureSource(it.label, it.link, it.note) },
)

/**
 * The project's shots, featured first. The thumbnail upscales to mush at full size, so
 * the full picture is the original where there is one.
 */
internal fun List<ModrinthGalleryImage>.toGallery(): List<GalleryItem> =
    sortedByDescending { it.featured }.map {
        GalleryItem(
            full = it.rawUrl?.takeIf { raw -> raw.isNotBlank() } ?: it.url,
            thumb = it.url,
            title = it.title,
            description = it.description,
            featured = it.featured,
        )
    }

internal fun linksOf(p: ModrinthProject): List<ProjectLink> = buildList {
    p.issuesUrl?.takeIf { it.isNotBlank() }?.let { add(ProjectLink(ProjectLinkKind.Issues, it)) }
    p.sourceUrl?.takeIf { it.isNotBlank() }?.let { add(ProjectLink(ProjectLinkKind.Source, it)) }
    p.wikiUrl?.takeIf { it.isNotBlank() }?.let { add(ProjectLink(ProjectLinkKind.Wiki, it)) }
    p.discordUrl?.takeIf { it.isNotBlank() }?.let { add(ProjectLink(ProjectLinkKind.Discord, it)) }
    p.donationUrls.forEach { d ->
        d.url.takeIf { it.isNotBlank() }?.let { add(ProjectLink(ProjectLinkKind.Donate, it, label = d.platform.takeIf { n -> n.isNotBlank() })) }
    }
}

/** Owner first, then by role and name, and an invitation nobody accepted is not a credit. */
internal fun creatorsOf(members: List<ModrinthTeamMember>): List<ProjectCreator> =
    members.filter { it.accepted }
        .map {
            ProjectCreator(
                name = it.user.name?.takeIf { n -> n.isNotBlank() } ?: it.user.username,
                role = it.role,
                avatarUrl = it.user.avatarUrl,
                owner = it.role.equals(OWNER_ROLE, ignoreCase = true),
            )
        }
        .sortedWith(compareByDescending<ProjectCreator> { it.owner }.thenBy { it.role }.thenBy { it.name })

private const val OWNER_ROLE = "Owner"

internal const val RESOURCE_PACK_LOADER = "minecraft"
private const val DATAPACK_LOADER = "datapack"
internal const val MODPACK_LOADER = "mrpack"
private const val MODPACK_EXTENSION = ".mrpack"
private val SHADER_PACK_LOADERS = setOf("iris", "optifine")

/** Shaders the game or Canvas reads out of a resource pack. */
private val RESOURCE_PACK_SHADER_LOADERS = setOf("canvas", "vanilla")

private val MOD_LOADERS = setOf(
    "babric", "bta-babric", "fabric", "forge", "java-agent", "legacy-fabric", "liteloader",
    "modloader", "neoforge", "nilloader", "ornithe", "quilt", "rift",
)

private val PLUGIN_LOADERS = setOf(
    "bukkit", "bungeecord", "folia", "paper", "purpur", "spigot", "sponge", "velocity", "waterfall",
)
