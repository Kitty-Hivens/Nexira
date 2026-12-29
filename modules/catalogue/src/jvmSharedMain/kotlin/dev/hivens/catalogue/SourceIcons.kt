package dev.hivens.catalogue

import dev.hivens.cache.Cache
import dev.hivens.catalogue.api.ProjectFile
import dev.hivens.catalogue.api.ProjectIcons
import dev.hivens.catalogue.api.ProjectListing
import dev.hivens.catalogue.api.ProjectRef
import dev.hivens.catalogue.api.ProjectSources
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

/**
 * [ProjectIcons], asked of [sources].
 *
 * A file whose project is named is asked of that project's source. Any other, and one whose source is not brought in, is
 * looked for by its digest at one source alone, the one Browse searches its type in, as its updates are: the digests of a
 * folder say what a person plays.
 *
 * An answer is kept on disk, "there is none" among them as an empty text, so a file no source knows is not asked about at
 * every start. A failure is neither kept nor answered but thrown. The list that asks runs on a composition, so leaving the
 * page cancels what is in flight, and the file a person has just installed is the one still in flight: written down as
 * having no picture, it alone would have kept a letter in its place.
 */
class SourceIcons(
    private val sources: ProjectSources,
    /** The file's sha1, or null where it cannot be read. */
    private val hashOf: suspend (file: Path) -> String?,
    private val byFile: Cache<String>,
    private val byProject: Cache<String>,
) : ProjectIcons {

    /** The answers of this run, which can be read without suspending: that is what lets a row draw a picture in its first frame. */
    private val answered = ConcurrentHashMap<String, String>()

    override fun known(file: ProjectFile): String? = answered[file.key]?.ifEmpty { null }

    override suspend fun of(file: Path, type: String): String? = hashOf(file)?.let { of(ProjectFile(type, it)) }

    override suspend fun of(file: ProjectFile): String? {
        val key = file.key
        answered[key]?.let { return it.ifEmpty { null } }
        val found = try {
            lookFor(file)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("The picture of {} could not be looked for: {}", key, e.message)
            throw e
        } ?: return null
        answered[key] = found
        return found.ifEmpty { null }
    }

    /** The answer for [file], empty where there is no picture, or null where there is nobody to ask, which is no answer. */
    private suspend fun lookFor(file: ProjectFile): String? {
        val project = file.project
        val own = project?.let { sources.projects(it.source) }
        if (project != null && own != null) return iconOf(project, own)
        val source = sources.searching(file.type) ?: return null
        if (file.sha1.isBlank()) return null
        return byFile.get("${file.type}/${file.sha1}") {
            val build = source.listing.builds?.identify(listOf(file.sha1))?.get(file.sha1)
            if (build == null) "" else iconOf(ProjectRef(source.id, build.projectId), source.listing)
        }
    }

    private suspend fun iconOf(project: ProjectRef, listing: ProjectListing): String =
        byProject.get(project.key) { listing.project(project.id).iconUrl.orEmpty() }

    private val ProjectRef.key: String get() = "$source/$id"

    private val ProjectFile.key: String get() = project?.key ?: "$type/$sha1"

    private companion object {
        val log = LoggerFactory.getLogger(SourceIcons::class.java)
    }
}
