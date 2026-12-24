package dev.hivens.music

import dev.hivens.player.api.RepeatMode
import dev.hivens.services.SettingsDomain
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull

/** What the music comes back to at the next start: how loud, which files, which of them was loaded and how it repeats. */
@Serializable
internal data class MusicSettings(
    val volume: Float = 1f,
    /** Paths on this machine. A file that is gone is left out when the queue is read. */
    val queue: List<String> = emptyList(),
    /** The entry of [queue] that was loaded, or -1. */
    val index: Int = -1,
    val repeat: RepeatMode = RepeatMode.Off,
)

/** `settings/music.json`. The launcher kept all but the repeat in its one settings file before, and an older build still does. */
internal object MusicSettingsDomain : SettingsDomain<MusicSettings>("music", MusicSettings.serializer()) {
    private const val VOLUME = "audioVolume"
    private const val QUEUE = "audioQueue"
    private const val INDEX = "audioQueueIndex"

    override fun defaults(): MusicSettings = MusicSettings()

    override fun imported(legacy: JsonObject, current: MusicSettings?): MusicSettings? {
        if (listOf(VOLUME, QUEUE, INDEX).none { it in legacy }) return null
        val base = current ?: MusicSettings()
        return base.copy(
            volume = (legacy[VOLUME] as? JsonPrimitive)?.floatOrNull ?: base.volume,
            queue = (legacy[QUEUE] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: base.queue,
            index = (legacy[INDEX] as? JsonPrimitive)?.intOrNull ?: base.index,
        )
    }

    override fun mirrored(value: MusicSettings): Map<String, JsonElement> = mapOf(
        VOLUME to JsonPrimitive(value.volume),
        QUEUE to JsonArray(value.queue.map(::JsonPrimitive)),
        INDEX to JsonPrimitive(value.index),
    )
}
