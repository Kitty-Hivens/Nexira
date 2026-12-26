package dev.hivens.packs.notices

import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NoticeCall
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.packs.api.CompatChange
import dev.hivens.packs.api.BuildsLook
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PackUpdateView
import dev.hivens.packs.api.UpdateDirection
import dev.hivens.packs.update.PackUpdateStatusHub
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

/**
 * The amber policy reaches the user through these notices: Ask and Hold produce the
 * same [PackUpdateView.Pending], and only they decide whether it interrupts.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UpdateNoticesTest {

    private class FakeHub : PackUpdateStatusHub {
        private val state = MutableStateFlow<Map<String, PackUpdateView>>(emptyMap())
        override val statuses: StateFlow<Map<String, PackUpdateView>> = state.asStateFlow()
        override fun report(id: String, status: PackUpdateView) { state.value = state.value + (id to status) }
        override fun forget(id: String) {
            state.value = state.value - id
        }
    }

    private class FakeRepo(private val instance: PackInstance) : PackRepository {
        override fun observe(): StateFlow<List<PackInstance>> = MutableStateFlow(listOf(instance)).asStateFlow()
        override suspend fun list() = listOf(instance)
        override suspend fun get(id: String) = instance.takeIf { it.id == id }
        override suspend fun put(instance: PackInstance) = Unit
        override suspend fun delete(id: String) = Unit
    }

    private val instance = PackInstance(
        id = "industrial",
        packRef = PackReference(PackOrigin("Mirror"), "industrial", "2026.01.01"),
        displayName = "Industrial",
        instanceDirName = "industrial",
        createdAtEpoch = 0L,
        pinnedPackVersion = "2026.01.01",
        followLatest = true,
    )

    private fun pending(held: Boolean) =
        PackUpdateView.Pending("2026.02.02", UpdateDirection.Newer, CompatChange.McBump, held = held)

    /**
     * Runs the notices on a scope the scheduler actually drives. `backgroundScope` is
     * not it -- its collector never advances here, so every assertion would pass
     * vacuously against notices that did nothing at all.
     */
    private fun TestScope.start(hub: FakeHub, board: PostedNotices, looked: LookedAt = LookedAt()): CoroutineScope {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        UpdateNotices(hub.statuses, looked.packs, FakeRepo(instance), board, { it.iconUrl }) { packStrings("en") }.start(scope)
        advanceUntilIdle()
        return scope
    }

    @Test
    fun `a pending build under Ask asks for action`() = runTest {
        val hub = FakeHub()
        val board = PostedNotices()
        val scope = start(hub, board)

        hub.report(instance.id, pending(held = false))
        advanceUntilIdle()

        val notice = board.posted.single()
        assertEquals("Industrial", notice.sender)
        assertEquals(Kind.ActionRequired, notice.kind)
        assertEquals(NoticeCall(PackVersionsPage.OPEN_ID, instance.id), notice.actions.single().call, "the notice opens the builds of its pack")
        scope.cancel()
    }

    @Test
    fun `a pending build under Hold stays quiet`() = runTest {
        val hub = FakeHub()
        val board = PostedNotices()
        val scope = start(hub, board)

        hub.report(instance.id, pending(held = true))
        advanceUntilIdle()

        assertTrue(board.posted.isEmpty(), "a held build must not interrupt")
        scope.cancel()
    }

    @Test
    fun `switching off Hold announces the build that was held`() = runTest {
        val hub = FakeHub()
        val board = PostedNotices()
        val scope = start(hub, board)

        hub.report(instance.id, pending(held = true))
        advanceUntilIdle()
        assertTrue(board.posted.isEmpty())

        // The same build re-derived under Ask: suppressing it once must not consume
        // the announcement, or a policy change would go unnoticed until a new build.
        hub.report(instance.id, pending(held = false))
        advanceUntilIdle()
        assertEquals(1, board.posted.size)
        scope.cancel()
    }

    @Test
    fun `the same pending build is announced once`() = runTest {
        val hub = FakeHub()
        val board = PostedNotices()
        val scope = start(hub, board)

        hub.report(instance.id, pending(held = false))
        advanceUntilIdle()
        hub.report(instance.id, PackUpdateView.Checking)
        advanceUntilIdle()
        hub.report(instance.id, pending(held = false))
        advanceUntilIdle()

        assertEquals(1, board.posted.size, "one announcement per version")
        scope.cancel()
    }

    @Test
    fun `a build is no news while its pack's builds are on screen, and is taken back once they are`() = runTest {
        val hub = FakeHub()
        val board = PostedNotices()
        val looked = LookedAt()
        val scope = start(hub, board, looked)

        looked.note(BuildsLook(instance.id, looking = true))
        advanceUntilIdle()
        hub.report(instance.id, pending(held = false))
        advanceUntilIdle()
        assertTrue(board.posted.isEmpty(), "the screen says it already")

        looked.note(BuildsLook(instance.id, looking = false))
        hub.report(instance.id, PackUpdateView.Checking)
        advanceUntilIdle()
        hub.report(instance.id, pending(held = false))
        advanceUntilIdle()
        assertTrue(board.posted.isEmpty(), "and it was seen there")

        hub.report(instance.id, PackUpdateView.Pending("2026.03.03", UpdateDirection.Newer, CompatChange.McBump))
        advanceUntilIdle()
        assertEquals(1, board.posted.size, "the build after it is news")
        looked.note(BuildsLook(instance.id, looking = true))
        advanceUntilIdle()
        assertEquals(listOf("pack-update:industrial"), board.dismissed)
        scope.cancel()
    }
}
