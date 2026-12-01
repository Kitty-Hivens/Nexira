package hivens.ui.background

import hivens.background.api.BackgroundSettings
import java.io.File

/**
 * The custom background can actually be drawn: it is enabled, has a path, and the
 * file still exists. Gate transparency / "show the wallpaper" on this rather than
 * [BackgroundSettings.enabled] alone -- a deleted image left the app transparent
 * over a blank (white) window.
 */
fun BackgroundSettings.hasUsableImage(): Boolean {
    val path = imagePath
    return enabled && !path.isNullOrBlank() && File(path).exists()
}
