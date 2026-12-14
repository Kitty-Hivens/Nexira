package dev.hivens.background.api

import java.io.File

/**
 * Whether the person's own picture can actually be drawn: it is on, has a path, and the file is still there. Whatever
 * shows the picture, or lets what stands over it be glass, asks this rather than [BackgroundSettings.enabled] alone, so
 * a deleted picture does not leave the window see-through over nothing.
 */
fun BackgroundSettings.hasUsableImage(): Boolean {
    val path = imagePath
    return enabled && !path.isNullOrBlank() && File(path).exists()
}
