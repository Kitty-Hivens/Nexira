package dev.hivens.ui.notifications.drivers

import dev.hivens.i18n.api.Strings
import dev.hivens.launcher.InstallPhase
import dev.hivens.launcher.InstallSnapshot
import dev.hivens.launcher.PackInstallService
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NotifAction
import dev.hivens.pack.ui.kit.installFailure
import dev.hivens.ui.notifications.NotificationCenter
import dev.hivens.notices.api.Severity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Bridges [PackInstallService.installs] to the [NotificationCenter], the way
 * [LaunchDriver] bridges the launch flow. Because the install now runs on the
 * app scope, a user who kicks off an install in Browse and navigates elsewhere
 * still gets a running/finished/failed notification -- the "no signal at all"
 * the composition-scoped install used to leave behind.
 *
 * The service publishes the WHOLE install map on every tick, so a naive
 * per-emission push would re-announce install A each time install B advanced.
 * [lastPhase] gates pushes on an actual phase change per key; a Running tick
 * only pushes for the key that changed, and terminal states push exactly once.
 * NotificationCenter still coalesces a run of Progress events into one row.
 */
class InstallDriver(
    private val service: PackInstallService,
    private val notifications: NotificationCenter,
    private val appScope: CoroutineScope,
    /** The localized strings of `pack-ui-kit`, which hold the reasons an install fails. */
    private val packStrings: () -> Strings,
    private val stringsProvider: () -> Strings,
) {
    private val lastPhase = HashMap<String, InstallPhase>()

    fun start() {
        appScope.launch {
            service.installs.collect { installs ->
                installs.values.forEach { snapshot ->
                    if (lastPhase[snapshot.key] != snapshot.phase) {
                        lastPhase[snapshot.key] = snapshot.phase
                        push(snapshot)
                    }
                }
                // Forget keys the service has dropped so a later reinstall of
                // the same pack is treated as a fresh phase transition.
                lastPhase.keys.retainAll(installs.keys)
            }
        }
    }

    private fun push(snapshot: InstallSnapshot) {
        val s = stringsProvider()
        val sourceKey = "install:${snapshot.key}"
        when (val phase = snapshot.phase) {
            // Live progress belongs to the activity surface. A toast that
            // sits there for the length of a multi-gigabyte download is the
            // thing that surface exists to replace, and two of them narrating
            // one install is worse than either alone.
            is InstallPhase.Running -> Unit
            is InstallPhase.Succeeded -> notifications.push(
                sourceKey = sourceKey,
                sender    = snapshot.title,
                iconUrl   = snapshot.iconUrl,
                severity  = Severity.Success,
                kind      = Kind.OneShot,
                title     = s.text("notifInstallDone", snapshot.title),
            )
            is InstallPhase.Failed -> notifications.push(
                sourceKey = sourceKey,
                sender    = snapshot.title,
                iconUrl   = snapshot.iconUrl,
                severity  = Severity.Critical,
                kind      = Kind.Sticky,
                title     = s.text("notifInstallFailed", snapshot.title),
                body      = if (phase.refusedLoader != null || phase.archive != null) {
                    packStrings().installFailure(phase.refusedLoader, phase.archive)
                } else {
                    phase.message.ifBlank { null }
                },
            )
            InstallPhase.Cancelled -> notifications.push(
                sourceKey = sourceKey,
                sender    = snapshot.title,
                iconUrl   = snapshot.iconUrl,
                severity  = Severity.Info,
                kind      = Kind.OneShot,
                title     = s.text("notifInstallCancelled", snapshot.title),
            )
        }
    }
}
