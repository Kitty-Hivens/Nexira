package dev.hivens.ui.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.hivens.ui.host.HostWindow
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings

// The system picker draws its own title and has no owner window to name.
@Composable
internal actual fun rememberFileDialogOwner(host: HostWindow?): FileDialogOwner =
    remember(host) { FileDialogOwner { FileDialogSettings(FileKitDialogSettings(), host) } }
