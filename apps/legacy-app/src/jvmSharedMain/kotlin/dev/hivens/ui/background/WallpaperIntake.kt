package dev.hivens.ui.background

import dev.hivens.background.api.WallpaperIntake
import dev.hivens.widget.api.PickedFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Path

/**
 * The intake of a platform that keeps a copy of every picked file in [dir], a phone whose document provider hands over
 * a handle good only for the moment, into [backgrounds], on [scope].
 */
class CopiedWallpaperIntake(
    private val dir: Path,
    private val backgrounds: BackgroundManager,
    private val scope: CoroutineScope,
) : WallpaperIntake {
    private val copying = MutableStateFlow(false)
    override val busy: StateFlow<Boolean> = copying

    override fun take(picked: PickedFile?) {
        if (picked == null) {
            backgrounds.update { it.copy(imagePath = null, enabled = false) }
            scope.launch(Dispatchers.IO) { dropOlderCopies(dir, keep = null) }
            return
        }
        scope.launch {
            copying.value = true
            try {
                val stored = withContext(Dispatchers.IO) { storeCopy(picked, dir) }
                backgrounds.update { it.copy(imagePath = stored.toString(), enabled = true) }
                withContext(Dispatchers.IO) { dropOlderCopies(dir, keep = stored) }
            } finally {
                copying.value = false
            }
        }
    }

    override fun cancel() = Unit
}

/** A copy of [picked] in [dir], under a name of its own. Blocking. */
fun storeCopy(picked: PickedFile, dir: Path): Path {
    val folder = dir.toFile().also { it.mkdirs() }
    val extension = picked.extension.ifBlank { "img" }
    val target = File(folder, "$COPY_PREFIX${System.nanoTime()}.$extension")
    picked.openStream().use { input -> target.outputStream().use { input.copyTo(it) } }
    return target.toPath()
}

/** Deletes the copies [storeCopy] left in [dir] other than [keep], none where [keep] is null. Blocking. */
fun dropOlderCopies(dir: Path, keep: Path?) {
    val keepName = keep?.fileName?.toString()
    dir.toFile().listFiles { f -> f.isFile && f.name.startsWith(COPY_PREFIX) && f.name != keepName }?.forEach { it.delete() }
}

private const val COPY_PREFIX = "wallpaper-"
