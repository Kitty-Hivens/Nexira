package hivens.profile.page

import hivens.core.io.deleteTree
import hivens.widget.api.PickedFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.UUID

private val log = LoggerFactory.getLogger("PickedSkin")

/**
 * A picked skin as the upload reads it, by its [path]: the person's own file where the platform handed one over, else a
 * copy, which is every file a phone's document provider gives. The copy goes in a folder of its own among the launcher's
 * copies of picked files, where the host clears one a use never finished with, and [discard] deletes it once the upload
 * has ended. [path] is null where the file could not be read.
 */
internal class PickedSkin private constructor(val path: Path?, private val folder: Path?) {

    /** Deletes the copy, the person's own file left where it is. Runs to the end in a cancelled caller too. */
    suspend fun discard() {
        val folder = folder ?: return
        withContext(NonCancellable + Dispatchers.IO) { remove(folder) }
    }

    companion object {
        /** [picked] on disk under [dataDir], copied there first where it has no path. Runs on [Dispatchers.IO]. */
        suspend fun of(picked: PickedFile, dataDir: Path): PickedSkin = withContext(Dispatchers.IO) {
            picked.path?.let { return@withContext PickedSkin(Paths.get(it), folder = null) }
            val folder = dataDir.resolve("cache").resolve("picked").resolve(UUID.randomUUID().toString())
            try {
                Files.createDirectories(folder)
                val target = folder.resolve("skin.png")
                picked.openStream().use { input -> Files.newOutputStream(target).use { input.copyTo(it) } }
                PickedSkin(target, folder)
            } catch (e: CancellationException) {
                remove(folder)
                throw e
            } catch (e: Exception) {
                log.warn("Could not copy the picked skin {}", picked.name, e)
                remove(folder)
                PickedSkin(null, folder = null)
            }
        }

        private fun remove(folder: Path) {
            runCatching { deleteTree(folder) }.onFailure { log.warn("Could not delete the picked skin's copy in {}", folder, it) }
        }
    }
}
