package dev.hivens.packs.notices

import dev.hivens.packs.InstallPhase
import dev.hivens.packs.InstallSnapshot
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackUpdateView
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class PackNoticesTest {

    /** The key that starts them is made again when the module is brought in late or two reads of it overlap. */
    @Test
    fun `started twice, each end is still posted once`() = runTest {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val installs = MutableStateFlow<Map<String, InstallSnapshot>>(emptyMap())
        val updates = MutableStateFlow<Map<String, PackUpdateView>>(emptyMap())
        val board = PostedNotices()
        val notices = PackNotices(installs, updates, MutableStateFlow(emptyMap()), mockk(relaxed = true), { null }, { packStrings("en") }, { it }, scope)
        notices.postOn(board)
        notices.postOn(board)
        advanceUntilIdle()

        installs.value = mapOf("a" to InstallSnapshot("a", PackOrigin.Local, "a", "", "Create", null, InstallPhase.Succeeded("a")))
        updates.value = mapOf("p" to PackUpdateView.Failed("offline"))
        advanceUntilIdle()

        assertEquals(setOf("install:a", "pack-update:p"), board.posted.map { it.sourceKey }.toSet())
        assertEquals(2, board.posted.size)
        scope.cancel()
    }
}
