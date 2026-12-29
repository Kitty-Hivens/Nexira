package dev.hivens.pack.page.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The three decisions inside the drag gesture, apart from the pointer plumbing
 * that carries them: where the range ends, which row the pointer is over, and how
 * hard the list scrolls near an end. Each is the kind that looks obviously right
 * and is wrong at an edge.
 */
class DragSelectTest {

    private val viewport = 600

    @Test
    fun `away from both ends the list does not move`() {
        assertEquals(0f, edgeScrollRate(300f, viewport))
        assertEquals(0f, edgeScrollRate(120f, viewport))
        assertEquals(0f, edgeScrollRate(480f, viewport))
    }

    @Test
    fun `the rate grows as the pointer nears an end`() {
        val near = edgeScrollRate(80f, viewport)
        val nearer = edgeScrollRate(30f, viewport)
        val edge = edgeScrollRate(0f, viewport)
        assertTrue(near < 0f && nearer < near && edge <= nearer, "$near -> $nearer -> $edge")
        assertEquals(-1f, edge)
    }

    @Test
    fun `the two ends pull opposite ways`() {
        assertTrue(edgeScrollRate(10f, viewport) < 0f, "the top pulls towards the start")
        assertTrue(edgeScrollRate(590f, viewport) > 0f, "the bottom pulls towards the end")
    }

    @Test
    fun `past an end the rate is held at full rather than run away`() {
        assertEquals(-1f, edgeScrollRate(-40f, viewport))
        assertEquals(1f, edgeScrollRate(viewport + 40f, viewport))
    }

    @Test
    fun `a viewport shorter than two bands does not pull both ways at once`() {
        // Bands wider than half the viewport would overlap, and a point inside
        // both would answer to whichever branch was written first.
        val tiny = 100
        val middle = edgeScrollRate(50f, tiny)
        assertEquals(0f, middle, "the exact middle belongs to neither end")
        assertTrue(edgeScrollRate(10f, tiny) < 0f)
        assertTrue(edgeScrollRate(90f, tiny) > 0f)
    }

    @Test
    fun `a viewport with no height is not divided by`() {
        assertEquals(0f, edgeScrollRate(0f, 0))
    }

    @Test
    fun `a range covers every row between its ends, in either direction`() {
        // A pointer moving faster than the event rate steps over rows. Marking
        // only what is under it leaves holes, and a run with holes is not the run
        // the user drew, which is what "sometimes it skips" looks like.
        assertEquals(listOf(3, 4, 5, 6), between(3, 6).toList())
        assertEquals(listOf(3, 4, 5, 6), between(6, 3).toList(), "dragging up covers the same rows")
        assertEquals(listOf(4), between(4, 4).toList(), "standing still covers one row")
    }

    // ----- which row the pointer is over -----

    /** Ten rows a hundred tall, so a row's centre sits fifty past its top. */
    private val rows = (0..9).map { RowSpan(index = it, offset = it * 100, size = 100) }

    @Test
    fun `a hold is on the row under the pointer, in either half of it`() {
        // The upper half of a row counted as the row above it, so a hold there selected that one, and both once the
        // hand moved a pixel, with Delete a press away.
        for (y in listOf(301f, 349f, 350f, 399f)) {
            assertEquals(3, rowUnder(rows, y), "pressed at $y")
            assertEquals(3, rowReached(rows, anchor = 3, y), "held still at $y")
        }
    }

    @Test
    fun `a row joins once the pointer comes to its middle, going down or up`() {
        assertEquals(3, rowReached(rows, 3, 449f), "inside the next row, short of its middle")
        assertEquals(4, rowReached(rows, 3, 450f))
        assertEquals(5, rowReached(rows, 3, 550f))
        assertEquals(3, rowReached(rows, 3, 251f), "inside the row above, short of its middle")
        assertEquals(2, rowReached(rows, 3, 250f))
        assertEquals(1, rowReached(rows, 3, 150f))
    }

    @Test
    fun `past either end the nearest row is held rather than lost`() {
        assertEquals(0, rowReached(rows, 3, -500f), "above everything is the first row")
        assertEquals(9, rowReached(rows, 3, 5000f), "below everything is the last row")
    }

    @Test
    fun `a gap between rows belongs to the row whose middle was last passed`() {
        val spaced = listOf(RowSpan(0, 0, 100), RowSpan(1, 106, 100), RowSpan(2, 212, 100))
        assertEquals(0, rowReached(spaced, 0, 103f), "in the gap, before the next middle")
        assertEquals(1, rowReached(spaced, 0, 160f), "past the next middle")
        assertEquals(2, rowReached(spaced, 2, 209f), "going up, before the next middle")
    }

    @Test
    fun `the rows scrolled past stay in the run while the row it began on is out of sight`() {
        val further = rows.map { it.copy(index = it.index + 20) }
        assertEquals(19, rowReached(further, 3, 10f), "short of the first middle in sight, and past all above it")
        assertEquals(20, rowReached(further, 3, 50f))
        assertEquals(30, rowReached(further, 40, 990f), "the same coming from below")
        assertEquals(29, rowReached(further, 40, 950f))
    }

