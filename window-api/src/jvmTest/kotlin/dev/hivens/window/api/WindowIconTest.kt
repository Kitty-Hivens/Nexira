package dev.hivens.window.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * An icon is a value, and the only reason this needs saying is that it holds an array.
 *
 * A generated equals would compare the array by identity, so a window asked to wear the icon it is already wearing
 * would be told it is a different one and would set it again. That is a flicker per look change on some desktops,
 * and it is invisible in a diff.
 */
class WindowIconTest {

    private fun icon(w: Int = 2, h: Int = 2, fill: Int = 0xFF102030.toInt()) = WindowIcon(w, h, IntArray(w * h) { fill })

    @Test
    fun `two icons of the same pixels are the same icon`() {
        assertEquals(icon(), icon())
        assertEquals(icon().hashCode(), icon().hashCode())
    }

    @Test
    fun `icons of different pixels differ`() {
        assertNotEquals(icon(), icon(fill = 0xFF000000.toInt()))
        assertNotEquals(icon(), icon(w = 1, h = 4))
    }

    /** A size that does not match the pixels is refused where it is made, not drawn wrong where it is shown. */
    @Test
    fun `an icon whose size does not match its pixels is refused`() {
        val wrong = assertFailsWith<IllegalArgumentException> { WindowIcon(2, 2, IntArray(3)) }
        assertTrue("4" in wrong.message.orEmpty() && "3" in wrong.message.orEmpty(), wrong.message.orEmpty())
        assertFailsWith<IllegalArgumentException> { WindowIcon(0, 4, IntArray(0)) }
    }
}
