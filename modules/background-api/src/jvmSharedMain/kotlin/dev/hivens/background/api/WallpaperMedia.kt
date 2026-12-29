package dev.hivens.background.api

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.painter.Painter
import dev.hivens.module.api.ModuleContribution
import java.nio.file.Path

/**
 * What draws a wallpaper the picture codec does not: a video, an animation, a picture in a format of its own. A kind of
 * contribution the backgrounds module takes, and the first that [reads] a file draws it. Without one an animated picture is
 * its first frame, and a video is not drawn.
 */
interface WallpaperMedia : ModuleContribution {
    /** Whether it draws [file]. Asked off the thread that draws, for a file the picture codec does not read or one with more than one frame. */
    fun reads(file: Path): Boolean

    /**
     * The wallpaper to draw, or null until there is something of it and where it fails, which [WallpaperScene.failed] is told.
     * The effects, the scale and the parallax are put on it by the caller.
     */
    @Composable
    fun rememberPainter(scene: WallpaperScene): Painter?

    /**
     * A copy of [file] no taller than [maxHeight], made in [folder] under any name, or [file] itself where it fits or cannot
     * be made smaller. May take minutes and is cancelled by the person. The caller clears [folder] of what is not in use.
     */
    suspend fun fitted(file: Path, maxHeight: Int, folder: Path): Path = file
}

/** What a [WallpaperMedia] draws, and what it tells of it. */
class WallpaperScene(
    val file: Path,
    /** The speed, the loop, the decoding and the sound are its to follow. */
    val settings: BackgroundSettings,
    /** Whether anybody can see the window. */
    val seen: Boolean,
    /** The tallest screen in pixels, 0 where it is not known. */
    val maxHeight: Int,
    /** Keeps a volume set somewhere else than in the settings, from a player. */
    val keepVolume: (Float) -> Unit,
    /** Told the first picture's pixels once, straight RGBA with no padding, for the colours of the theme. On any thread. */
    val pictured: (rgba: ByteArray, width: Int, height: Int) -> Unit,
    /** Told that the file gives nothing to draw after all, so whoever chose it learns of it. On any thread. */
    val failed: () -> Unit,
)

/**
 * What moves the wallpaper besides the pointer, the tilt of a phone. A kind of contribution the backgrounds module takes. The
 * shift is a share of the room the parallax has, within half of it either way, read where the wallpaper is drawn.
 */
interface WallpaperSway : ModuleContribution {
    /** The shift, [Offset.Zero] while not [on]. Nothing is listened to then. */
    @Composable
    fun rememberSway(on: Boolean): () -> Offset
}
