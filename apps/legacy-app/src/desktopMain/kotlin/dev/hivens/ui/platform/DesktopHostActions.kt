package dev.hivens.ui.platform

import dev.hivens.system.api.HostActions

import dev.hivens.launcher.platform.AppRelauncher
import dev.hivens.app.files.api.AppFiles
import dev.hivens.ui.bootstrap.RecoveryEntry
import java.nio.file.Path
import kotlin.system.exitProcess

/** What a desktop can do: add a menu entry, move its data and restart. */
class DesktopHostActions(
    private val desktop: DesktopIntegration,
) : HostActions {

    override val menuEntrySupported: Boolean get() = desktop.isSupported()

    override val menuEntryInstalled: Boolean get() = desktop.isInstalled()

    override fun installMenuEntry(): Result<String> = desktop.installEntry().map { it.toString() }

    override val dataDirMoveSupported: Boolean = true

    override fun scheduleDataDirMove(source: String, target: String): Boolean = AppFiles.found.moveTo(Path.of(target))

    override val restartSupported: Boolean = true
    override val hideAfterLaunchSupported: Boolean = true

    override fun restartIntoRecovery(dataDir: String) {
        RecoveryEntry.requestOnNextBoot(Path.of(dataDir))
        restart()
    }

    override fun restart() {
        if (AppRelauncher.relaunch()) exitProcess(0)
    }
}
