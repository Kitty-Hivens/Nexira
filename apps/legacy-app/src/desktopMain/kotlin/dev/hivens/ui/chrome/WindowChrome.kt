package dev.hivens.ui.chrome

import androidx.compose.runtime.staticCompositionLocalOf
import dev.hivens.window.FrameRegions
import dev.hivens.window.api.Window

/**
 * The window a widget is drawn in, reachable from under the slot renderer.
 *
 * The window itself and where its own frame is live in the shell, which opened the window, and are not reachable from
 * a widget rendered deep inside it. These carry them down, so the top bar's widgets can act on the window they are in.
 */

/** The window this is drawn in, or null outside the launcher's own window, a preview say. */
val LocalWindow = staticCompositionLocalOf<Window?> { null }

/** Where the frame this window draws for itself can be grabbed, or null for one wearing the system's. */
val LocalFrameRegions = staticCompositionLocalOf<FrameRegions?> { null }

/**
 * The window's real close path, which for the main window is hide to the tray or quit. Default no-op, so a widget
 * previewed outside a window does not crash.
 */
val LocalChromeClose = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * Takes the window off screen without ending the process, the same thing the tray hide does, reachable from a widget
 * that has no path to it.
 *
 * The launcher update needs this: the swap runs in a JVM shutdown hook, and the window is destroyed by process exit
 * rather than before it, so without a hide the launcher sits on screen not drawing for as long as the swap takes.
 */
val LocalWindowHide = staticCompositionLocalOf<() -> Unit> { {} }
