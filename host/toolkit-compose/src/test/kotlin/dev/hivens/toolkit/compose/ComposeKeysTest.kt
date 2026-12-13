package dev.hivens.toolkit.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerIcon
import dev.hivens.cursor.api.CursorShape
import dev.hivens.platform.api.PlatformKey
import dev.hivens.platform.api.PointerButton
import java.awt.Cursor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The tables, read without a window.
 *
 * Worth a test of its own because a key table is where a silent mistake lives: a wrong entry draws nothing, throws
 * nothing and is only found by somebody pressing that key and nothing happening.
 */
class ComposeKeysTest {

    /** A key the platform names and the table forgot would arrive as a letter nobody pressed. */
    @Test
    fun `every key the platform names has a Compose key, and only Unknown is unknown`() {
        val wrong = PlatformKey.entries.filter { it != PlatformKey.Unknown && composeKey(it) == Key.Unknown }
        assertTrue(wrong.isEmpty(), "these keys fall through to Unknown: $wrong")
        assertEquals(Key.Unknown, composeKey(PlatformKey.Unknown))
    }

    /** Two platform keys mapping to one Compose key would make one of them act as the other. */
    @Test
    fun `no two keys land on the same Compose key, apart from the modifier sides`() {
        val mapped = PlatformKey.entries.filter { it != PlatformKey.Unknown }.map { composeKey(it) }
        assertEquals(mapped.size, mapped.toSet().size, "two platform keys share a Compose key")
    }

    @Test
    fun `the letters and the digits are themselves and not each other`() {
        assertEquals(Key.A, composeKey(PlatformKey.A))
        assertEquals(Key.Z, composeKey(PlatformKey.Z))
        assertEquals(Key.Zero, composeKey(PlatformKey.Digit0))
        assertEquals(Key.Nine, composeKey(PlatformKey.Digit9))
    }

    /** Middle is Compose's Tertiary, which is the one name in the table that is not the same word. */
    @Test
    fun `every pointer button has a Compose button`() {
        val mapped = PointerButton.entries.map { composeButton(it) }
        assertEquals(mapped.size, mapped.toSet().size, "two buttons share a Compose button")
    }

    /**
     * The pointers Compose itself hands out, which is what a widget asking for a hand or a text bar ends up with.
     *
     * Worth naming one by one: this whole table used to be an empty method body, so every pointer in the launcher
     * came out as the plain arrow and nothing said so.
     */
    @Test
    fun `the pointers Compose hands out are asked for by the meaning they have`() {
        assertEquals(CursorShape.Default, cursorShape(PointerIcon.Default))
        assertEquals(CursorShape.Pointer, cursorShape(PointerIcon.Hand))
        assertEquals(CursorShape.Text, cursorShape(PointerIcon.Text))
        assertEquals(CursorShape.Crosshair, cursorShape(PointerIcon.Crosshair))
    }

    /**
     * The eight edges a window is pulled by, which the look's cursor axis answers with the platform's own arrows.
     *
     * The diagonals are the ones to check: the contract names them by the line they run along rather than by which
     * way the arrow points, so each pair has to land on one shape and the two pairs must not land on the same one.
     */
    @Test
    fun `an edge pulled to resize keeps the line it runs along`() {
        assertEquals(CursorShape.ResizeVertical, cursorShape(resize(Cursor.N_RESIZE_CURSOR)))
        assertEquals(CursorShape.ResizeVertical, cursorShape(resize(Cursor.S_RESIZE_CURSOR)))
        assertEquals(CursorShape.ResizeHorizontal, cursorShape(resize(Cursor.W_RESIZE_CURSOR)))
        assertEquals(CursorShape.ResizeHorizontal, cursorShape(resize(Cursor.E_RESIZE_CURSOR)))
        assertEquals(CursorShape.ResizeNorthWestSouthEast, cursorShape(resize(Cursor.NW_RESIZE_CURSOR)))
        assertEquals(CursorShape.ResizeNorthWestSouthEast, cursorShape(resize(Cursor.SE_RESIZE_CURSOR)))
        assertEquals(CursorShape.ResizeNorthEastSouthWest, cursorShape(resize(Cursor.NE_RESIZE_CURSOR)))
        assertEquals(CursorShape.ResizeNorthEastSouthWest, cursorShape(resize(Cursor.SW_RESIZE_CURSOR)))
    }

    @Test
    fun `the waiting and the moving pointers are themselves`() {
        assertEquals(CursorShape.Wait, cursorShape(resize(Cursor.WAIT_CURSOR)))
        assertEquals(CursorShape.Move, cursorShape(resize(Cursor.MOVE_CURSOR)))
    }

    /**
     * A pointer this cannot name falls back to the ordinary one rather than to a guess.
     *
     * An interface may carry a pointer of its own, drawn from a picture, and the windowing system is asked for a
     * shape by MEANING: there is no meaning to pass on, so there is nothing to ask for.
     */
    @Test
    fun `a pointer with no meaning to ask for comes out as the ordinary one`() {
        val ours = object : PointerIcon {}
        assertEquals(CursorShape.Default, cursorShape(ours))
    }

    private fun resize(kind: Int): PointerIcon = PointerIcon(Cursor.getPredefinedCursor(kind))
}
