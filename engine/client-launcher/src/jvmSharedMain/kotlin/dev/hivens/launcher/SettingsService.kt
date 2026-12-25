package dev.hivens.launcher

import dev.hivens.files.readUtf8
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.data.SettingsData
import dev.hivens.core.data.foldLegacyExperimentalGate
import dev.hivens.files.AtomicFiles
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/**
 * Reads and writes settings from both Compose UI threads (settings
 * screen recomposition) and IO coroutines (startup load, override
 * restore). Without coordination two concurrent saves could race the
 * file write and the UI could observe a half-applied SettingsData; all
 * cache access goes through the same monitor lock.
 *
 * The file has writers outside this object: the recovery surface switches modules
 * off and resets settings through the raw file while this process may still hold
 * its copy. [updateSettings] reads
 * the file again when it no longer holds what this object last read or wrote, so
 * a change made elsewhere is built on rather than written over. A module switched
 * off to get out of a crash loop came back on with the next track change.
 */
class SettingsService(
    private val json: Json,
    private val settingsFile: Path,
) : ISettingsService {

    private val log = LoggerFactory.getLogger(SettingsService::class.java)
    private val chosenOnly = Json(json) { encodeDefaults = false }
    private val lock = Any()
    @Volatile
    private var cachedSettings: SettingsData? = null

    /** The file's text when this object last read or wrote it, null when it was absent. */
    private var lastSeenText: String? = null

    init {
        synchronized(lock) { reload() }
    }

    override fun getSettings(): SettingsData = synchronized(lock) {
        if (cachedSettings == null) reload()
        cachedSettings ?: SettingsData()
    }

    override fun saveSettings(settings: SettingsData) {
        synchronized(lock) {
            cachedSettings = settings
            try {
                // Atomic: a torn write here is not a corrupt setting, it is every setting.
                val text = json.encodeToString(JsonObject.serializer(), fieldsOf(settings))
                AtomicFiles.writeString(settingsFile, text)
                lastSeenText = text
            } catch (e: IOException) {
                log.error("Failed to save settings", e)
            }
        }
    }

    /**
     * Caller must hold [lock]. What of [settings] goes into the file: every field the file holds already, and of the rest
     * only what is not the default.
     *
     * A field the file lacks was lost with an earlier file or never chosen. The modules mirror some of theirs there and put
     * a missing one back as their settings are opened, which for a module switched off is at some later start. A default
     * written before that is taken there for the choice of an older build, and replaces the module's own.
     */
    private fun fieldsOf(settings: SettingsData): JsonObject {
        val chosen = chosenOnly.encodeToJsonElement(SettingsData.serializer(), settings).jsonObject.keys
        val held = readTextOrNull()?.let { runCatching { json.parseToJsonElement(it).jsonObject.keys }.getOrNull() }.orEmpty()
        return JsonObject(json.encodeToJsonElement(SettingsData.serializer(), settings).jsonObject.filterKeys { it in chosen || it in held })
    }

    override fun updateSettings(transform: (SettingsData) -> SettingsData): SettingsData =
        synchronized(lock) {
            if (changedOnDisk()) {
                log.info("settings.json was changed by another writer; reading it again before this change")
                reload()
            }
            val next = transform(getSettings())
            saveSettings(next)
            next
        }

    /** Caller must hold [lock]. */
    private fun changedOnDisk(): Boolean = readTextOrNull() != lastSeenText

    private fun readTextOrNull(): String? = runCatching { readUtf8(settingsFile) }.getOrNull()

    /** Caller must hold [lock]. */
    private fun reload() {
        if (!Files.exists(settingsFile)) {
            cachedSettings = SettingsData()
            lastSeenText = null
            return
        }
        try {
            val text = readUtf8(settingsFile)
            lastSeenText = text
            // Fold on the way in, so every reader downstream sees knobs that already
            // account for the retired experimental master. The fold clears the legacy
            // flag, and the next save persists that.
            cachedSettings = foldLegacyExperimentalGate(json.decodeFromString<SettingsData>(text))
        } catch (e: Exception) {
            // What this process holds already is the last that could be read.
            val before = cachedSettings
            cachedSettings = before ?: SettingsData()
            setAside(e, goingOnWith = if (before == null) "the defaults" else "what was read before")
        }
    }

    /**
     * Caller must hold [lock]. Keeps a file that could not be read under a name of its own, since the next save writes over
     * it: one comma too many in an edit by hand cost everything the file held.
     */
    private fun setAside(cause: Exception, goingOnWith: String) {
        val kept = settingsFile.resolveSibling("${settingsFile.fileName}.unreadable-${System.currentTimeMillis()}")
        lastSeenText = null
        runCatching { Files.move(settingsFile, kept) }
            .onSuccess { log.error("{} could not be read and is kept as {}. Going on with {}", settingsFile, kept.fileName, goingOnWith, cause) }
            .onFailure { log.error("{} could not be read, nor set aside: {}", settingsFile, it.toString(), cause) }
    }

    companion object {
        /**
         * The file under the data directory, which is this service's own: it reads it, writes it and is the one
         * thing that knows its shape. It used to be a name in a shared table of file names, where a part that
         * wanted the settings had to name the table instead of the service.
         */
        const val FILE: String = "settings.json"
    }
}
