package dev.hivens.backgrounds

import androidx.compose.ui.geometry.Offset
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.window.api.WindowState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Where the wallpaper takes the pointer to be, as a fraction of the window it moves under. */
class WallpaperPointerTest {

    private val window = WindowState(width = 800, height = 400)

    @Test
    fun `the pointer is a fraction of the window`() {
        assertEquals(Offset(0.25f, 0.5f), normalized(Offset(200f, 200f), window))
    }

    @Test
    fun `the fraction is the same on a scaled screen, whose window counts more pixels than dp`() {
        assertEquals(Offset(0.25f, 0.5f), normalized(Offset(200f, 200f), window.copy(width = 1600, height = 800, scale = 2f)))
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

    @Test
    fun `a window without the keyboard is still being looked at`() {
        // The wallpaper used to stop the moment focus went, so a window plainly
        // visible beside another one was frozen while somebody was watching it.
        assertTrue(window.copy(focused = false).lookedAt())
        assertTrue(window.copy(focused = true).lookedAt())
    }

    @Test
    fun `a minimised window is not`() {
        assertFalse(window.copy(visibility = WindowVisibility.Minimized, focused = true).lookedAt())
        assertFalse(window.copy(visibility = WindowVisibility.Minimized, focused = false).lookedAt())
    }

    @Test
    fun `a window the platform has not described yet is not looked at`() {
        assertFalse(null.lookedAt())
    }
}
