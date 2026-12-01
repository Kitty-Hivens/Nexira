package hivens.ui.platform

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

    override fun installMenuEntry(): Result<Path> = desktop.installEntry()

    override val dataDirMoveSupported: Boolean = true

    override fun scheduleDataDirMove(source: Path, target: Path): Boolean = DataDirMover.schedule(source = source, target = target)

    override val restartSupported: Boolean = true
    override val hideAfterLaunchSupported: Boolean = true

    override fun restartIntoRecovery(dataDir: Path) {
        RecoveryEntry.requestOnNextBoot(dataDir)
        if (AppRelauncher.relaunch()) exitProcess(0)
    }
}
