package dev.hivens.pack.mods

import dev.hivens.pack.scan.pathIn
import dev.hivens.pack.scan.InstalledContent
import dev.hivens.pack.scan.InstanceContentScanner
import dev.hivens.pack.content.ContentRef
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectBuilds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Path

/**
 * What an instance holds, file by file, and which build of a source each file is.
 *
 * One reading for every question of that shape: whether a project is already
 * installed, which file to replace when another build of it is chosen, whether a
 * name is taken. They used to be asked of `mods/` alone, so a resource pack
 * installed a minute earlier read as absent.
 *
 * Nothing is written into the instance. The hashes come through [hashOf], which
 * in the app is the file-hash cache kept beside the other caches, so a folder that
 * has not changed is not read again. The source is asked once per reading, for
 * every file at once, and only the source the reader names: the digests of a
 * folder say what a person plays, and no other source is told them.
 */
internal class InstalledIndex(
    private val scanner: InstanceContentScanner,
    /** The file's sha1, or null when it cannot be read. */
    private val hashOf: suspend (Path) -> String?,
) {
    private val log = LoggerFactory.getLogger(InstalledIndex::class.java)

    /**
     * One file: where it is, its bytes by hash, the build it is when the source
     * knows, whether it is on, and the mod ids it puts in the game, nested jars
     * included, lowercased.
     */
    data class Entry(
        val ref: ContentRef,
        val sha1: String,
        val version: ProjectBuild?,
        val enabled: Boolean,
        val provides: Set<String> = emptySet(),
    ) {
        val projectId: String? get() = version?.projectId
    }

    /**
     * A reading. [complete] is false when the folders could not be listed, an archive
     * in them could not be read or hashed, or the source could not be asked. The last
     * leaves every [Entry.version] null and [projects] empty: a folder nobody could
     * identify, not a folder holding nothing. An empty folder is complete, since
     * there was nothing to ask about.
     */
    class Snapshot(val entries: List<Entry>, val complete: Boolean) {
        val projects: Set<String> = entries.mapNotNullTo(LinkedHashSet()) { it.projectId }

        /** Every file of [projectId], enabled ones first. */
        fun of(projectId: String): List<Entry> =
            entries.filter { it.projectId == projectId }.sortedByDescending { it.enabled }

        /** A file holding exactly these bytes, whatever it is called and wherever it sits. */
        fun withSha1(sha1: String): Entry? = entries.firstOrNull { it.sha1.equals(sha1, ignoreCase = true) }

        /** The file at [ref], on or off. */
        fun at(ref: ContentRef): Entry? = entries.firstOrNull { it.ref == ref }
    }

    /** A reading of [instanceDir] with every file [source] knows named by the build it is. */
    suspend fun read(instanceDir: Path, source: ProjectBuilds): Snapshot = withContext(Dispatchers.IO) {
        val local = hashed(instanceDir)
        var complete = local.complete
        val versions = try {
            source.identify(local.files.map { it.second })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("could not identify the content of {}: {}", instanceDir, e.message)
            complete = false
            emptyMap()
        }
        local.snapshot(complete) { versions[it] }
    }

    /**
     * A reading that only answers for one project: which of the instance's files are
     * builds [listing] names, matched on the sha1 every build publishes for its files.
     *
     * Nothing leaves the machine. [read] has to ask the source because it names
     * every file, and that is a question about one pack the player is installing
     * into. Asking whether a single project is already somewhere needs only that
     * project's own build list, which the caller has already fetched, so the hashes
     * of every other pack, a SmartyCraft or mirror pack's included, stay here.
     *
     * Entries the listing does not name carry no version, as a file the source
     * did not recognise does in [read]. Complete means every file was seen and
     * hashed: an unread file could be a build of this very project.
     */
    suspend fun readAgainst(instanceDir: Path, listing: List<ProjectBuild>): Snapshot = withContext(Dispatchers.IO) {
        val byHash = HashMap<String, ProjectBuild>()
        for (v in listing) for (f in v.files) f.sha1?.let { byHash.putIfAbsent(it.lowercase(), v) }
        val local = hashed(instanceDir)
        local.snapshot(local.complete) { byHash[it.lowercase()] }
    }

    /** The instance's content files with their hashes, and whether every one was seen and hashed. */
    private class Hashed(val files: List<Pair<InstalledContent, String>>, val complete: Boolean) {
        fun snapshot(complete: Boolean, versionOf: (String) -> ProjectBuild?) = Snapshot(
            entries = files.map { (c, hash) ->
                Entry(ContentRef(c.kind, c.fileName), hash, versionOf(hash), c.enabled, c.provides.mapTo(HashSet()) { it.id.lowercase() })
            },
            complete = complete,
        )
    }

    private suspend fun hashed(instanceDir: Path): Hashed {
        // A folder that could not be listed, or a file that could not be hashed, is
        // a reading with a hole in it, and says so: read as complete it would let an
        // install place a second build beside a file it could not see.
        var complete = true
        val items = try {
            val report = scanner.scanReport(instanceDir)
            // An archive whose metadata did not parse is skipped by the scan and still
            // loaded by the game, so it is a file this reading cannot see.
            if (report.unreadable.isNotEmpty()) {
                log.warn("{} archive(s) in {} could not be read: {}", report.unreadable.size, instanceDir, report.unreadable.map { it.fileName })
                complete = false
            }
            report.items
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("could not scan {}: {}", instanceDir, e.message)
            complete = false
            emptyList()
        }
        val files = items.mapNotNull { c -> hashOf(c.pathIn(instanceDir))?.let { c to it } }
        if (files.size < items.size) complete = false
        return Hashed(files, complete)
    }
}
