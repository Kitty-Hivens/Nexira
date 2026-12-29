package dev.hivens.backgrounds

import dev.hivens.background.api.BackgroundSettings
import dev.hivens.background.api.WallpaperIntake
import dev.hivens.filepicker.api.PickedFile
import dev.hivens.services.SettingsChange
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

/**
 * Takes a picked file in as the wallpaper: where it lies if the system gave its path, copied into [folder] if it did not,
 * and made smaller once by whatever draws it where it is taller than the screen.
 *
 * One file at a time, on the app's [scope]. Another picked meanwhile takes its place, and the last one picked is the one set.
 */
internal class PickedWallpaper(
    private val folder: Path,
    private val reader: WallpaperReader,
    private val tallest: () -> Int,
    private val change: (SettingsChange<BackgroundSettings>) -> Unit,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : WallpaperIntake {
    private val working = MutableStateFlow(false)
    override val busy: StateFlow<Boolean> = working.asStateFlow()
    private var running: Job? = null

    @Synchronized
    override fun take(picked: PickedFile?) {
        val before = running
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                before?.cancelAndJoin()
                set(picked)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn("The picked wallpaper could not be taken in, and the one before stays", e)
            } finally {
                done(coroutineContext.job)
            }
        }
        running = job
        working.value = true
        val _ = job.start()
    }

    @Synchronized
    override fun cancel() {
        running?.cancel()
    }

    @Synchronized
    private fun done(job: Job) {
        if (running === job) working.value = false
    }

    private suspend fun set(picked: PickedFile?) {
        if (picked == null) {
            change { it.copy(imagePath = null, enabled = false) }
            return withContext(io) { sweep(keep = null) }
        }
        val file = picked.path?.let(Paths::get) ?: runInterruptible(io) { copied(picked) }
        val fitted = fitted(file)
        change { it.copy(imagePath = fitted.toString(), enabled = true) }
        withContext(io) { sweep(keep = fitted) }
    }

    private suspend fun fitted(file: Path): Path {
        val media = withContext(io) { reader.mediaFor(file) } ?: return file
        return try {
            media.fitted(file, tallest(), folder)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("{} is not made smaller and plays as it is", file, e)
            file
        }
    }

    private fun copied(picked: PickedFile): Path {
        Files.createDirectories(folder)
        val copy = folder.resolve("wallpaper-${System.nanoTime()}.${picked.extension.ifBlank { "img" }}")
        picked.openStream().use { input -> Files.copy(input, copy) }
        return copy
    }

    /**
     * Clears [folder] of every copy but [keep]. The scaled pictures are the reader's to replace. One still held, as Windows
     * holds the video that plays until now, stays for the next time.
     */
    private fun sweep(keep: Path?) {
        if (!Files.isDirectory(folder)) return
        Files.newDirectoryStream(folder) { it.isRegularFile() && it.name != keep?.name && !it.name.startsWith(WallpaperReader.COPY_PREFIX) }.use { left ->
            left.forEach { copy ->
                val _ = runCatching { Files.deleteIfExists(copy) }.onFailure { log.info("{} is held and stays for now: {}", copy.name, it.toString()) }
            }
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger(PickedWallpaper::class.java)
    }
}
