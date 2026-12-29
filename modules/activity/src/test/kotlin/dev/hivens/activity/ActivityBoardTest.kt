package dev.hivens.activity

import dev.hivens.activity.api.Activity
import dev.hivens.activity.api.ActivityAction
import dev.hivens.activity.api.ActivityCall
import dev.hivens.activity.api.ActivityKind
import dev.hivens.activity.api.ActivityPhase
import dev.hivens.activity.api.ActivityReport
import dev.hivens.test.TestClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/**
 * The surface reading the board is always on screen, so leaked text, an unthrottled feed and unbounded growth all land
 * somewhere a toast never reached. And every source goes on listing what ended, so an end is news once.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivityBoardTest {

    private fun running(done: Long, total: Long = 100, detail: String? = null) = ActivityPhase.Running(done, total, detail)

    private fun report(key: String, phase: ActivityPhase, title: String = key, lasting: Boolean = true) =
        ActivityReport(key, ActivityKind.Install, title, phase, lasting = lasting)

    private val ActivityBoard.keys: List<String> get() = activities.value.map { it.key }

    private val ActivityBoard.done: Long get() = (activities.value.single().phase as ActivityPhase.Running).done

    // Redaction

    @Test
    fun `a failure's reason and a running detail are redacted, and a title is not`() = runTest {
        val board = ActivityBoard(backgroundScope, TestClock())
        board.take(
            "s",
            listOf(
                report("bad", ActivityPhase.Failed("GET https://x/A failed: 401 body={\"accessToken\":\"abc123def456ghi\"}")),
                report("run", running(1, detail = "sessionToken: Zm9vYmFyYmF6cXV4"), title = "password of the deep"),
            ),
        )

        val (bad, run) = board.activities.value
        val reason = assertNotNull((bad.phase as ActivityPhase.Failed).reason)
        assertTrue("<redacted>" in reason && "abc123def456ghi" !in reason, reason)
        assertTrue("<redacted>" in assertNotNull((run.phase as ActivityPhase.Running).detail))
        assertEquals("password of the deep", run.title, "a name a person chose is no machine text")
    }

    // How often

    @Test
    fun `a burst of progress is published once an interval, with the latest of it`() = runTest {
        val board = ActivityBoard(backgroundScope, TestClock())
        board.take("s", listOf(report("i", running(1))))
        assertEquals(1L, board.done, "an activity that appears is news")

        repeat(50) { board.take("s", listOf(report("i", running(it + 2L)))) }
        runCurrent()
        assertEquals(1L, board.done)

        advanceTimeBy(300)
        assertEquals(51L, board.done)
    }

    @Test
    fun `an end and an appearance do not wait for the interval`() = runTest {
        val board = ActivityBoard(backgroundScope, TestClock())
        board.take("s", listOf(report("i", running(1))))
        board.take("s", listOf(report("i", running(2))))
        board.take("s", listOf(report("i", running(2)), report("j", running(1))))
        assertEquals(listOf("s/i", "s/j"), board.keys)

        board.take("s", listOf(report("i", ActivityPhase.Failed("boom")), report("j", running(1))))
        assertTrue(board.activities.value.first().phase is ActivityPhase.Failed)
    }

    // How long

    @Test
    fun `an end leaves by itself and a failure stays`() = runTest {
        val board = ActivityBoard(backgroundScope, TestClock())
        board.take("s", listOf(report("ok", ActivityPhase.Succeeded), report("off", ActivityPhase.Cancelled), report("bad", ActivityPhase.Failed("boom"))))
        assertEquals(3, board.activities.value.size)

        advanceTimeBy(5_000)

        assertEquals(listOf("s/bad"), board.keys, "a failure may be the only record of a problem")
    }

    @Test
    fun `work started again under its key is not taken off by its earlier end`() = runTest {
        val clock = TestClock(1_000)
        val board = ActivityBoard(backgroundScope, clock)
        board.take("s", listOf(report("i", ActivityPhase.Succeeded)))
        clock.advance(10)
        board.take("s", listOf(report("i", running(1))))

        advanceTimeBy(5_000)

        val again = board.activities.value.single()
        assertTrue(again.phase is ActivityPhase.Running)
        assertEquals(1_010, again.startedAtMillis, "it is new work, so its time starts anew")
    }

    @Test
    fun `progress keeps the time the work started`() = runTest {
        val clock = TestClock(1_000)
        val board = ActivityBoard(backgroundScope, clock)
        board.take("s", listOf(report("i", running(1))))
        clock.advance(30_000)
        board.take("s", listOf(report("i", running(2))))
        advanceTimeBy(300)

        val now: Activity = board.activities.value.single()
        assertEquals(1_000, now.startedAtMillis)
        assertEquals(31_000, now.updatedAtMillis)
    }

    // How many

    @Test
    fun `what ended is capped, a success going before a failure, and work in progress never is`() = runTest {
        val board = ActivityBoard(backgroundScope, TestClock(), endedFor = 1.minutes, maxEnded = 2, maxFailed = 2)
        board.take(
            "s",
            List(20) { report("run$it", running(1)) } + report("bad", ActivityPhase.Failed("boom")) +
                report("ok1", ActivityPhase.Succeeded) + report("ok2", ActivityPhase.Succeeded),
        )

        assertEquals(20, board.activities.value.count { it.phase is ActivityPhase.Running })
        assertEquals(listOf("s/bad", "s/ok2"), board.keys.filterNot { "run" in it })
    }

    @Test
    fun `failures are capped, the newest kept`() = runTest {
        val board = ActivityBoard(backgroundScope, TestClock(), maxFailed = 3)
        board.take("s", List(10) { report("f$it", ActivityPhase.Failed("boom $it")) })

        assertEquals(listOf("s/f7", "s/f8", "s/f9"), board.keys)
    }

    // An end is news once

    @Test
    fun `a dismissed failure its source still lists does not come back`() = runTest {
        val board = ActivityBoard(backgroundScope, TestClock())
        val bad = report("bad", ActivityPhase.Failed("boom"))
        board.take("s", listOf(bad))
        board.dismiss("s/bad")
        assertTrue(board.keys.isEmpty())

        board.take("s", listOf(bad, report("other", ActivityPhase.Failed("unrelated"))))
        assertEquals(listOf("s/other"), board.keys)

        board.take("s", listOf(bad.copy(title = "Renamed"), report("other", ActivityPhase.Failed("unrelated"))))
        assertEquals(listOf("s/other"), board.keys, "a new name is no new failure")
    }

    @Test
    fun `a success its source still lists leaves on time however often it is told`() = runTest {
        val board = ActivityBoard(backgroundScope, TestClock())
        repeat(6) {
            board.take("s", listOf(report("ok", ActivityPhase.Succeeded), report("run", running(it.toLong()))))
            advanceTimeBy(1_000)
        }

        assertEquals(listOf("s/run"), board.keys)
    }

    @Test
    fun `work that failed, was let go of and fails the same way is said again`() = runTest {
        val board = ActivityBoard(backgroundScope, TestClock())
        val bad = report("import", ActivityPhase.Failed("bad archive"))
        board.take("s", listOf(bad))
        board.dismiss("s/import")
        board.take("s", emptyList())

        board.take("s", listOf(bad))

        assertEquals(listOf("s/import"), board.keys)
    }

    // What its source no longer lists

    @Test
    fun `work its source lets go of while it runs is over`() = runTest {
        val board = ActivityBoard(backgroundScope, TestClock())
        board.take("s", listOf(report("i", running(3))))

        board.take("s", emptyList())

        assertTrue(board.keys.isEmpty(), "its end was dismissed before anyone looked, and it must not offer a cancel")
    }

    @Test
    fun `a failure outlives its source's list, unless it says it does not last`() = runTest {
        val board = ActivityBoard(backgroundScope, TestClock())
        board.take("s", listOf(report("install", ActivityPhase.Failed("boom")), report("check", ActivityPhase.Failed("offline"), lasting = false)))

        board.take("s", emptyList())

        assertEquals(listOf("s/install"), board.keys, "a check that found nothing wrong takes its earlier failure with it")
    }

    @Test
    fun `a source that is gone takes everything of its own and nothing else`() = runTest {
        val board = ActivityBoard(backgroundScope, TestClock())
        board.take("a", listOf(report("i", running(1)), report("bad", ActivityPhase.Failed("boom"))))
        board.take("b", listOf(report("i", running(1))))

        board.gone("a")

        assertEquals(listOf("b/i"), board.keys)
    }

    // What can be done

    @Test
    fun `an entry offers what its source last told, and nothing once it ended`() = runTest {
        val board = ActivityBoard(backgroundScope, TestClock())
        val cancel = ActivityCall("pack.install.cancel", "a")
        board.take("s", listOf(report("i", running(1)).copy(actions = mapOf(ActivityAction.Cancel to cancel))))
        assertEquals(cancel, board.callOf("s/i", ActivityAction.Cancel))
        assertEquals(setOf(ActivityAction.Cancel), board.activities.value.single().actions)

        board.take("s", listOf(report("i", ActivityPhase.Failed("boom"))))

        assertNull(board.callOf("s/i", ActivityAction.Cancel))
        assertTrue(board.activities.value.single().actions.isEmpty())
    }

    @Test
    fun `work in progress cannot be dismissed`() = runTest {
        val board = ActivityBoard(backgroundScope, TestClock())
        board.take("s", listOf(report("i", running(1))))

        board.dismiss("s/i")

        assertEquals(listOf("s/i"), board.keys)
    }
}
