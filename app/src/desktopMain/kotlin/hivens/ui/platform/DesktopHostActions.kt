package hivens.ui.platform

import hivens.system.api.HostActions

import hivens.launcher.platform.AppRelauncher
import hivens.launcher.platform.DataDirMover
import hivens.ui.bootstrap.RecoveryEntry
import hivens.update.DesktopIntegration
import java.nio.file.Path
import kotlin.system.exitProcess

/** What a desktop can do: add a menu entry, move its data and restart. */
class DesktopHostActions(
    private val desktop: DesktopIntegration,
) : HostActions {

    override val menuEntrySupported: Boolean get() = desktop.isSupported()

    override fun installMenuEntry(): Result<String> = desktop.installEntry().map { it.toString() }

    override val dataDirMoveSupported: Boolean = true

    override fun scheduleDataDirMove(source: String, target: String): Boolean = DataDirMover.schedule(source = Path.of(source), target = Path.of(target))

    override val restartSupported: Boolean = true
    override val hideAfterLaunchSupported: Boolean = true

    override fun restartIntoRecovery(dataDir: String) {
        RecoveryEntry.requestOnNextBoot(Path.of(dataDir))
        if (AppRelauncher.relaunch()) exitProcess(0)
    }
}
