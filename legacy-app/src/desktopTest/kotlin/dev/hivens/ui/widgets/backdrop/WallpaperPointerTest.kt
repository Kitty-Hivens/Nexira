package dev.hivens.ui.widgets.backdrop

import androidx.compose.ui.geometry.Offset
import dev.hivens.widget.api.WindowState
import kotlin.test.Test
import kotlin.test.assertEquals

/** Where the wallpaper takes the pointer to be, as a fraction of the window it moves under. */
class WallpaperPointerTest {

    private val window = WindowState.Unknown.copy(width = 800, height = 400)

    @Test
    fun `the pointer is a fraction of the window`() {
        assertEquals(Offset(0.25f, 0.5f), normalized(Offset(200f, 200f), window))
    }

    @Test
    fun `no pointer, or no window to measure by, is the centre`() {
        assertEquals(Offset(0.5f, 0.5f), normalized(null, window))
        assertEquals(Offset(0.5f, 0.5f), normalized(Offset(10f, 10f), null))
    }

    @Test
    fun `a pointer past the edge holds at the edge`() {
        assertEquals(Offset(1f, 0f), normalized(Offset(900f, -5f), window))
    }
}
