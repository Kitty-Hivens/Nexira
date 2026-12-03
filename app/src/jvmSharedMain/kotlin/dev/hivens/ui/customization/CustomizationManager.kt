package dev.hivens.ui.customization

import dev.hivens.core.io.readUtf8
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path

/** Reads customization.json, which a build before the rail's own selection wrote and nothing writes now. */
class CustomizationManager(configPath: Path, private val json: Json) {
    private val log = LoggerFactory.getLogger(CustomizationManager::class.java)
    private val settingsFile = configPath.resolve("customization.json")

    fun load(): CustomizationSettings {
        if (!Files.exists(settingsFile)) return CustomizationSettings()
        return try {
            json.decodeFromString<CustomizationSettings>(readUtf8(settingsFile))
        } catch (e: Exception) {
            log.error("Failed to load customization settings", e)
            CustomizationSettings()
        }
    }
}
