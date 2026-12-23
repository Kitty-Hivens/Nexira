package dev.hivens.notices

import dev.hivens.notices.api.Severity
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NotifGlyph
import dev.hivens.notices.api.PersistedNotification
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoticeBoardTest {

    private val clock = FixedClock()

    private fun newBoard() = NoticeBoard(historyPerGroup = 3, clock = clock::now)

    @Test
    fun `push creates new group when sourceKey is new`() {
        val board = newBoard()
        board.push(
            sourceKey = "pack:Industrial:launch",
            sender    = "Industrial",
            iconUrl   = null,
            severity  = Severity.Info,
            kind      = Kind.Progress,
            title     = "Preparing",
        )

        val groups = board.groups.value
        assertEquals(1, groups.size)
        val g = groups.single()
        assertEquals("pack:Industrial:launch", g.sourceKey)
        assertEquals("Industrial", g.sender)
        assertEquals(1, g.count)
        assertEquals("Preparing", g.latest.title)
        assertEquals(Severity.Info, g.latest.severity)
        assertEquals(Kind.Progress, g.latest.kind)
    }

    @Test
    fun `progress coalesces in place but a terminal event still appends`() {
        val board = newBoard()
        board.push("pack:X", "X", null, Severity.Info, Kind.Progress, "Preparing")
        clock.advance(seconds = 2)
        board.push("pack:X", "X", null, Severity.Info, Kind.Progress, "Downloading 47%")
        clock.advance(seconds = 5)
        board.push("pack:X", "X", null, Severity.Success, Kind.OneShot, "Done")

        val g = board.groups.value.single()
        // The two Progress ticks collapse to one entry; the OneShot terminal appends.
        assertEquals(2, g.count)
        assertEquals("Done", g.latest.title)
        assertEquals("Downloading 47%", g.events.last().title, "coalesced progress kept at tail")
    }

    @Test
    fun `consecutive progress events coalesce into a single entry`() {
        val board = newBoard()
        repeat(10) { i ->
            board.push("pack:X", "X", null, Severity.Info, Kind.Progress, "Downloading ${i * 10}%")
            clock.advance(seconds = 1)
        }

        val g = board.groups.value.single()
        assertEquals(1, g.count, "a run of progress ticks stays a single live entry")
        assertEquals("Downloading 90%", g.latest.title, "latest tick wins")
    }

    @Test
    fun `a progress run before a terminal collapses to progress-plus-terminal`() {
        val board = newBoard()
        repeat(5) { board.push("pack:X", "X", null, Severity.Info, Kind.Progress, "tick") }
        board.push("pack:X", "X", null, Severity.Critical, Kind.Sticky, "failed")

        val g = board.groups.value.single()
        assertEquals(2, g.count, "the whole progress run is one entry; the terminal is the other")
        assertEquals("failed", g.latest.title)
    }

    @Test
    fun `group history is capped at historyPerGroup`() {
        val board = NoticeBoard(historyPerGroup = 2, clock = clock::now)
        board.push("k", "X", null, Severity.Info, Kind.OneShot, "e1")
        board.push("k", "X", null, Severity.Info, Kind.OneShot, "e2")
        board.push("k", "X", null, Severity.Info, Kind.OneShot, "e3")

        val g = board.groups.value.single()
        assertEquals(2, g.count, "oldest event dropped at the cap")
        assertEquals("e3", g.events[0].title)
        assertEquals("e2", g.events[1].title)
    }

    @Test
    fun `severity is max across events`() {
        val board = newBoard()
        board.push("k", "X", null, Severity.Info,     Kind.OneShot, "info")
        board.push("k", "X", null, Severity.Critical, Kind.Sticky,  "boom")
        // A later non-critical event must NOT visually downgrade the
        // group -- max wins so the user does not lose track of the
        // earlier critical when scanning the stack.
        board.push("k", "X", null, Severity.Info,     Kind.OneShot, "muted recovery")

        val g = board.groups.value.single()
        assertEquals(Severity.Critical, g.severity)
    }

    @Test
    fun `kind follows the latest event, not the max`() {
        val board = newBoard()
        board.push("k", "X", null, Severity.Info,    Kind.Progress, "downloading")
        board.push("k", "X", null, Severity.Success, Kind.OneShot,  "done")

        val g = board.groups.value.single()
        assertEquals(Kind.OneShot, g.kind, "lifecycle tracks current state")
    }

    @Test
    fun `touched group floats to the front of the stack`() {
        val board = newBoard()
        board.push("k1", "First",  null, Severity.Info, Kind.OneShot, "1")
        board.push("k2", "Second", null, Severity.Info, Kind.OneShot, "2")
        board.push("k3", "Third",  null, Severity.Info, Kind.OneShot, "3")
        // Touch k1 -- it should float to the top, k3 / k2 follow.
        board.push("k1", "First",  null, Severity.Info, Kind.OneShot, "1 again")

        val keys = board.groups.value.map { it.sourceKey }
        assertEquals(listOf("k1", "k3", "k2"), keys)
    }

    @Test
    fun `dismiss removes the group and is idempotent on unknown key`() {
        val board = newBoard()
        board.push("k", "X", null, Severity.Info, Kind.OneShot, "hi")
        board.dismiss("k")
        assertTrue(board.groups.value.isEmpty())

        board.dismiss("k")
        board.dismiss("never-existed")
        assertTrue(board.groups.value.isEmpty())
    }

    @Test
    fun `kind auto-dismiss policy is consistent with the docs`() {
        // The renderer + driver depend on these values; lock them in.
        assertNull(Kind.Progress.autoDismissAfter(Severity.Info))
        assertNull(Kind.Sticky.autoDismissAfter(Severity.Critical))
        assertNull(Kind.ActionRequired.autoDismissAfter(Severity.Success))
        assertEquals(5,  Kind.OneShot.autoDismissAfter(Severity.Info)?.inWholeSeconds)
        assertEquals(4,  Kind.OneShot.autoDismissAfter(Severity.Success)?.inWholeSeconds)
        assertEquals(30, Kind.OneShot.autoDismissAfter(Severity.Warn)?.inWholeSeconds)
        assertEquals(30, Kind.OneShot.autoDismissAfter(Severity.Critical)?.inWholeSeconds)
    }

    @Test
    fun `push forwards a serializable projection to the archive hook`() {
        val recorded = mutableListOf<PersistedNotification>()
        val board = NoticeBoard(clock = clock::now, archive = { recorded += it })
        board.push("pack:X", "Create", "http://i.png", Severity.Warn, Kind.OneShot, "Done", body = "ok")

        assertEquals(1, recorded.size)
        val p = recorded.single()
        assertEquals("pack:X", p.sourceKey)
        assertEquals("Create", p.sender)
        assertEquals("http://i.png", p.iconUrl)
        assertEquals(Severity.Warn, p.severity)
        assertEquals(Kind.OneShot, p.kind)
        assertEquals("Done", p.title)
        assertEquals("ok", p.body)
    }

    @Test
    fun `push threads the glyph onto the group and the archive projection`() {
        val recorded = mutableListOf<PersistedNotification>()
        val board = NoticeBoard(clock = clock::now, archive = { recorded += it })
        board.push(
            sourceKey = "launcher.update",
            sender    = "Nexira",
            iconUrl   = null,
            severity  = Severity.Info,
            kind      = Kind.ActionRequired,
            title     = "Update available",
            glyph     = NotifGlyph.Update,
        )

        assertEquals(NotifGlyph.Update, board.groups.value.single().glyph, "group carries the glyph for the live card")
        assertEquals(NotifGlyph.Update, recorded.single().glyph, "history projection carries the glyph too")
    }

    private class FixedClock(start: Instant = Instant.parse("2026-05-26T00:00:00Z")) {
        private var current: Instant = start
        fun now(): Instant = current
        fun advance(seconds: Long) { current = current.plusSeconds(seconds) }
    }

    @Test
    fun `a failure body is redacted before it is shown or archived`() {
        val archived = mutableListOf<PersistedNotification>()
        val board = NoticeBoard(clock = clock::now, archive = { archived += it })
        board.push(
            sourceKey = "pack:X",
            sender    = "X",
            iconUrl   = null,
            severity  = Severity.Critical,
            kind      = Kind.Sticky,
            title     = "X failed",
            body      = "GET https://example/auth?accessToken=AAAA1234SECRET returned 500",
        )

        val shown = board.groups.value.single().latest.body.orEmpty()
        assertTrue("AAAA1234SECRET" !in shown, "the token reaches the toast")
        assertTrue("AAAA1234SECRET" !in archived.single().body.orEmpty(), "the token reaches the history on disk")
    }
}
