package dev.hivens.pack.page

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.unit.Density
import dev.hivens.pack.ui.kit.BuildsOnScreen
import dev.hivens.packs.api.BuildsLook
import dev.hivens.packs.api.PackKeys
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.command
import dev.hivens.services.HostApi
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.settle
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a page that shows a newer build tells the packs, which announce none while it is up. */
@Tag("integration")
@OptIn(HostApi::class)
class BuildsOnScreenTest {

    @Test
    fun `a pack's builds count as seen while the page is up, and no longer once it has gone to another pack or away`() {
        val told = mutableListOf<BuildsLook>()
        val commands = CommandRegistry().apply { register(PackKeys.LookAtBuilds, command<BuildsLook> { told += it }) }
        var shown by mutableStateOf<String?>("create")
        val scene = TestScene(50, 50, Density(1f)) {
            CompositionLocalProvider(LocalCommandRegistry provides commands) { shown?.let { BuildsOnScreen(it) } }
        }
        try {
            scene.settle(4)
            assertEquals(listOf(BuildsLook("create", looking = true)), told)

            for (next in listOf("other", null)) {
                shown = next
                Snapshot.sendApplyNotifications()
                scene.settle(4)
            }
            assertEquals(
                listOf(BuildsLook("create", looking = false), BuildsLook("other", looking = true), BuildsLook("other", looking = false)),
                told.drop(1),
            )
        } finally {
            scene.close()
        }
    }
}
