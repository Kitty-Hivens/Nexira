package dev.hivens.backgrounds

import dev.hivens.background.api.BackgroundSettings
import dev.hivens.services.SettingsChange
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.io.path.readText

/**
 * The wallpaper's settings, the one copy everything reads, and their [file], or for the run where there is none.
 *
 * A change is live at once. [save] runs a write where the host runs its own, one after another, and what is written is
 * the settings as they stand by then: a slider changes them at every step of a drag, and the steps that land while one
 * write waits are one write.
 */
internal class WallpaperSettings(private val file: Path?, private val save: (content: () -> String) -> Unit) {
    private val state = MutableStateFlow(read())
    val value: StateFlow<BackgroundSettings> = state.asStateFlow()

    private val waiting = AtomicBoolean(false)

    fun update(change: SettingsChange<BackgroundSettings>) {
        val before = state.value
        state.update(change::apply)
        if (state.value == before || !waiting.compareAndSet(false, true)) return
        save {
            // Let go of before the value is read, so a change made after it asks for a write of its own.
            waiting.set(false)
            json.encodeToString(BackgroundSettings.serializer(), state.value)
        }
    }

    private fun read(): BackgroundSettings {
        if (file == null || !Files.exists(file)) return BackgroundSettings()
        return try {
            json.decodeFromString(BackgroundSettings.serializer(), file.readText())
        } catch (e: Exception) {
            log.warn("The wallpaper's settings in {} could not be read, and the defaults stand in", file, e)
            BackgroundSettings()
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger(WallpaperSettings::class.java)
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true; prettyPrint = true }
    }
}
