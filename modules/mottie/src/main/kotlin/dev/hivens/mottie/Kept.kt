package dev.hivens.mottie

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.hivens.files.AtomicFiles
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path

/**
 * What a person has set about Mottie herself, in a file of her own beside what the launchers share: her scheme is not
 * Andromeda's. What a newer Mottie wrote there and this one does not know stays as it was.
 */
class Kept(private val file: Path) {
    private var all: Map<String, JsonElement> = read()

    /** The light scheme and not a dark one. */
    var light by mutableStateOf(flag(LIGHT, false))
        private set

    /** Which dark one: black all through, for a screen that puts out what is black, or the grey one. */
    var black by mutableStateOf(flag(BLACK, false))
        private set

    /** Closing the window puts Mottie in the tray, where there is one. */
    var hides by mutableStateOf(flag(HIDES, true))
        private set

    /** How large everything is drawn, in hundredths. */
    var scale by mutableStateOf(((all[SCALE] as? JsonPrimitive)?.intOrNull ?: 100).coerceIn(SCALES))
        private set

    /** The page a start opens on, or null for the one Mottie was left on. */
    var opensOn by mutableStateOf(word(OPENS_ON))
        private set

    /** The page Mottie was left on. */
    var leftOn: String? = word(LEFT_ON)
        private set

    fun light(on: Boolean) { light = on; write(LIGHT, JsonPrimitive(on)) }
    fun black(on: Boolean) { black = on; write(BLACK, JsonPrimitive(on)) }
    fun hides(on: Boolean) { hides = on; write(HIDES, JsonPrimitive(on)) }
    fun scale(hundredths: Int) { scale = hundredths.coerceIn(SCALES); write(SCALE, JsonPrimitive(scale)) }
    fun opensOn(place: String?) { opensOn = place; write(OPENS_ON, JsonPrimitive(place)) }
    fun leftOn(place: String) { if (place != leftOn) { leftOn = place; write(LEFT_ON, JsonPrimitive(place)) } }

    private fun flag(name: String, otherwise: Boolean) = (all[name] as? JsonPrimitive)?.booleanOrNull ?: otherwise
    private fun word(name: String) = (all[name] as? JsonPrimitive)?.contentOrNull

    private fun read(): Map<String, JsonElement> = try {
        if (Files.exists(file)) Json.parseToJsonElement(Files.readString(file)).jsonObject else emptyMap()
    } catch (e: Exception) {
        log.warn("{} could not be read, so Mottie starts as she does for the first time", file, e)
        emptyMap()
    }

    private fun write(name: String, value: JsonElement) {
        all = all + (name to value)
        try {
            Files.createDirectories(file.parent)
            AtomicFiles.writeString(file, JsonObject(all).toString())
        } catch (e: Exception) {
            log.warn("{} could not be written, so what was set lasts until Mottie is closed", file, e)
        }
    }

    companion object {
        val SCALES = 80..150
        private const val LIGHT = "light"
        private const val BLACK = "black"
        private const val HIDES = "closeToTray"
        private const val SCALE = "scale"
        private const val OPENS_ON = "opensOn"
        private const val LEFT_ON = "leftOn"
        private val log = LoggerFactory.getLogger(Kept::class.java)!!
    }
}
