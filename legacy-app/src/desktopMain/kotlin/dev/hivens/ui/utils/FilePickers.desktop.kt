package dev.hivens.ui.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.hivens.ui.chrome.LocalComposeWindow
import dev.hivens.ui.host.HostWindow
import io.github.vinceglb.filekit.dialogs.FileKitDialogParent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings

/**
 * Dialogs that name the launcher window as their owner.
 *
 * An ownerless Win32 IFileDialog is a top-level window in its own right: it gets its own taskbar button and its
 * z-order is not tied to the launcher, so over a maximized window it can open behind it. Nothing is logged and nothing
 * moves on screen, which reads as a button that does nothing. The XDG portal needs the parent for the same reason, and
 * both take the AWT window the shell publishes through [LocalComposeWindow].
 */
@Composable
internal actual fun rememberFileDialogOwner(host: HostWindow?): FileDialogOwner {
    val window = LocalComposeWindow.current
    return remember(window, host) {
        FileDialogOwner { title ->
            // A window that is not displayable has no native handle to hand over, and FileKit reads that handle
            // rather than falling back, so it is asked when the dialog opens.
            val parent = window?.takeIf { it.isDisplayable }?.let(FileKitDialogParent::awt)
            FileDialogSettings(FileKitDialogSettings(title = title, parent = parent), host)
        }
    }
}
