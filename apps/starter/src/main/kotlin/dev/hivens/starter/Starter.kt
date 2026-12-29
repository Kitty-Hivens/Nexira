package dev.hivens.starter

import dev.hivens.app.files.api.AppFiles
import dev.hivens.app.information.api.AppInformation
import dev.hivens.app.instance.SingleInstance
import dev.hivens.update.sets.ReleaseKeys
import dev.hivens.update.sets.ReleasePlatform
import dev.hivens.update.sets.SetHandOff
import dev.hivens.update.sets.SetStore
import dev.hivens.update.sets.TrustedKey
import dev.hivens.update.sets.WholeFileUpdateLeftovers
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import kotlin.system.exitProcess

/**
 * The launcher as it was installed, started first. Ends with [Starter.HANDED] where a set an update made runs now or
 * another copy of the launcher already does, and with [Starter.RUN_HERE] where whoever started it has to start the
 * launcher it carries.
 */
fun main(args: Array<String>) {
    val dataDir = AppFiles.found.folder
    logInto(dataDir)
    exitProcess(Starter(dataDir, AppInformation.found.version.removePrefix("v")).run(args))
}

/**
 * Decides which launcher a start runs, for the data folder [dataDir] and the version [installed] of the launcher it was
 * installed with, against the keys [trusted] and for [platform].
 */
class Starter(
    private val dataDir: Path,
    private val installed: String,
    private val trusted: List<TrustedKey> = ReleaseKeys.trusted,
    private val platform: String = ReleasePlatform.current(),
    private val wrapper: Path? = installedLauncher(),
) {
    /** [HANDED] or [RUN_HERE]. */
    fun run(args: Array<String>): Int {
        if (trusted.isEmpty()) return RUN_HERE
        val handOff = SetHandOff(SetStore(dataDir.resolve(SetStore.DIR)), installed, trusted, platform)
        val set = (handOff.decide() as? SetHandOff.Decision.Run)?.set ?: return RUN_HERE
        // A second start of a launcher that runs already gives way here, before anything is handed over, so it is never
        // taken for a set that failed to start.
        if (!SingleInstance.acquire(dataDir)) return HANDED
        SingleInstance.release()
        if (!handOff.start(set, args, wrapper)) return RUN_HERE
        WholeFileUpdateLeftovers.tidy(dataDir, wrapper)
        return HANDED
    }

    companion object {
        /** A set runs now, or another copy of the launcher does. Nothing is left to start. */
        const val HANDED: Int = 0

        /** The launcher this was installed with is to start, with what was decided here left alone. */
        const val RUN_HERE: Int = 10
    }
}

/**
 * The launcher as it was installed, which a set restarts through: the AppImage, since the starter runs inside its
 * mount, else this binary itself.
 */
private fun installedLauncher(): Path? =
    System.getenv("APPIMAGE")?.takeIf { it.isNotBlank() }?.let { Path.of(it) }
        ?: ProcessHandle.current().info().command().orElse(null)?.let { Path.of(it) }

/**
 * Where the starter's own lines go: a file of its own beside the launcher's logs, since whoever started it reads
 * neither of its streams. Set before the first logger is asked for, which is when the simple logger reads it.
 */
private fun logInto(dataDir: Path) {
    val logs = dataDir.resolve("logs")
    runCatching { Files.createDirectories(logs) }.onSuccess {
        System.setProperty("org.slf4j.simpleLogger.logFile", logs.resolve("starter.log").toString())
        System.setProperty("org.slf4j.simpleLogger.showDateTime", "true")
        System.setProperty("org.slf4j.simpleLogger.dateTimeFormat", "yyyy-MM-dd HH:mm:ss.SSS")
    }
    LoggerFactory.getLogger("dev.hivens.starter").info("Starting {}", dataDir)
}
