package dev.hivens.ui.chrome

import dev.hivens.window.api.WindowChrome
import dev.hivens.app.information.api.AppInformation
import dev.hivens.i18n.api.Strings
import dev.hivens.widget.model.Frame
import dev.hivens.window.RESTORE_WINDOW_SIZE
import dev.hivens.window.WindowSize
import dev.hivens.window.api.WindowAllows

// What a desktop window makes of the frame its composition asks for, in pixels, which is what the window contract
// reports. An axis the frame says nothing of is the window's own.

/** The size the window has while it is not maximised. */
val Frame.size: WindowSize
    get() = WindowSize(width.takeIf { it > 0 } ?: RESTORE_WINDOW_SIZE.width, height.takeIf { it > 0 } ?: RESTORE_WINDOW_SIZE.height)

/** The least the window may be made, or null where the frame names none. */
val Frame.minimum: WindowSize?
    get() = WindowSize(minWidth.coerceAtLeast(0), minHeight.coerceAtLeast(0)).takeIf { it.width > 0 || it.height > 0 }

/** The window's title: the launcher's own words for it where they have some, the title as written otherwise, the launcher's name where there is none. */
fun Frame.titleIn(strings: Strings): String = if (title.isBlank()) AppInformation.found.name else strings.text(title)

/** What the window lets the person do, as the window's frame and its window manager are told it. */
val Frame.allows: WindowAllows
    get() = WindowAllows(resizable = resizable, maximizable = maximizable, minimizable = minimizable)

/** Who draws the window's frame. */
val Frame.drawnBy: WindowChrome
    get() = if (systemChrome) WindowChrome.System else WindowChrome.Own
