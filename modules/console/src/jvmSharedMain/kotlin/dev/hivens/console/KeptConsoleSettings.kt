package dev.hivens.console

import dev.hivens.console.api.ConsoleSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.io.path.readText

/**
 * How the console draws, the one copy every surface that shows it reads, and its [file], or for the run where there is none.
 *
 * A change is live at once. [save] runs a write where the host runs its own, one after another, and what is written is
 * the settings as they stand by then, so the steps of a slider that land while one write waits are one write.
 */
internal class KeptConsoleSettings(private val file: Path?, private val save: (content: () -> String) -> Unit) {
    private val state = MutableStateFlow(read())
    val value: StateFlow<ConsoleSettings> = state.asStateFlow()

    private val waiting = AtomicBoolean(false)

    fun update(next: ConsoleSettings) {
        val coerced = next.coerced()
        if (state.value == coerced) return
        state.value = coerced
        if (!waiting.compareAndSet(false, true)) return
        save {
            // Let go of before the value is read, so a change made after it asks for a write of its own.
            waiting.set(false)
            json.encodeToString(ConsoleSettings.serializer(), state.value)
        }
    }

    private fun read(): ConsoleSettings {
        if (file == null || !Files.exists(file)) return ConsoleSettings()
        return try {
            json.decodeFromString(ConsoleSettings.serializer(), file.readText()).coerced()
        } catch (e: Exception) {
            log.warn("The console's settings in {} could not be read, and the defaults stand in", file, e)
            ConsoleSettings()
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger(KeptConsoleSettings::class.java)
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    }
}
