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

    @Test
    fun `every shape the contract names has a cursor of its own`() {
        val mapped = CursorShape.entries.map(::sdlShape)
        assertEquals(mapped.size, mapped.toSet().size, "two shapes share one cursor: ${CursorShape.entries.zip(mapped)}")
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
}
