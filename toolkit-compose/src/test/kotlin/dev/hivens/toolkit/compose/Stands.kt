package dev.hivens.toolkit.compose

import dev.hivens.draw.api.DrawTarget
import dev.hivens.platform.api.Display
import dev.hivens.platform.api.FrameListener
import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.PlatformListener
import dev.hivens.platform.api.PlatformSubscription
import dev.hivens.platform.api.ScreenRect
import dev.hivens.platform.api.WindowHandle
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.window.api.Window
import dev.hivens.window.api.WindowAllows
import dev.hivens.window.api.WindowHitTest
import dev.hivens.window.api.WindowIcon
import dev.hivens.window.api.WindowState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Surface

/**
 * What stands in for the rest of the host while a frame is drawn.
 *
 * Only the window, the platform and the target are stood in for, and all three are stood in for honestly: the target
 * really is Skia drawing into memory, so a frame that reaches it is a frame. What is NOT stood in for is Compose, which
 * is the thing under test.
 */

/** A drawing target that is a Skia raster surface, so a frame can be read back pixel by pixel with no GPU. */
internal class RasterTarget(width: Int, height: Int) : DrawTarget {

    private var surface: Surface = Surface.makeRasterN32Premul(width, height)

    override var width: Int = width
        private set

    override var height: Int = height
        private set

    var frames: Int = 0
        private set

    override fun frame(block: (Canvas) -> Unit) {
        frames++
        surface.canvas.clear(0)
        block(surface.canvas)
    }

    override fun resize(width: Int, height: Int) {
        if (width <= 0 || height <= 0 || (width == this.width && height == this.height)) return
        this.width = width
        this.height = height
        surface.close()
        surface = Surface.makeRasterN32Premul(width, height)
    }

    override fun close() = surface.close()

    /** The pixel at [x], [y] as ARGB, read out of the surface the last frame was drawn into. */
    fun colourAt(x: Int, y: Int): Int {
        val bitmap = Bitmap()
        bitmap.allocN32Pixels(width, height)
        check(surface.readPixels(bitmap, 0, 0)) { "the surface gave no pixels back" }
        return bitmap.getColor(x, y)
    }
}

/** A window that is only its state, which is all a toolkit reads of one. */
internal class FakeWindow(width: Int, height: Int, focused: Boolean = true, scale: Float = 1f) : Window {

    private val _state = MutableStateFlow(WindowState(width = width, height = height, focused = focused, scale = scale))

    override val handle: WindowHandle = HANDLE
    override val state: StateFlow<WindowState> = _state

    override fun resize(width: Int, height: Int) {
        _state.value = _state.value.copy(width = width, height = height)
    }

    override fun move(x: Int, y: Int) {
        _state.value = _state.value.copy(x = x, y = y)
    }

    override fun icon(icon: WindowIcon?) = Unit

    override fun allow(allows: WindowAllows) {
        _state.value = _state.value.copy(allows = allows)
    }

    override fun minimumSize(width: Int, height: Int) = Unit

    override fun show(visibility: WindowVisibility) = Unit
    override fun visible(visible: Boolean) = Unit
    override fun raise() = Unit
    override fun title(title: String) = Unit
    override fun hitTest(test: WindowHitTest?) = Unit
    override fun close() = Unit

    companion object {
        val HANDLE: WindowHandle = WindowHandle(1L)
    }
}

/**
 * A platform that is already on its own thread and counts the frames asked of it.
 *
 * The count is what the frame-asking test reads: a toolkit that never asks would need a loop spinning at the display's
 * rate to be seen at all, which is the cost the whole host move exists to avoid.
 */
internal class FakePlatform : Platform {

    var invalidations: Int = 0
        private set

    override val main: CoroutineDispatcher = Dispatchers.Unconfined

    override fun onMain(): Boolean = true

    /** One screen, so anything that places a window has somewhere to place it. */
    override fun displays(): List<Display> = listOf(
        Display(id = 1L, name = "stand", bounds = SCREEN, workArea = SCREEN, scale = 1f, primary = true),
    )

    override fun listen(listener: PlatformListener): PlatformSubscription = PlatformSubscription {}

    override fun onFrame(listener: FrameListener): PlatformSubscription = PlatformSubscription {}

    override fun invalidate() {
        invalidations++
    }

    override fun run() = Unit

    override fun stop() = Unit
}

/** The one screen a stand-in platform has, big enough that nothing is placed off it. */
private val SCREEN = ScreenRect(0, 0, 1920, 1080)
