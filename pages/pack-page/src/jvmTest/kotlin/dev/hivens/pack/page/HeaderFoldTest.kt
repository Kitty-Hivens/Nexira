package dev.hivens.pack.page

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import kotlin.test.Test
import kotlin.test.assertEquals

class HeaderFoldTest {

    private val wheel = NestedScrollSource.UserInput

    private fun HeaderFold.before(y: Float) = onPreScroll(Offset(0f, y), wheel).y
    private fun HeaderFold.after(left: Float) = onPostScroll(Offset.Zero, Offset(0f, left), wheel).y

    @Test
    fun `scrolling down folds the header first and leaves the list the rest`() {
        val fold = HeaderFold().apply { range = 100f }
        assertEquals(-60f, fold.before(-60f))
        assertEquals(-40f, fold.before(-60f), "only what was left to fold is taken")
        assertEquals(0f, fold.before(-60f))
        assertEquals(1f, fold.share)
    }

    @Test
    fun `scrolling up is the list's until it is at its top`() {
        val fold = HeaderFold().apply { range = 100f }
        fold.before(-100f)
        assertEquals(0f, fold.before(30f))
        assertEquals(1f, fold.share)
        assertEquals(30f, fold.after(30f))
        assertEquals(70f, fold.pixels)
        assertEquals(70f, fold.after(500f), "it takes no more than it needs to stand open")
        assertEquals(0f, fold.share)
    }

    @Test
    fun `a window that leaves less to fold does not keep the header folded further`() {
        val fold = HeaderFold().apply { range = 100f }
        fold.before(-100f)
        fold.range = 40f
        assertEquals(40f, fold.pixels)
        assertEquals(40f, fold.after(90f), "and it opens from where it stands")
    }
}
