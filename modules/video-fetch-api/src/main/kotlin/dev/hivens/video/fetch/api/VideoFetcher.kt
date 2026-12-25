package dev.hivens.video.fetch.api

import dev.hivens.module.api.ModuleContribution
import dev.hivens.services.LevelServices
import java.nio.file.Path

/**
 * Something that fetches videos from one kind of place, brought by a module. A kind of contribution the fetching module
 * takes: it keeps the files, and asks the first fetcher that [takes] an address.
 */
interface VideoFetcher : ModuleContribution {
    /** Whether [url] is for it, by the address alone. */
    fun takes(url: String): Boolean

    /**
     * What is at [url], asked before it is fetched. One that has only the file to give knows nothing of it. [report] and
     * [services] as in [fetch].
     */
    suspend fun about(url: String, services: LevelServices, report: (VideoFetch.Running) -> Unit): VideoAbout = VideoAbout()

    /**
     * Fetches the video at [url] in [quality], one of those [about] told or null where it told none, into [target] and returns the file, or throws. [report] is told each step, and [services]
     * are its own module's. Cancelled, it stops what it started, and may leave a file [VideoTarget.isLeftover] knows for
     * the next time to go on from.
     */
    suspend fun fetch(url: String, quality: Int?, target: VideoTarget, services: LevelServices, report: (VideoFetch.Running) -> Unit): Path
}

/** Where a fetched video goes: into [folder], as [name] and an extension. */
class VideoTarget(val folder: Path, val name: String) {
    /** The file with [extension], or without one where it is empty. */
    fun file(extension: String): Path = folder.resolve(if (extension.isEmpty()) name else "$name.$extension")

    /** The finished file among [names], those of the files in [folder], or null. */
    fun finished(names: Iterable<String>): String? = names.firstOrNull { it.substringBefore('.') == name && !isLeftover(it) }

    companion object {
        /** Whether a file of this name is what a fetch works in and no video: only a name and at most one plain extension is. */
        fun isLeftover(fileName: String): Boolean {
            val extension = fileName.substringAfter('.', "")
            return extension.length > 5 || !extension.all(Char::isLetterOrDigit) || extension.lowercase() in WORKING
        }

        private val WORKING = setOf("part", "ytdl", "temp", "tmp", "state")
    }
}
