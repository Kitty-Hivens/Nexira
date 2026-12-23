package dev.hivens.packs

import dev.hivens.files.deleteTree
import dev.hivens.launch.api.loader.LoaderRefused
import dev.hivens.packs.api.ArchiveFault
import dev.hivens.packs.api.PackArchiveRefused
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.SourceBuild
import dev.hivens.transfer.KeptDownloads
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

/** Lifecycle of one install, keyed on [InstallSnapshot.key]. */
sealed interface InstallPhase {
    data class Running(val current: Int, val total: Int, val filename: String) : InstallPhase
    data class Succeeded(val instanceId: String) : InstallPhase

    /**
     * [message] is the machine's own. [refusedLoader] names the loader this device cannot install and [archive]
     * what is wrong with the file an import was given, where one of them is why.
     */
    data class Failed(val message: String, val refusedLoader: String? = null, val archive: ArchiveFault? = null) : InstallPhase
    data object Cancelled : InstallPhase
}

/**
 * Observable snapshot of a single in-flight or terminal install. The identity
 * fields (origin/packId/versionId/title/iconUrl) travel with the phase so a
 * driver or a re-entered screen can render the right pack without re-fetching
 * catalogue metadata.
 */
data class InstallSnapshot(
    val key: String,
    val origin: PackOrigin,
    val packId: String,
    val versionId: String,
    val title: String,
    val iconUrl: String?,
    val phase: InstallPhase,
)

/**
 * The install step the service drives. [PackInstallCoordinator.install] is the
 * production binding; keeping it a function (not the concrete coordinator) lets
 * the service be unit-tested against a fake without standing up the whole
 * installer graph.
 */
typealias PackInstallRunner = suspend (
    build: SourceBuild,
    onReserveDir: (Path) -> Unit,
    progress: (current: Int, total: Int, filename: String) -> Unit,
) -> PackInstance

/**
 * App-scoped owner of pack installs. The install coroutine runs on the shared
 * process-lifetime [scope], NOT on the composition scope of whatever screen
 * kicked it off -- so leaving the Browse detail page no longer cancels a
 * download mid-flight. Progress is published on [installs]; an [InstallSnapshot]
 * carries its own identity so both the originating screen (on re-entry) and the
 * notification driver can render it.
 *
 * Cancellation is deliberate only: [cancel] (a user pressing Cancel) or process
 * shutdown when [scope] is torn down. On cancel and on failure the partial
 * instance directory -- captured via the installer's reserve hook -- is deleted,
 * so neither leaves an orphan under `instances/`. What it had downloaded is moved to
 * [kept] first, for the next attempt. A successful install registers its instance in
 * the repository the way it always did; a failed one does not.
 */
