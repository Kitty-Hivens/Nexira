package dev.hivens.ui

import dev.hivens.i18n.api.Strings
import dev.hivens.raster.api.Rasters
import dev.hivens.raster.api.toArgb
import dev.hivens.platform.api.Display
import dev.hivens.platform.api.ScreenRect
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.ui.bootstrap.GuiBootstrap
import dev.hivens.ui.chrome.OPENING_FLOOR
import dev.hivens.ui.chrome.allows
import dev.hivens.ui.chrome.size
import dev.hivens.ui.chrome.titleIn
import dev.hivens.ui.generated.resources.Res
import dev.hivens.widget.model.Frame
import dev.hivens.window.OpeningFrame
import dev.hivens.window.SavedWindow
import dev.hivens.window.api.WindowChrome
import dev.hivens.window.api.WindowIcon
import dev.hivens.window.api.WindowSpec
import dev.hivens.window.api.WindowSurface
import dev.hivens.window.openingFrame
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory

/**
 * What the launcher's main window is asked for, worked out before it is opened.
 *
 * Everything here has to be settled at creation time and never after: a frame cannot be put on a window or taken off
 * it without the window flashing, nor can a window be told later what kind of graphics surface it carries. So the
 * document's frame is read off the disk the way the store reads it, before the store exists.
 */
internal fun mainWindowSpec(
    frame: Frame,
    opening: OpeningFrame,
    ownFrame: Boolean,
    words: Strings,
    surface: WindowSurface,
): WindowSpec =
    WindowSpec(
        title = frame.titleIn(words),
        width = opening.bounds.width,
        height = opening.bounds.height,
        x = opening.bounds.x,
        y = opening.bounds.y,
        minWidth = frame.minWidth.coerceAtLeast(0),
        minHeight = frame.minHeight.coerceAtLeast(0),
        allows = frame.allows,
        chrome = if (ownFrame) WindowChrome.None else WindowChrome.System,
        visibility = if (opening.maximized) WindowVisibility.Maximized else WindowVisibility.Normal,
        surface = surface,
        icon = launcherIcon(),
    )

/**
 * Where the window opens: as it was left, or as the document asks on a first run.
 *
 * Every number here is in the DESKTOP's own units, which is the one space they can all be in: the work areas are,
 * the position is, and the document's own size is an apparent size rather than a count of pixels. A size in pixels
 * mixed in among them would be clamped against a work area it does not share a space with, and on a dense screen
 * would open a window the screen's scale too large.
 */
internal fun openingOf(pre: GuiBootstrap.PreBoot, frame: Frame, screens: List<Display>): OpeningFrame {
    val primary = screens.firstOrNull { it.primary } ?: screens.firstOrNull()
    val area = primary?.workArea ?: ScreenRect(0, 0, frame.size.width, frame.size.height)
    return openingFrame(
        saved = SavedWindow.read(pre.core.initialPaths.dataDir),
        workAreas = screens.map { it.workArea },
        primary = area,
        restore = frame.size,
        floor = OPENING_FLOOR,
        // Every window manager is asked now. It used to be asked only where the X server said the window manager
        // declared what it allows, because an undecorated AWT window elsewhere ignored its own fullscreen state.
        placeable = true,
        firstMaximized = frame.opensMaximized,
    )
}

/**
 * The picture the desktop shows for the launcher, as pixels.
 *
 * Decoded here rather than drawn, because a window takes pixels and nothing else: a contract that took an image type
 * would name whatever decodes it. The raster codec the assembly carries decodes it. With none, the desktop shows its
 * own icon.
 */
private fun launcherIcon(): WindowIcon? = runCatching {
    val codec = Rasters.found ?: return@runCatching null
    val raster = codec.decode(runBlocking { Res.readBytes(ICON) }) ?: return@runCatching null
    WindowIcon(raster.width, raster.height, raster.toArgb())
}.onFailure { log.warn("The launcher's own icon could not be read, the desktop shows its own", it) }.getOrNull()

private const val ICON = "drawable/icon.png"

private val log = LoggerFactory.getLogger("MainWindow")
