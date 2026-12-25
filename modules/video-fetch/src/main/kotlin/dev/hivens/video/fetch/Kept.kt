package dev.hivens.video.fetch

import dev.hivens.services.SettingsDomain
import dev.hivens.video.fetch.api.VideoAbout
import dev.hivens.video.fetch.api.VideoFetcher
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** `settings/video.json`. */
@Serializable
internal data class VideoSettings(
    /** 1080 for 1080p. The whole file is fetched before it plays, and one of 2160 is a gigabyte in ten minutes. */
    val quality: Int = 1080,
)

internal object VideoSettingsDomain : SettingsDomain<VideoSettings>("video", VideoSettings.serializer()) {
    override fun defaults(): VideoSettings = VideoSettings()
}

/** What a page said of its video, and what that answer depended on, see [VideoFetcher.dependsOn]. */
internal class Told(val about: VideoAbout, val dependedOn: String?)

/** [Told] as it is kept beside the videos. */
@Serializable
private data class KeptAbout(val title: String? = null, val by: String? = null, val picture: String? = null, val qualities: List<Int> = emptyList(), val dependedOn: String? = null)

internal fun Told.written(): String = Json.encodeToString(KeptAbout(about.title, about.by, about.pictureUrl, about.qualities, dependedOn))

/** Throws where [json] is not what [written] wrote. */
internal fun toldFrom(json: String): Told = LENIENT.decodeFromString<KeptAbout>(json).let { Told(VideoAbout(it.title, it.by, it.picture, it.qualities), it.dependedOn) }

private val LENIENT = Json { ignoreUnknownKeys = true }
