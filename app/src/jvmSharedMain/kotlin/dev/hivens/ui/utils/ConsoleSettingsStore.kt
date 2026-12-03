package dev.hivens.ui.utils

import dev.hivens.core.io.AtomicFiles
import dev.hivens.core.io.readUtf8
import dev.hivens.ui.bootstrap.RecoveryIo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import dev.hivens.console.api.ConsoleSettings
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import kotlin.time.Duration.Companion.milliseconds

/**
 * The one owner of `console.json`.
 *
 * Three surfaces read these preferences -- Settings > Console, the standalone
 * console window and the pack's Logs tab -- and each used to load the file into
 * state of its own and write the whole record back on any edit. The shell's copy
 * was taken once at startup and never reloaded, so an edit made in Settings never
 * reached a running console, and the next flip of a switch in that console wrote
 * the startup copy back over the rules Settings had added. One published value
 * means an edit is seen everywhere the moment it is made, and the next edit is
 * built on the value every surface is already rendering.
 *
 * Persistence is debounced: the sliders report continuously while dragged, and a
 * durable write per pointer sample is both wasted and felt. The published value
 * is live regardless, so a killed tail loses at most the last quarter second of a
 * drag -- the same trade the background settings make.
 */
class ConsoleSettingsStore(
    configPath: Path,
    private val json: Json,
    private val scope: CoroutineScope,
    /** Where the write itself runs. A test drives it on its own scheduler. */
    private val writeDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val log = LoggerFactory.getLogger(ConsoleSettingsStore::class.java)
    private val settingsFile = configPath.resolve("console.json")

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<ConsoleSettings> = _settings.asStateFlow()

    private var writer: Job? = null

    /** The value the debounced write has not put on disk yet, if any. */
    @Volatile private var unwritten: ConsoleSettings? = null

    init {
        // A quit right after a toggle is a discrete edit, not a drag tail: the
        // debounce must not be what loses it. The scope this store writes on is
        // cancelled by its own shutdown hook, so the flush is a hook of its own --
        // the same shape the pack registry uses to close its environment.
        Runtime.getRuntime().addShutdownHook(Thread({ flush() }, "console-settings-flush"))
    }

    /** The value every surface renders from right now. */
    val current: ConsoleSettings get() = _settings.value

    /** Publish an edit and persist it. Bounded knobs are clamped on the way in. */
    fun update(next: ConsoleSettings) {
        val coerced = next.coerced()
        _settings.value = coerced
        unwritten = coerced
        writer?.cancel()
        writer = scope.launch {
            delay(WRITE_DEBOUNCE_MS.milliseconds)
            withContext(writeDispatcher) { save(coerced) }
            if (unwritten == coerced) unwritten = null
        }
    }

    private fun load(): ConsoleSettings {
        if (!Files.exists(settingsFile)) return ConsoleSettings()
        return try {
            json.decodeFromString<ConsoleSettings>(readUtf8(settingsFile)).coerced()
        } catch (e: Exception) {
            log.error("Failed to load console settings", e)
            ConsoleSettings()
        }
    }

    /** Write whatever the debounce still owes. Idempotent; runs on the caller's thread. */
    fun flush() {
        unwritten?.let {
            unwritten = null
            save(it)
        }
    }

    private fun save(settings: ConsoleSettings) {
        // The recovery surface deleted this file to put the console back to its
        // defaults. Writing the copy in memory would undo that at the next start,
        // the debounce or the shutdown hook bringing back what was reset.
        if (RecoveryIo.stateWasReset) {
            log.debug("Console settings were reset from the recovery surface -- not writing the in-memory copy back")
            return
        }
        try {
            AtomicFiles.writeString(settingsFile, json.encodeToString(settings))
        } catch (e: Exception) {
            log.error("Failed to save console settings", e)
        }
    }

    private companion object {
        const val WRITE_DEBOUNCE_MS = 250L
    }
}
