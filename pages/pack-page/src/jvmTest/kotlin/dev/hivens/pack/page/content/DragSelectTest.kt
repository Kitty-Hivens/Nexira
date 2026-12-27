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
    fun `a row takes over only once the pointer passes its middle`() {
        // The fault this replaces: the row changed hands at its first pixel, so a
        // hand a little past a boundary took a row it never reached the middle of.
        assertEquals(0, rowPassed(rows, 99f), "a pixel short of the next row's top")
        assertEquals(0, rowPassed(rows, 101f), "just inside the next row, which is not enough")
        assertEquals(0, rowPassed(rows, 149f), "a pixel short of its middle, still the row above")
        assertEquals(1, rowPassed(rows, 150f), "its middle, which is where it changes hands")
        assertEquals(1, rowPassed(rows, 249f))
        assertEquals(2, rowPassed(rows, 250f))
    }

    @Test
    fun `the same line answers going either way`() {
        // One threshold per boundary and no hysteresis, so a hand resting on a
        // boundary cannot flicker between two rows.
        for (y in listOf(150f, 250f, 650f)) {
            assertEquals(rowPassed(rows, y), rowPassed(rows, y), "$y answers one row")
        }
        assertEquals(1, rowPassed(rows, 150f))
        assertEquals(0, rowPassed(rows, 149.9f))
    }

    @Test
    fun `past either end the nearest row is held rather than lost`() {
        assertEquals(0, rowPassed(rows, -500f), "above everything is the first row")
        assertEquals(9, rowPassed(rows, 5000f), "below everything is the last row")
    }

    @Test
    fun `a gap between rows belongs to the row whose middle was last passed`() {
        // Rows with space between them: a pointer in the gap is inside no row at
        // all, and answering nothing there would stall a drag passing through.
        val spaced = listOf(RowSpan(0, 0, 100), RowSpan(1, 106, 100), RowSpan(2, 212, 100))
        assertEquals(0, rowPassed(spaced, 103f), "in the gap, before the next middle")
        assertEquals(1, rowPassed(spaced, 160f), "past the next middle")
    }

    @Test
    fun `a list with no rows answers nothing`() {
        assertEquals(null, rowPassed(emptyList(), 10f))
        assertEquals(null, rowUnder(emptyList(), 10f))
    }

    @Test
    fun `a tap picks the row it landed in, not the one whose middle it passed`() {
        // A tap has no direction, so there is nothing for a midpoint to be a
        // threshold between. Deciding it the drag's way meant a tap on the upper
        // half of a row picked the row above, seen by tapping a real list.
        assertEquals(1, rowUnder(rows, 101f), "just inside the second row is the second row")
        assertEquals(1, rowUnder(rows, 149f), "still inside it, short of its middle")
        assertEquals(0, rowPassed(rows, 101f), "while a drag there has not reached it yet")
    }

    @Test
    fun `a tap in the gap between two rows falls to the nearer one`() {
        val spaced = listOf(RowSpan(0, 0, 100), RowSpan(1, 106, 100))
        assertEquals(0, rowUnder(spaced, 102f), "inside neither, nearer the first")
        assertEquals(1, rowUnder(spaced, 105f), "inside neither, nearer the second")
    }

    @Test
    fun `a tap in the room under the last row picks nothing, and a drag there keeps the last row`() {
        val end = rows.last().let { it.offset + it.size }
        assertEquals(null, rowUnder(rows, end + 40f))
        assertEquals(rows.last().index, rowPassed(rows, end + 40f))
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
