package dev.hivens.video.fetch

import dev.hivens.services.LevelServices
import dev.hivens.services.get
import dev.hivens.transfer.SkipIfPresent
import dev.hivens.transfer.Transfer
import dev.hivens.transfer.TransferEngine
import dev.hivens.video.fetch.api.VideoAddress
import dev.hivens.video.fetch.api.VideoFetch
import dev.hivens.video.fetch.api.VideoFetcher
import dev.hivens.video.fetch.api.VideoTarget
import dev.hivens.video.fetch.api.videoAddress
import java.nio.file.Path

/** Fetches a video that is a file at its address. A stopped transfer is gone on with the next time. */
internal object FileFetcher : VideoFetcher {
    override val id: String = "video.fetch.file"
    override val label: String = "video.fetch.name"

    override fun takes(url: String): Boolean = videoAddress(url) == VideoAddress.File

    override suspend fun fetch(url: String, quality: Int?, target: VideoTarget, services: LevelServices, report: (VideoFetch.Running) -> Unit): Path {
        val file = target.file(url.substringBefore('?').substringBefore('#').substringAfterLast('.').lowercase())
        report(VideoFetch.Downloading(0L, 0L))
        services.get<TransferEngine>().fetch(Transfer(url = url, dest = file, skip = SkipIfPresent.Never)) { done, total ->
            report(VideoFetch.Downloading(done, total))
        }
        return file
    }
}
