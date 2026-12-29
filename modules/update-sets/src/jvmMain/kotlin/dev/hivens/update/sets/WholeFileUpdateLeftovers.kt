package dev.hivens.update.sets
import dev.hivens.files.deleteTree
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * What a launcher from before the update by sets leaves behind when it replaced itself with this one as a whole file,
 * which this one ends and tidies: in the interface once it has stayed up, and where a start was handed over to a set, since
 * the launcher that hands over ends at once and draws nothing.
 *
 * The AppImage it replaced keeps the version before it as `<AppImage>.backup` and a marker `<AppImage>.update-pending`,
 * and a watchdog it left running puts the backup back when this launcher exits with the marker still there. So the
 * marker has to go once this launcher is up, or a launcher closed within its first minute would be rolled back to the
 * version it replaced. Its downloads lie in `<dataDir>/updates` and, staged beside the AppImage, as `*.AppImage.new`.
 */
object WholeFileUpdateLeftovers {
    private val log = LoggerFactory.getLogger(WholeFileUpdateLeftovers::class.java)

    /** Ends the probation an older launcher's update left on [appImage], the running one, and sweeps its downloads under [dataDir]. Never throws. */
    fun tidy(dataDir: Path, appImage: Path? = System.getenv("APPIMAGE")?.takeIf { it.isNotBlank() }?.let { Paths.get(it) }) {
        runCatching { appImage?.let(::endProbation) }.onFailure { log.warn("Could not end the update probation of {}", appImage, it) }
        runCatching { sweep(dataDir, appImage) }.onFailure { log.warn("Could not sweep what the whole-file update left", it) }
    }

    /** Drops the marker and then the backup beside [exe], only where the marker says an update is on probation. */
    internal fun endProbation(exe: Path) {
        // The marker first: once it is gone the watchdog no longer acts, so a backup a failed delete leaves is clutter.
        if (!Files.deleteIfExists(exe.resolveSibling("${exe.fileName}$PENDING_SUFFIX"))) return
        Files.deleteIfExists(exe.resolveSibling("${exe.fileName}$BACKUP_SUFFIX"))
        log.info("The whole-file update to this version is confirmed, its backup removed")
    }

    /** The old update's download folder under [dataDir], and the downloads it staged beside [appImage]. */
    internal fun sweep(dataDir: Path, appImage: Path?) {
        val downloads = dataDir.resolve(DOWNLOADS)
        if (Files.isDirectory(downloads)) deleteTree(downloads)
        val dir = appImage?.parent ?: return
        Files.list(dir).use { entries ->
            entries.filter { it.fileName.toString().let { name -> name == "${appImage.fileName}$STAGED_SUFFIX" || name.endsWith(".AppImage$STAGED_SUFFIX", ignoreCase = true) } }
                .toList()
        }.forEach { Files.deleteIfExists(it) }
    }

    private const val DOWNLOADS = "updates"
    private const val STAGED_SUFFIX = ".new"
    private const val BACKUP_SUFFIX = ".backup"
    private const val PENDING_SUFFIX = ".update-pending"
}
