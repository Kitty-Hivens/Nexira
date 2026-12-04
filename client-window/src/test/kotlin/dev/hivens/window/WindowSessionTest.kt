package dev.hivens.window

import dev.hivens.platform.api.ScreenRect
import java.nio.file.Files
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the window opens as, from what was saved and the screens there are now. */
class WindowSessionTest {

    // A 1920x1080 monitor with a 48 px taskbar at the bottom, and a second one to its right.
    private val left = ScreenRect(0, 0, 1920, 1032)
    private val right = ScreenRect(1920, 0, 2560, 1400)
    private val restore = WindowSize(1100, 720)
    private val floor = WindowSize(800, 600)

    private fun open(saved: SavedWindow?, areas: List<ScreenRect> = listOf(left, right), placeable: Boolean = true, firstMaximized: Boolean = true) =
        openingFrame(saved, areas, areas.first(), restore, floor, placeable, firstMaximized)

    @Test
    fun `a first run opens maximised over the primary work area`() {
        val frame = open(null)
        assertTrue(frame.maximized)
        assertEquals(left, frame.bounds)
        assertNull(frame.normal, "nothing chosen yet, so the first restore picks its own size")
    }

    @Test
    fun `a first run that is not asked to open maximised opens as a window in the middle of the primary screen`() {
        val frame = open(null, firstMaximized = false)
        assertEquals(false, frame.maximized)
        assertEquals(restoredBounds(left, restore), frame.bounds)
        assertEquals(frame.bounds, frame.normal)
    }

    @Test
    fun `what was saved is stronger than what a first run opens as`() {
        val saved = SavedWindow(maximized = true, x = 100, y = 100, width = 1200, height = 800)
        assertTrue(open(saved, firstMaximized = false).maximized)
        assertEquals(false, open(saved.copy(maximized = false), firstMaximized = true).maximized)
    }

    @Test
    fun `a window manager that places windows itself is not asked for a window either`() {
        assertTrue(open(null, placeable = false, firstMaximized = false).maximized)
    }

    @Test
    fun `a window left as a window opens where it was left`() {
        val frame = open(SavedWindow(maximized = false, x = 200, y = 100, width = 1200, height = 800))
        assertEquals(false, frame.maximized)
        assertEquals(ScreenRect(200, 100, 1200, 800), frame.bounds)
        assertEquals(frame.bounds, frame.normal)
    }

    @Test
    fun `a window left maximised opens maximised on the screen it was on, and restores to its frame`() {
        val frame = open(SavedWindow(maximized = true, x = 2100, y = 200, width = 1200, height = 800))
        assertTrue(frame.maximized)
        assertEquals(right, frame.bounds)
        assertEquals(ScreenRect(2100, 200, 1200, 800), frame.normal)
    }

    @Test
    fun `a window on a monitor that is gone comes back to the primary one`() {
        val frame = open(SavedWindow(maximized = false, x = 2100, y = 200, width = 1200, height = 800), areas = listOf(left))
        assertEquals(restoredBounds(left, restore), frame.bounds)
    }

    @Test
    fun `a window bigger than its screen is shrunk to it`() {
        val frame = open(SavedWindow(maximized = false, x = 0, y = 0, width = 3000, height = 2000), areas = listOf(left))
        assertEquals(ScreenRect(0, 0, 1920, 1032), frame.bounds)
    }

    @Test
    fun `a window partly off screen stays where it is while its top can be grabbed`() {
        assertEquals(ScreenRect(1700, 900, 800, 600), fitToScreens(ScreenRect(1700, 900, 800, 600), listOf(left)))
    }

    @Test
    fun `a window with only a sliver of its top on screen is not kept`() {
        assertNull(fitToScreens(ScreenRect(1880, 1020, 800, 600), listOf(left)))
    }

    @Test
    fun `a window slightly above the top of the screen is brought down to it`() {
        assertEquals(ScreenRect(100, 0, 800, 600), fitToScreens(ScreenRect(100, -10, 800, 600), listOf(left)))
    }

    @Test
    fun `a window whose top is off every screen cannot be grabbed and is not kept`() {
        assertNull(fitToScreens(ScreenRect(100, -400, 800, 600), listOf(left)))
    }

    @Test
    fun `a window manager that places windows itself gets what it always got`() {
        val frame = open(SavedWindow(maximized = false, x = 200, y = 100, width = 1200, height = 800), placeable = false)
        assertTrue(frame.maximized)
        assertEquals(left, frame.bounds)
    }

    @Test
    fun `a record from before the host is read in the units it was written in`() {
        val old = SavedWindow(maximized = false, x = 100, y = 50, width = 1100, height = 720)
        assertEquals(false, old.pixels, "a record that does not say was written in the toolkit's user space")
        assertEquals(
            SavedWindow(maximized = false, x = 200, y = 100, width = 2200, height = 1440, pixels = true),
            old.inPixels(2f),
            "read as pixels on a dense screen it would open the window at half the size it was left",
        )
        // Already in pixels, or a screen that does not scale: nothing to convert.
        assertEquals(old.copy(pixels = true), old.inPixels(1f))
        assertEquals(old.copy(pixels = true), old.copy(pixels = true).inPixels(2f))
        assertEquals(true, SavedWindow.of(maximized = false, ScreenRect(0, 0, 10, 10)).pixels)
    }

    @Test
    fun `the record survives the file it is kept in, and a bad file reads as nothing`() {
        val dir = Files.createTempDirectory("window")
        val saved = SavedWindow(maximized = true, x = -10, y = 20, width = 1300, height = 900)
        SavedWindow.write(dir, saved)
        assertEquals(saved, SavedWindow.read(dir))

        dir.resolve(SavedWindow.FILE).writeText("{not json")
        assertNull(SavedWindow.read(dir))
        dir.resolve(SavedWindow.FILE).writeText("""{"maximized":false,"x":0,"y":0,"width":0,"height":0}""")
        assertNull(SavedWindow.read(dir), "a frame of no size is not a frame")
        assertNull(SavedWindow.read(Files.createTempDirectory("empty")))
    }
}
