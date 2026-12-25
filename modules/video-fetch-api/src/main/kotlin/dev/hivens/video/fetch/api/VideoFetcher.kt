package dev.hivens.video.fetch.api

import dev.hivens.module.api.ModuleContribution
import dev.hivens.services.LevelServices
import java.nio.file.Path
import java.util.Locale

/**
 * Something that fetches videos from one kind of place, brought by a module. A kind of contribution the fetching module
 * takes: it keeps the files, and asks the first fetcher that [takes] an address.
 */
interface VideoFetcher : ModuleContribution {
    /** Whether [url] is for it, by the address alone. */
    fun takes(url: String): Boolean

    /**
     * What the answer of [about] depends on beside the page, a program on this machine for one, or null for nothing. It is
     * kept with the answer, and where it has changed since, the page is asked again.
     */
    suspend fun dependsOn(services: LevelServices): String? = null

    /**
     * What is at [url], asked before it is fetched. One that has only the file to give knows nothing of it. [report] and
     * [services] as in [fetch].
     */
    suspend fun about(url: String, services: LevelServices, report: (VideoFetch.Running) -> Unit): VideoAbout = VideoAbout()

    /**
     * Fetches the video at [url] in [quality], one of those [about] told or null where it told none, into [target] and returns the file, or throws. [report] is told each step, and [services]
     * are its own module's. Cancelled, it stops what it started, and may leave files under
     * the name of [target] for the next time to go on from. They take their part of the room the videos have.
     */
    suspend fun fetch(url: String, quality: Int?, target: VideoTarget, services: LevelServices, report: (VideoFetch.Running) -> Unit): Path
}

/** Where a fetched video goes: into [folder], as [name] and an extension. */
class VideoTarget(val folder: Path, val name: String) {
    /** The file with [extension], or without one where it is empty. */
    fun file(extension: String): Path = folder.resolve(if (extension.isEmpty()) name else "$name.$extension")

    /**
     * The finished file among [names], those of the files in [folder], or null: the name with the extension of a video, or
     * with none. What a fetch works in has another one, and so has a picture or a sound that was written beside the video.
     */
    fun finished(names: Iterable<String>): String? = names.firstOrNull { it.substringBefore('.') == name && isVideo(it) }

    private fun isVideo(fileName: String): Boolean = fileName.substringAfter('.', "").lowercase(Locale.ROOT).let { it.isEmpty() || it in EXTENSIONS }
}
