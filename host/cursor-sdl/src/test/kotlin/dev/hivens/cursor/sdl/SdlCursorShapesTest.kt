package dev.hivens.cursor.sdl

import dev.hivens.cursor.api.CursorShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The table, read without a windowing system.
 *
 * The same reason the key table has its own test: a wrong entry draws the wrong cursor, throws nothing and is found
 * by somebody noticing that the edge of a window offers to move it.
 */
class SdlCursorShapesTest {

    /**
     * The shapes SDL can draw are each their own cursor. [STOOD_IN_FOR] is the list of the ones it cannot, which is
     * where two meanings land on one cursor on purpose.
     */
    @Test
    fun `every shape SDL can draw has a cursor of its own`() {
        val own = CursorShape.entries - STOOD_IN_FOR
        val mapped = own.map(::sdlShape)
        assertEquals(mapped.size, mapped.toSet().size, "two shapes share one cursor: ${own.zip(mapped)}")
    }

    /**
     * The hands stand in, and this is the reminder to undo it.
     *
     * SDL gained its own grab and grabbing cursors for 3.6.0, which is unreleased, so both answer the four arrows for
     * now. When the binding carries them, this test fails on the shape that was given its own cursor, which is the
     * point of naming the stand-in here rather than leaving it to be noticed.
     */
    @Test
    fun `the hands stand in with the four arrows until SDL has them`() {
        assertEquals(setOf(CursorShape.Grab, CursorShape.Grabbing), STOOD_IN_FOR.toSet())
        STOOD_IN_FOR.forEach { assertEquals(sdlShape(CursorShape.Move), sdlShape(it), "$it") }
    }

    /** The two that are easiest to swap, and the swap is invisible until a window is resized by its corner. */
    @Test
    fun `the diagonals are not each other`() {
        assertTrue(sdlShape(CursorShape.ResizeNorthWestSouthEast) != sdlShape(CursorShape.ResizeNorthEastSouthWest))
        assertTrue(sdlShape(CursorShape.ResizeHorizontal) != sdlShape(CursorShape.ResizeVertical))
    }

    /** Waiting and working are different cursors on every desktop, and telling them apart is the point of having both. */
    @Test
    fun `waiting and still answering are told apart`() {
        assertTrue(sdlShape(CursorShape.Wait) != sdlShape(CursorShape.Progress))
    }

    private companion object {
        /** The meanings SDL has no cursor for, each answered with the nearest it has. */
        private val STOOD_IN_FOR = listOf(CursorShape.Grab, CursorShape.Grabbing)
    }
}
