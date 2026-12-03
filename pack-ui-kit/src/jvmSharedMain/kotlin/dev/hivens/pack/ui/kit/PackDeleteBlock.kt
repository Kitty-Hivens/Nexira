package dev.hivens.pack.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.hivens.i18n.api.strings

/**
 * Why the pack [packId] cannot be deleted right now, in the words a delete control
 * shows beside itself, or null when it can.
 *
 * The same two questions [dev.hivens.launcher.instance.PackInstanceService.deleteCompletely]
 * asks, asked ahead so the control can say so instead of offering a delete that
 * would be refused. Unlike the rewrites [rememberRunningPackGuard] warns about, a
 * delete under a live game cannot be made to work: the game keeps writing into
 * what is being removed.
 */
@Composable
fun rememberPackDeleteBlock(packId: String): String? {
    val s = strings(PackUiKitModule.ID)
    val kit = packKit()
    val running = kit.running
    val registry = kit.work
    val runningId by running.runningPackInstanceId.collectAsState()
    val works by registry.current.collectAsState()
    return when {
        runningId == packId -> s.text("packDeleteBlockedRunning")
        else -> works[packId]?.label(s)
    }
}
