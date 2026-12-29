package dev.hivens.window

import dev.hivens.files.AtomicFiles
import dev.hivens.files.readUtf8
import dev.hivens.platform.api.ScreenRect
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.window.api.Window
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.roundToInt

/**
 * How the window was left: filling the screen or not, and the frame it had the last time it was not, which is where
 * it goes back to.
 *
 * Kept in a file of its own beside the settings rather than in them. It changes every time the window is moved, and
 * it is read before the settings service exists, so it never goes through the service's lock or its save path.
 *
 * The frame is in the DESKTOP's own units, the space positions and work areas live in, and not in pixels. There used
 * to be a flag here saying which of the two it was, written for a migration that turned out not to be needed: the
 * old toolkit's user space is the same space, so an old record needs no converting. Where that is not exactly true
 * on somebody's machine the frame is clamped to the screen it lands on anyway, which costs one start opening larger
 * than it was left and nothing after it.
 */
@Serializable
data class SavedWindow(
    val maximized: Boolean,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
) {
    val normalBounds: ScreenRect get() = ScreenRect(x, y, width, height)

    companion object {
        const val FILE = "window.json"

        private val json = Json { ignoreUnknownKeys = true }

        /** Null for a first run, and for a file that cannot be read: the window then opens as it always has. */
        fun read(dataDir: Path): SavedWindow? = runCatching {
            val file = dataDir.resolve(FILE)
            if (!Files.isRegularFile(file)) return@runCatching null
            json.decodeFromString(serializer(), readUtf8(file)).takeIf { it.width > 0 && it.height > 0 }
        }.getOrNull()

        fun write(dataDir: Path, saved: SavedWindow) {
            AtomicFiles.writeString(dataDir.resolve(FILE), json.encodeToString(serializer(), saved))
        }

        fun of(maximized: Boolean, normal: ScreenRect) =
            SavedWindow(maximized, normal.x, normal.y, normal.width, normal.height)
    }
}

/**
 * What the window opens as. [bounds] is the frame it is created with, [normal] the frame it goes back to when it
 * stops filling the screen, or null where nothing was saved and the system's own memory decides.
 */
data class OpeningFrame(val bounds: ScreenRect, val maximized: Boolean, val normal: ScreenRect?)

/**
 * Decides [OpeningFrame] from what was saved and the screens there are now.
 *
 * Under a window manager that places windows itself ([placeable] false) it opens filling [primary], whatever was
 * saved or asked for. Nothing saved opens the way [firstMaximized] says, as a window at the restore size centred on
 * [primary] where not. A saved frame is used only while its top strip, the part that is grabbed to move the window,
 * is still on some screen: a monitor unplugged since, or a resolution dropped, would otherwise bring the window back
 * where nobody can reach it. A frame that survives is shrunk to the screen it is on and pulled in until that strip is
 * reachable. One that does not falls back to the restore size, centred on [primary]. A window left filling the screen
 * opens filling the screen its normal frame is on. [floor] is what [initialWindowSize] raises a small work area to.
 */
fun openingFrame(
    saved: SavedWindow?,
    workAreas: List<ScreenRect>,
    primary: ScreenRect,
    restore: WindowSize,
    floor: WindowSize,
    placeable: Boolean,
    firstMaximized: Boolean,
): OpeningFrame {
    if (!placeable || (saved == null && firstMaximized)) {
        return OpeningFrame(maximizedFrame(primary, restore, floor), maximized = true, normal = null)
    }
    if (saved == null) return restoredBounds(primary, restore).let { OpeningFrame(it, maximized = false, normal = it) }
    val normal = fitToScreens(saved.normalBounds, workAreas) ?: restoredBounds(primary, restore)
    if (!saved.maximized) return OpeningFrame(normal, maximized = false, normal = normal)
    val area = workAreas.firstOrNull { it.contains(normal.x + normal.width / 2, normal.y + normal.height / 2) } ?: primary
    return OpeningFrame(maximizedFrame(area, restore, floor), maximized = true, normal = normal)
}

/** The frame a window filling the screen is born with: its work area, at the size [initialWindowSize] gives it. */
private fun maximizedFrame(area: ScreenRect, restore: WindowSize, floor: WindowSize): ScreenRect {
    val size = initialWindowSize(area, restore, floor)
    return ScreenRect(area.x, area.y, size.width, size.height)
}

/** How much of [a] and [b] overlap across, which is how much of a window's top strip is reachable on a screen. */
private fun overlapWidth(a: ScreenRect, b: ScreenRect): Int =
    (minOf(a.x + a.width, b.x + b.width) - maxOf(a.x, b.x)).coerceAtLeast(0)