class PackInstallService(
    private val runInstall: PackInstallRunner,
    private val scope: CoroutineScope,
    private val kept: KeptDownloads? = null,
) {
    private val log = LoggerFactory.getLogger(PackInstallService::class.java)

    private val _installs = MutableStateFlow<Map<String, InstallSnapshot>>(emptyMap())
    val installs: StateFlow<Map<String, InstallSnapshot>> = _installs

    // Live jobs keyed the same way as [_installs]. A terminal snapshot outlives
    // its job (the map keeps it until dismissed); the job is removed in finally.
    private val jobs = ConcurrentHashMap<String, Job>()

    fun keyOf(origin: PackOrigin, packId: String, versionId: String): String =
        "$origin:$packId:$versionId"

    /**
     * Start installing [build], or no-op and return the existing key if
     * an install for the same pair is already running. The returned key is what
     * a caller passes to [cancel] / [dismiss] and what it matches against
     * [installs] to observe progress.
     */
    fun start(build: SourceBuild): String =
        run(
            key = keyOf(build.origin, build.packId, build.key),
            title = build.title,
            iconUrl = build.iconUrl,
            origin = build.origin,
            packId = build.packId,
            versionId = build.key,
        ) { onReserveDir, progress -> runInstall(build, onReserveDir, progress) }

    /**
     * Run any pack-producing job -- a catalogue install, a local import, a
     * from-scratch create -- on the app scope with the same snapshot / cancel /
     * cleanup machinery, so it survives the composition that kicked it off and
     * surfaces through [installs] (and the notification driver). Re-invoking with
     * an already-running [key] is a no-op that returns the same key. [block]
     * gets the reserve hook (its dir is deleted on cancel or failure) and a
     * progress sink, and returns the registered [PackInstance].
     */
    fun run(
        key: String,
        title: String,
        iconUrl: String? = null,
        origin: PackOrigin = PackOrigin.Local,
        packId: String = key,
        versionId: String = "",
        block: suspend (onReserveDir: (Path) -> Unit, progress: (Int, Int, String) -> Unit) -> PackInstance,
    ): String {
        jobs[key]?.let { if (it.isActive) return key }

        // Dirs the job reserves before writing. Race-free precise cleanup: on
        // cancel or failure we delete exactly these, never a sibling job's dir,
        // and never one that was already there when it was reserved. That one
        // belongs to another pack, and deleting it on a cancel was how cancelling
        // one install took another pack's worlds with it.
        val reservedDirs = ConcurrentHashMap.newKeySet<Path>()
        val reserve: (Path) -> Unit = { dir ->
            if (Files.exists(dir)) log.warn("pack job {} reserved {}, which already exists; it will not be cleaned up", key, dir)
            else {
                reservedDirs.add(dir)
                kept?.watch(dir)
            }
        }

        _installs.update {
            it + (key to InstallSnapshot(key, origin, packId, versionId, title, iconUrl, InstallPhase.Running(0, 0, "")))
        }

        val job = scope.launch {
            try {
                val instance = block(
                    reserve,
                    { current, total, filename -> updatePhase(key, InstallPhase.Running(current, total, filename)) },
                )
                reservedDirs.forEach { kept?.settle(it, keep = false) }
                updatePhase(key, InstallPhase.Succeeded(instance.id))
            } catch (e: CancellationException) {
                log.info("pack job cancelled for {}", key)
                updatePhase(key, InstallPhase.Cancelled)
                cleanupReserved(reservedDirs)
                throw e
            } catch (e: Exception) {
                log.warn("pack job failed for {}", key, e)
                // A failed create or import used to keep its directory: each retry of
                // a mistyped Minecraft version left another one, unregistered, and an
                // import's included a whole copied game directory.
                cleanupReserved(reservedDirs)
                val causes = generateSequence<Throwable>(e) { it.cause }
                val refused = causes.firstNotNullOfOrNull { it as? LoaderRefused }
                val archive = causes.firstNotNullOfOrNull { it as? PackArchiveRefused }
                updatePhase(key, InstallPhase.Failed(e.message ?: e::class.simpleName.orEmpty(), refused?.loader, archive?.fault))
            } finally {
                jobs.remove(key)
            }
        }
        jobs[key] = job
        return key
    }

    /** Abort a running install. The job's cancel handler removes its partial dir. False where no job of [key] runs. */
    @IgnorableReturnValue
    fun cancel(key: String): Boolean {
        val job = jobs[key]?.takeIf { it.isActive } ?: return false
        job.cancel()
        return true
    }

    /** Evict a terminal snapshot once its outcome has been consumed by the UI. One still running stays. */
    fun dismiss(key: String) {
        _installs.update { if (it[key]?.phase is InstallPhase.Running) it else it - key }
    }

    private fun updatePhase(key: String, phase: InstallPhase) {
        _installs.update { current ->
            val existing = current[key] ?: return@update current
            // Progress may arrive after the end, from a callback still on its way, and an ended job stays ended.
            if (phase is InstallPhase.Running && existing.phase !is InstallPhase.Running) return@update current
            current + (key to existing.copy(phase = phase))
        }
    }

    private fun cleanupReserved(dirs: Set<Path>) {
        for (dir in dirs) {
            val files = kept?.settle(dir, keep = true) ?: 0
            if (files > 0) log.info("kept {} finished download(s) of {} for the next attempt", files, dir.fileName)
            runCatching {
                if (Files.isDirectory(dir)) deleteTree(dir)
            }.onFailure { log.warn("failed to remove partial install dir {}", dir, it) }
        }
    }
}
