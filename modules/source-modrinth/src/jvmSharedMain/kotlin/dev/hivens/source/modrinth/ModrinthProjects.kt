package dev.hivens.source.modrinth

import dev.hivens.catalogue.api.BrowseSort
import dev.hivens.catalogue.api.CatalogueTags
import dev.hivens.catalogue.api.CategoryTag
import dev.hivens.catalogue.api.FilterField
import dev.hivens.catalogue.api.GameVersionTag
import dev.hivens.catalogue.api.LoaderTag
import dev.hivens.catalogue.api.ProjectHit
import dev.hivens.catalogue.api.ProjectListing
import dev.hivens.catalogue.api.SearchFilter
import dev.hivens.core.api.dto.modrinth.ModrinthCategoryTag
import dev.hivens.core.api.dto.modrinth.ModrinthGameVersion
import dev.hivens.core.api.dto.modrinth.ModrinthLoaderTag
import dev.hivens.core.api.dto.modrinth.ModrinthSearchHit
import dev.hivens.launcher.modrinth.ModrinthClient
import dev.hivens.catalogue.api.BuildRuntime
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectBuilds
import dev.hivens.catalogue.api.ProjectDetails
import dev.hivens.catalogue.api.VersionChannel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import dev.hivens.launcher.modrinth.FilterField as ClientField
import dev.hivens.launcher.modrinth.SearchFilter as ClientFilter

/**
 * What Modrinth answers as a project source: its search, narrowed by the catalogue's
 * filters and ordered by its sorts, the three lists the filters are built from, a
 * project's page and its builds. The catalogue's filters and project types are Modrinth's
 * own vocabulary, so the mapping is one to one.
 */
class ModrinthProjects(private val client: ModrinthClient) : ProjectListing {
    override val builds: ProjectBuilds = ModrinthBuilds(client)

    override suspend fun search(type: String, query: String, filters: Set<SearchFilter>, offset: Int, limit: Int, sort: BrowseSort): List<ProjectHit> =
        client.search(type, query, filters.map { it.toClient() }, offset, limit, sort.index).hits.map { it.toHit() }

    /** The three lists read side by side. */
    override suspend fun tags(): CatalogueTags = coroutineScope {
        val versions = async { client.gameVersions() }
        val categories = async { client.categoryTags() }
        val loaders = async { client.loaderTags() }
        catalogueTags(versions.await(), categories.await(), loaders.await())
    }

    override suspend fun gameVersions(): List<GameVersionTag> = client.gameVersions().map { it.toTag() }

    /** Without the people and the declarations, which are a request each. */
    override suspend fun project(id: String): ProjectDetails = client.resolveProject(id).toDetails()

    /** The project, then the project with what its author declares and who is credited. */
    override fun projectStream(id: String): Flow<ProjectDetails> = flow {
        val facts = project(id)
        emit(facts)
        coroutineScope {
            val disclosures = async { orNothing("disclosures", facts.id) { client.disclosures(facts.id).disclosures.map { it.toView() } } }
            val creators = async { orNothing("members", facts.id) { creatorsOf(client.members(facts.id)) } }
            emit(facts.copy(disclosures = disclosures.await(), creators = creators.await()))
        }
    }

    /** A page is whole without either list, so a refusal leaves it out and is logged. */
    private suspend fun <T> orNothing(what: String, id: String, read: suspend () -> List<T>): List<T> = try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.debug("no {} for {}", what, id, e)
        emptyList()
    }

    private companion object {
        val log: Logger = LoggerFactory.getLogger(ModrinthProjects::class.java)
    }
}

/** The builds of Modrinth's projects: its version lists, and its answers by a file's sha1. */
class ModrinthBuilds(private val client: ModrinthClient) : ProjectBuilds {
    override suspend fun of(projectId: String): List<ProjectBuild> = client.listVersions(projectId).map { it.toBuild() }

    override suspend fun build(projectId: String, buildId: String): ProjectBuild = client.resolveVersion(projectId, buildId).toBuild()

    override suspend fun identify(sha1s: Collection<String>): Map<String, ProjectBuild> =
        client.versionsForHashes(sha1s.toList()).mapValues { (_, version) -> version.toBuild() }

    override suspend fun newer(sha1s: Collection<String>, runtime: BuildRuntime, channels: Set<VersionChannel>): Map<String, List<ProjectBuild>> =
        client.latestForHashes(sha1s.toList(), loadersOf(runtime), listOf(runtime.mcVersion), channels.map { it.wire })
            .mapValues { (_, versions) -> versions.map { it.toBuild() } }
}

internal fun FilterField.toClient(): ClientField = when (this) {
    FilterField.GameVersion -> ClientField.GameVersion
    FilterField.Loader -> ClientField.Loader
    FilterField.Category -> ClientField.Category
    FilterField.Resolution -> ClientField.Resolution
    FilterField.Environment -> ClientField.Environment
    FilterField.OpenSource -> ClientField.OpenSource
    FilterField.Disclosure -> ClientField.Disclosure
    FilterField.Project -> ClientField.Project
}

internal fun SearchFilter.toClient(): ClientFilter = ClientFilter(field.toClient(), value, excluded)

internal fun ModrinthSearchHit.toHit(): ProjectHit = ProjectHit(
    projectId = projectId,
    slug = slug,
    title = title,
    description = description,
    iconUrl = iconUrl,
    categories = categories,
    featuredGallery = featuredGallery,
    gallery = gallery,
    author = author,
    downloads = downloads,
    follows = follows,
    dateModified = dateModified,
    dateCreated = dateCreated,
    displayCategories = displayCategories,
)

internal fun ModrinthGameVersion.toTag(): GameVersionTag = GameVersionTag(version, versionType, major, date)

/** The markup of the `modded` icon has a stray backslash before the end of its first tag, and no SVG reader takes it. */
internal fun ModrinthCategoryTag.toTag(): CategoryTag = CategoryTag(name, projectType, header, icon.replace("\\>", ">"))

internal fun ModrinthLoaderTag.toTag(): LoaderTag = LoaderTag(name, supportedProjectTypes, icon)

internal fun catalogueTags(versions: List<ModrinthGameVersion>, categories: List<ModrinthCategoryTag>, loaders: List<ModrinthLoaderTag>): CatalogueTags =
    CatalogueTags(versions.map { it.toTag() }, categories.map { it.toTag() }, loaders.map { it.toTag() })
