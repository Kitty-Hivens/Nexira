package hivens.ui.chrome

import hivens.widget.api.WindowCapabilities
import androidx.compose.runtime.compositionLocalOf

/**
 * The launcher window's [WindowCapabilities]. [WindowCapabilities.Everything] by
 * default, which is what a preview outside a window and a platform without a
 * frame of its own both want: neither has a frame for it to gate.
 */
val LocalWindowCapabilities = compositionLocalOf { WindowCapabilities.Everything }

/**
 * Whether the window manager lets the launcher draw its own frame at all, decided
 * once when the window is created, since `undecorated` cannot change after that.
 * True by default for the same reason as [LocalWindowCapabilities].
 */
val LocalCustomChromeAvailable = compositionLocalOf { true }
