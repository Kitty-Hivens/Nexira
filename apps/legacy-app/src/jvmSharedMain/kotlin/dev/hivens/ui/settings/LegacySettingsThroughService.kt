package dev.hivens.ui.settings

import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.data.SettingsData
import dev.hivens.settings.files.LegacySettings
import dev.hivens.settings.files.LegacySettingsFile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.nio.file.Path

/**
 * [file] as the settings service keeps it: read directly, and written through [service], so the copy
 * it holds in memory has the fields too and its next save does not put back what they were.
 */
class LegacySettingsThroughService(
    private val file: Path,
    private val service: ISettingsService,
    private val json: Json,
) : LegacySettings {
    override fun read(): JsonObject? = LegacySettingsFile(file).read()

    override fun write(fields: Map<String, JsonElement>) {
        service.updateSettings { current ->
            // The service writes a default only for a field the file holds already, and a mirrored one belongs there whatever
            // its value. Put in here, since nothing else writes the file while the service runs this.
            val former = LegacySettingsFile(file)
            if (former.read()?.keys?.containsAll(fields.keys) != true) former.write(fields)
            val now = json.encodeToJsonElement(SettingsData.serializer(), current).jsonObject
            json.decodeFromJsonElement(SettingsData.serializer(), JsonObject(now + fields))
        }
    }
}
