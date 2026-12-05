package dev.hivens.ui

import dev.hivens.i18n.api.Strings
import dev.hivens.platform.api.Platform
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
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO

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
 * The record is converted from the units the old toolkit kept it in, which were the window's size divided by the
 * screen's scale. Converted against the screen the window would open on rather than the one it was saved on, which
 * is the best that can be done with a record that never said: the two are the same screen for almost everybody, and
 * the frame is pulled back onto a screen afterwards either way.
 */
internal fun openingOf(pre: GuiBootstrap.PreBoot, frame: Frame, platform: Platform): OpeningFrame {
    val screens = runCatching { platform.displays() }
        .onFailure { log.warn("The system said nothing about its screens, the window opens where the document asks", it) }
        .getOrDefault(emptyList())
    val primary = screens.firstOrNull { it.primary } ?: screens.firstOrNull()
    val area = primary?.workArea ?: ScreenRect(0, 0, frame.size.width, frame.size.height)
    return openingFrame(
        saved = SavedWindow.read(pre.core.initialPaths.dataDir)?.inPixels(primary?.scale ?: 1f),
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
 * would name whatever decodes it. ImageIO does the decoding, which is imaging and not windowing, so it stays.
 */
private fun launcherIcon(): WindowIcon? = runCatching {
    val bytes = runBlocking { Res.readBytes(ICON) }
    val image = ByteArrayInputStream(bytes).use(ImageIO::read) ?: return@runCatching null
    val argb = IntArray(image.width * image.height)
    // Through a copy in a known layout, because a PNG decodes into whatever type suits it and reading the raster of
    // one in another layout gives the colours in the wrong order rather than failing.
    val known = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_ARGB)
    known.createGraphics().also { it.drawImage(image, 0, 0, null) }.dispose()
    known.getRGB(0, 0, image.width, image.height, argb, 0, image.width)
    WindowIcon(image.width, image.height, argb)
}.onFailure { log.warn("The launcher's own icon could not be read, the desktop shows its own", it) }.getOrNull()

private const val ICON = "drawable/icon.png"

private val log = LoggerFactory.getLogger("MainWindow")
