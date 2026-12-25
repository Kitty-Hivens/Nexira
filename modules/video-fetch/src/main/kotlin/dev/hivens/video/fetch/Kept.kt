package dev.hivens.video.fetch

import dev.hivens.services.SettingsDomain
import dev.hivens.video.fetch.api.VideoAbout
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

/** [VideoAbout] as it is kept beside the videos. */
@Serializable
private data class KeptAbout(val title: String? = null, val by: String? = null, val picture: String? = null, val qualities: List<Int> = emptyList())

internal fun VideoAbout.written(): String = Json.encodeToString(KeptAbout(title, by, pictureUrl, qualities))

/** Throws where [json] is not what [written] wrote. */
internal fun aboutFrom(json: String): VideoAbout = LENIENT.decodeFromString<KeptAbout>(json).let { VideoAbout(it.title, it.by, it.picture, it.qualities) }

private val LENIENT = Json { ignoreUnknownKeys = true }
