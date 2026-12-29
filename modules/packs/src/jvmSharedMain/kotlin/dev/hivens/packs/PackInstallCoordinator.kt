package dev.hivens.packs

import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.sources.SourceCannotException
import dev.hivens.packs.sources.SourceMissingException
import dev.hivens.packs.api.SourceBuild
import dev.hivens.packs.api.SourceOperation
import dev.hivens.packs.sources.SourceStatus
import dev.hivens.packs.sources.SourceWorks
import java.nio.file.Path

/**
 * Single entry point for installing a source's pack: hands the build to the installer of
 * the source [SourceBuild.origin] names, found through [sources]. Each source installs its
 * builds its own way and stamps its own origin on the record, so the update flow can find
 * newer builds later.
 *
 * A source whose module is not loaded is refused with [SourceMissingException], one that
 * is loaded and brings no installer with [SourceCannotException], and a pack of the core's
 * own as not supported. None of them is handed to another source.
 */
class PackInstallCoordinator(private val sources: SourceWorks) {
    suspend fun install(
        build: SourceBuild,
        // Invoked with the instance directory each installer reserves before it
        // writes, so a caller cancelling the install can delete exactly the
        // partial dir it left behind (see [PackInstallService]).
        onReserveDir: (Path) -> Unit = {},
        progress: (current: Int, total: Int, filename: String) -> Unit = { _, _, _ -> },
    ): PackInstance = when (val status = sources.status(build.origin)) {
        is SourceStatus.Loaded -> status.work.installer?.install(build, onReserveDir, progress)
            ?: throw SourceCannotException(build.origin, SourceOperation.Install)
        is SourceStatus.Missing -> throw SourceMissingException(status.origin)
        SourceStatus.None -> throw IllegalArgumentException("install from origin ${build.origin} is not supported")
    }
}
