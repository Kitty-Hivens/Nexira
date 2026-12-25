package dev.hivens.ui

import dev.hivens.app.information.api.AppInformation
import dev.hivens.update.sets.ReleaseKeys
import dev.hivens.update.sets.ReleasePlatform
import dev.hivens.update.sets.SetStore
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.app.instance.SingleInstance
import dev.hivens.update.sets.SetHandOff
import dev.hivens.update.sets.WholeFileUpdateLeftovers
import java.nio.file.Path
import kotlin.system.exitProcess

/**
 * Hands this start to the set an update made, where there is a newer one that may run, and returns whether it did, in
 * which case the launcher as it was installed has nothing more to do. Skipped inside a set, which must not hand over
 * again, and while no release key is trusted, since no set could check then.
 *
 * A second start of a launcher that runs already is turned away here, before anything is handed over, the way the
 * launcher itself turns it away, so it is never taken for a set that failed to start.
 */
internal fun handedToUpdate(args: Array<String>): Boolean {
    if (System.getenv(SetHandOff.IN_SET_ENV) != null || System.getenv(SetHandOff.DECIDED_ENV) != null) return false
    val trusted = ReleaseKeys.trusted
    if (trusted.isEmpty()) return false
    val dataDir = PlatformPaths.system().dataDir
    val handOff = SetHandOff(SetStore(dataDir.resolve(SetStore.DIR)), AppInformation.found.version.removePrefix("v"), trusted, ReleasePlatform.current())
    val set = (handOff.decide() as? SetHandOff.Decision.Run)?.set ?: return false
    if (!SingleInstance.acquire(dataDir)) exitProcess(0)
    SingleInstance.release()
    val handed = handOff.start(set, args, installedLauncher())
    if (handed) WholeFileUpdateLeftovers.tidy(dataDir)
    return handed
}

/** The launcher binary as it was installed: the AppImage's own path, the jpackage launcher's, or none on a dev run. */
private fun installedLauncher(): Path? =
    System.getenv("APPIMAGE")?.takeIf { it.isNotBlank() }?.let { Path.of(it) }
        ?: System.getProperty("jpackage.app-path")?.takeIf { it.isNotBlank() }?.let { Path.of(it) }
