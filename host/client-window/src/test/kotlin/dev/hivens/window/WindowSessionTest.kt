package dev.hivens.window

import dev.hivens.platform.api.ScreenRect
import dev.hivens.platform.api.WindowHandle
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.window.api.FramePart
import dev.hivens.window.api.PressTest
import dev.hivens.window.api.Window
import dev.hivens.window.api.WindowAllows
import dev.hivens.window.api.WindowIcon
import dev.hivens.window.api.WindowState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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

    /**
     * A record a build before this wrote carried a field saying which units its frame was in. The field is gone,
     * because the answer was always the same one, and a record that still has it has to read without it.
     */
    @Test
    fun `a record written by an older build still reads`() {
        val dir = Files.createTempDirectory("window-old")
        dir.resolve(SavedWindow.FILE)
            .writeText("""{"maximized":false,"x":100,"y":50,"width":1100,"height":720,"pixels":true}""")
        assertEquals(SavedWindow(maximized = false, x = 100, y = 50, width = 1100, height = 720), SavedWindow.read(dir))
    }

    /**
     * What is written down is the frame the window stood in on the DESKTOP, and a window reports its size in pixels.
     *
     * The whole point of the test: on a screen that scales, recording the reported size meant the next start asked
     * for a window that much larger, and the one after that larger again, so the window grew every time it was
     * opened until a work area stopped it. It cannot be seen on a screen of scale 1, where the two numbers are one.
     */
    @Test
    fun `the frame written down is in the desktop's units, not the pixels the window reports`() {
        val dense = WindowStand(WindowState(width = 1280, height = 800, x = 200, y = 100, scale = 2f, density = 2f))
        assertEquals(
            SavedWindow(maximized = false, x = 200, y = 100, width = 640, height = 400),
            WindowSessionRecorder(dense, initialNormal = null) {}.snapshot(),
        )

        val ordinary = WindowStand(WindowState(width = 1280, height = 800, x = 200, y = 100, scale = 1f))
        assertEquals(
            SavedWindow(maximized = false, x = 200, y = 100, width = 1280, height = 800),
            WindowSessionRecorder(ordinary, initialNormal = null) {}.snapshot(),
        )
    }

    /** Windows and X11 at 150 percent: the content is drawn larger and the desktop still counts in pixels. */
    @Test
    fun `a scaled screen whose desktop counts in pixels keeps the window's size`() {
        val scaled = WindowStand(WindowState(width = 1032, height = 800, x = 200, y = 100, scale = 1.5f, density = 1f))
        assertEquals(
            SavedWindow(maximized = false, x = 200, y = 100, width = 1032, height = 800),
            WindowSessionRecorder(scaled, initialNormal = null) {}.snapshot(),
        )
    }

    /** The density is a quotient of whole numbers, so cutting instead of rounding would lose a unit at a start. */
    @Test
    fun `a frame at a density between whole numbers is given back exactly`() {
        for (width in 640..2560) {
            val pixels = (width * 1.5f).toInt()
            val stand = WindowStand(WindowState(width = pixels, height = 1200, scale = 1.5f, density = pixels / width.toFloat()))
            assertEquals(width, WindowSessionRecorder(stand, initialNormal = null) {}.snapshot()?.width)
        }
    }

    @Test
    fun `a window left in the full screen is recorded as it stood before`() {
        val state = MutableStateFlow(WindowState(width = 1100, height = 720, x = 50, y = 40))
        val recorder = WindowSessionRecorder(WindowStand(state), initialNormal = null) {}
        recorder.snapshot()
        val normal = SavedWindow(maximized = false, x = 50, y = 40, width = 1100, height = 720)

        state.value = WindowState(width = 2560, height = 1440, visibility = WindowVisibility.Fullscreen)
        assertEquals(normal, recorder.snapshot(), "the whole screen is not the frame to come back to")

        state.value = WindowState(width = 2560, height = 1400, visibility = WindowVisibility.Maximized)
        recorder.snapshot()
        state.value = WindowState(width = 2560, height = 1440, visibility = WindowVisibility.Fullscreen)
        assertEquals(normal.copy(maximized = true), recorder.snapshot(), "it filled the work area before")

        state.value = WindowState(width = 2560, height = 1400, visibility = WindowVisibility.Minimized)
        assertEquals(normal.copy(maximized = true), recorder.snapshot(), "closed from the taskbar it was maximized too")
    }

    /** A density the windowing system has not answered yet counts as one, never as zero. */
    @Test
    fun `a window that has not been told its density is recorded as it stands`() {
        val unsaid = WindowStand(WindowState(width = 1280, height = 800, x = 0, y = 0, density = 0f))
        assertEquals(
            SavedWindow(maximized = false, x = 0, y = 0, width = 1280, height = 800),
            WindowSessionRecorder(unsaid, initialNormal = null) {}.snapshot(),
        )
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

    /**
     * A window that only has a state. The recorder reads nothing else of one, and what is being checked is which
     * units come out, so commanding it is beside the point and every command here says so by doing nothing.
     */
    private class WindowStand(override val state: StateFlow<WindowState>) : Window {
        constructor(state: WindowState) : this(MutableStateFlow(state))

        override val handle = WindowHandle(1)

        override fun resize(width: Int, height: Int) = Unit
        override fun move(x: Int, y: Int) = Unit
        override fun icon(icon: WindowIcon?) = Unit
        override fun allow(allows: WindowAllows) = Unit
        override fun minimumSize(width: Int, height: Int) = Unit
        override fun show(visibility: WindowVisibility) = Unit
        override fun visible(visible: Boolean) = Unit
        override fun raise() = Unit
        override fun title(title: String) = Unit
        override fun frame(part: FramePart) = Unit
        override fun takesPress(test: PressTest?) = Unit
        override fun requestClose() = Unit
        override fun close() = Unit
    }
}
