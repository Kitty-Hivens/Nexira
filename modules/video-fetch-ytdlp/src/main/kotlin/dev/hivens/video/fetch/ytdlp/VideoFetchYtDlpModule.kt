package dev.hivens.video.fetch.ytdlp

import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.services.LevelServices
import dev.hivens.services.get
import dev.hivens.transfer.TransferEngine
import dev.hivens.video.fetch.api.VideoAbout
import dev.hivens.video.fetch.api.VideoAddress
import dev.hivens.video.fetch.api.VideoFetch
import dev.hivens.video.fetch.api.VideoFetchApi
import dev.hivens.video.fetch.api.VideoFetcher
import dev.hivens.video.fetch.api.VideoTarget
import dev.hivens.video.fetch.api.videoAddress
import java.nio.file.Path

/** yt-dlp as a fetcher of the video fetching API, for the pages of video services. */
object VideoFetchYtDlpModule : CompiledModule {
    /** Where the program is kept, under the data directory, as before the module. */
    const val TOOLS: String = "tools"

    override val id: String = "nexira.video.fetch.ytdlp"
    override val name: String = "video.fetch.ytdlp.name"
    override val strings: ModuleStrings = ModuleStrings.resources(VideoFetchYtDlpModule::class.java, id)
    override val requires: Map<String, ApiVersion> = mapOf(VideoFetchApi.ID to VideoFetchApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Tools, PageFetcher)

    private object Tools : KeyContribution {
        override val id: String = "video.fetch.ytdlp.files"
        override val label: String = "yt-dlp"
        override fun declare(keys: ModuleKeys) = keys.files(TOOLS)
    }
}

internal object PageFetcher : VideoFetcher {
    override val id: String = "video.fetch.ytdlp"
    override val label: String = "video.fetch.ytdlp.name"

    @Volatile
    private var program: YtDlp? = null

    override fun takes(url: String): Boolean = videoAddress(url) == VideoAddress.Page

    override suspend fun dependsOn(services: LevelServices): String? = programOf(services).dependsOn()

    override suspend fun about(url: String, services: LevelServices, report: (VideoFetch.Running) -> Unit): VideoAbout =
        programOf(services).about(url, report)

    override suspend fun fetch(url: String, quality: Int?, target: VideoTarget, services: LevelServices, report: (VideoFetch.Running) -> Unit): Path =
        programOf(services).fetch(url, quality, target, report)

    @Synchronized
    private fun programOf(services: LevelServices): YtDlp =
        program ?: YtDlp(services.get<HostFiles>().claimed(VideoFetchYtDlpModule.TOOLS), services.get<TransferEngine>()).also { program = it }
}
