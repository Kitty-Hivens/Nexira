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

    /** The light scheme and not the dark one. */
    var light by mutableStateOf(flag(LIGHT, false))
        private set

    /** Closing the window puts Mottie in the tray, where there is one. */
    var hides by mutableStateOf(flag(HIDES, true))
        private set

    fun light(on: Boolean) { light = on; write(LIGHT, on) }
    fun hides(on: Boolean) { hides = on; write(HIDES, on) }

    private fun flag(name: String, otherwise: Boolean) = (all[name] as? JsonPrimitive)?.booleanOrNull ?: otherwise

    private fun read(): Map<String, JsonElement> = try {
        if (Files.exists(file)) Json.parseToJsonElement(Files.readString(file)).jsonObject else emptyMap()
    } catch (e: Exception) {
        log.warn("{} could not be read, so Mottie starts as she does for the first time", file, e)
        emptyMap()
    }

    private fun write(name: String, on: Boolean) {
        all = all + (name to JsonPrimitive(on))
        try {
            Files.createDirectories(file.parent)
            AtomicFiles.writeString(file, JsonObject(all).toString())
        } catch (e: Exception) {
            log.warn("{} could not be written, so what was set lasts until Mottie is closed", file, e)
        }
    }

    private companion object {
        const val LIGHT = "light"
        const val HIDES = "closeToTray"
        val log = LoggerFactory.getLogger(Kept::class.java)!!
    }
}