private fun overlapHeight(a: ScreenRect, b: ScreenRect): Int =
    (minOf(a.y + a.height, b.y + b.height) - maxOf(a.y, b.y)).coerceAtLeast(0)

internal fun fitToScreens(frame: ScreenRect, workAreas: List<ScreenRect>): ScreenRect? {
    val strip = ScreenRect(frame.x, frame.y, frame.width, GRAB_STRIP)
    val area = workAreas.maxByOrNull { overlapWidth(it, strip).takeIf { w -> overlapHeight(it, strip) > 0 } ?: 0 } ?: return null
    if (overlapHeight(area, strip) <= 0 || overlapWidth(area, strip) < GRAB_MIN) return null
    val w = minOf(frame.width, area.width)
    val h = minOf(frame.height, area.height)
    val x = frame.x.coerceIn(area.x - w + GRAB_MIN, area.x + area.width - GRAB_MIN)
    val y = frame.y.coerceIn(area.y, area.y + area.height - GRAB_STRIP)
    return ScreenRect(x, y, w, h)
}

/**
 * Writes [SavedWindow] as the window changes, so the next start opens it the way it was left.
 *
 * A move, a resize or a change of state only restarts a wait of [SETTLE_MS]. The record is taken once the window has
 * stopped changing: entering and leaving the maximised state reports sizes that belong to neither, and on some
 * systems before the state itself has flipped, so a frame taken at the event could store the maximised rectangle as
 * the normal one. A window that is minimised or fullscreen, or off the desktop in a tray, never gives its frame as the
 * normal one.
 *
 * Suspends for as long as it records, and writes once more on the way out, because the process may be gone before
 * anything else runs.
 */
class WindowSessionRecorder(private val window: Window, initialNormal: ScreenRect?, private val write: (SavedWindow) -> Unit) {

    private var normal: ScreenRect? = initialNormal
    private var maximized = false

    /** The record as the window is now, or null before it has had a normal frame at all. */
    fun snapshot(): SavedWindow? {
        val now = window.state.value
        // The full screen and the taskbar are somewhere a window goes for a while, so how it stood before is what it is left as.
        if (now.visibility != WindowVisibility.Fullscreen && now.visibility != WindowVisibility.Minimized) maximized = now.maximized
        if (now.visibility == WindowVisibility.Normal && now.visible && now.width > 0 && now.height > 0) {
            // The size a window REPORTS is pixels, and what is recorded here is the frame it stood in on the
            // desktop, which is the desktop's own units: it is compared against work areas and handed back as the
            // size to open at, and both of those live in that space. The two are one number on an ordinary screen.
            // On a dense one they are not, and recording pixels meant every start asked for a window the screen's
            // scale larger than the one before, so it grew each time until a work area stopped it. Measured at
            // scale 2, where a window left at 640 by 400 came back asking for 1280 by 800.
            //
            // The density and not the scale: Windows and X11 count their desktop in pixels at every scale, and
            // dividing by 1.5 there made the window smaller at every start.
            val density = now.density.takeIf { it > 0f } ?: 1f
            normal = ScreenRect(now.x, now.y, (now.width / density).roundToInt(), (now.height / density).roundToInt())
        }
        return normal?.let { SavedWindow.of(maximized, it) }
    }

    /** Records until cancelled, then writes what the window was last. */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    suspend fun record() {
        try {
            window.state
                .map { Watched(it.x, it.y, it.width, it.height, it.visibility, it.visible) }
                .distinctUntilChanged()
                .debounce(SETTLE_MS)
                .collect { saveOff(snapshot() ?: return@collect) }
        } finally {
            // Not cancellable: this is the write that makes the next start open the window where it was left, and by
            // the time this runs the window is going. A cancelled write here is the record lost.
            snapshot()?.let { withContext(NonCancellable) { saveOff(it) } }
        }
    }

    private suspend fun saveOff(record: SavedWindow) = withContext(Dispatchers.IO) {
        runCatching { write(record) }
            .onFailure { log.warn("Could not save the window's size and position", it) }
            .let { }
    }

    /** What a change worth writing looks like. The scale and the focus change far more often and mean nothing here. */
    private data class Watched(
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int,
        val visibility: WindowVisibility,
        val visible: Boolean,
    )

    companion object {
        const val SETTLE_MS = 400L
        private val log: Logger = LoggerFactory.getLogger(WindowSessionRecorder::class.java)

        /** Records [window] into `window.json` under [dataDir]. */
        fun of(window: Window, dataDir: Path, initialNormal: ScreenRect?) =
            WindowSessionRecorder(window, initialNormal) { SavedWindow.write(dataDir, it) }
    }
}

/** How much of the window's top must stay on a screen for it to be grabbed and moved. */
private const val GRAB_STRIP = 32
private const val GRAB_MIN = 96