    @Test
    fun `a list with no rows answers nothing`() {
        assertEquals(null, rowReached(emptyList(), 0, 10f))
        assertEquals(null, rowUnder(emptyList(), 10f))
    }

    @Test
    fun `a tap in the gap between two rows falls to the nearer one`() {
        val spaced = listOf(RowSpan(0, 0, 100), RowSpan(1, 106, 100))
        assertEquals(0, rowUnder(spaced, 102f), "inside neither, nearer the first")
        assertEquals(1, rowUnder(spaced, 105f), "inside neither, nearer the second")
    }

    @Test
    fun `a press in the room under the last row is on none, and a drag there keeps the last row`() {
        val end = rows.last().let { it.offset + it.size }
        assertEquals(null, rowUnder(rows, end + 40f))
        assertEquals(rows.last().index, rowReached(rows, 3, end + 40f))
    }

    // ----- the range the drag draws -----

    /** Nothing selected to begin with, which is the ordinary case. */
    private fun fresh() = DragRange(anchor = 3, paint = true)

    private fun apply(state: MutableMap<Int, Boolean>, changes: List<RowChange>) {
        for (change in changes) state[change.index] = change.selected
    }

    @Test
    fun `the anchor is taken as soon as the hold lands`() {
        val state = mutableMapOf<Int, Boolean>()
        apply(state, fresh().moveTo(3) { false })
        assertEquals(mapOf(3 to true), state)
    }

    @Test
    fun `moving away grows the range and moving back gives those rows up`() {
        // This is the whole point of the class. Before it, a drag begun on an
        // unselected row could only ever add, and taking anything off meant
        // lifting the finger and holding again on a row that was selected.
        val range = fresh()
        val state = mutableMapOf<Int, Boolean>()
        apply(state, range.moveTo(3) { false })
        apply(state, range.moveTo(6) { false })
        assertEquals(mapOf(3 to true, 4 to true, 5 to true, 6 to true), state)

        apply(state, range.moveTo(4) { false })
        assertEquals(
            mapOf(3 to true, 4 to true, 5 to false, 6 to false),
            state,
            "the rows the range left are back to what they were",
        )
    }

    @Test
    fun `a row that was already selected is given back as selected`() {
        // What a row held before the gesture is what it gets back, never a blanket
        // false, or dragging over a selection and back would quietly clear it.
        val range = fresh()
        val state = mutableMapOf(5 to true)
        val was = { i: Int -> state[i] ?: false }
        apply(state, range.moveTo(3, was))
        apply(state, range.moveTo(6, was))
        apply(state, range.moveTo(3, was))
        assertEquals(true, state[5], "row 5 was selected before the drag and still is")
        assertEquals(false, state[4], "row 4 was not, and is not")
    }

    @Test
    fun `crossing the anchor turns the range over and restores the far side`() {
        val range = fresh()
        val state = mutableMapOf<Int, Boolean>()
        apply(state, range.moveTo(3) { false })
        apply(state, range.moveTo(5) { false })
        apply(state, range.moveTo(1) { false })
        assertEquals(
            mapOf(1 to true, 2 to true, 3 to true, 4 to false, 5 to false),
            state,
            "the rows above the anchor are taken and the ones below are given back",
        )
    }

    /**
     * The decision this replaced read the direction off the anchor, so a hold inside a running
     * selection, where the row under the finger is usually selected, cleared what it covered. A
     * drag adds wherever it begins, and removing is a tap.
     */
    @Test
    fun `a drag begun inside a running selection extends it`() {
        val range = DragRange(anchor = 3, paint = true)
        val state = mutableMapOf(1 to true, 2 to true, 3 to true, 4 to false, 5 to false)
        val was = { i: Int -> state[i] ?: false }
        apply(state, range.moveTo(3, was))
        apply(state, range.moveTo(5, was))
        assertEquals(mapOf(1 to true, 2 to true, 3 to true, 4 to true, 5 to true), state)

        apply(state, range.moveTo(4, was))
        assertEquals(false, state[5], "row 5 left the range and is back to what it was")
        assertEquals(true, state[3], "the anchor stays selected, since it was before the drag")
    }

    @Test
    fun `a move that does not change the range asks for nothing`() {
        val range = fresh()
        range.moveTo(3) { false }
        range.moveTo(6) { false }
        assertEquals(emptyList(), range.moveTo(6) { false }, "the same end twice is no work")
    }

    @Test
    fun `a row is asked what it held only the first time the range reaches it`() {
        // The caller's answer changes under the gesture, since the gesture itself
        // is what changes it. Asking twice would record what this drag had already
        // done as what the row held before it.
        val asked = mutableListOf<Int>()
        val range = fresh()
        val state = mutableMapOf<Int, Boolean>()
        val was = { i: Int -> asked += i; state[i] ?: false }
        apply(state, range.moveTo(3, was))
        apply(state, range.moveTo(5, was))
        apply(state, range.moveTo(3, was))
        apply(state, range.moveTo(5, was))
        assertEquals(listOf(3, 4, 5), asked, "each row once, however often the range crosses it")
    }
}
