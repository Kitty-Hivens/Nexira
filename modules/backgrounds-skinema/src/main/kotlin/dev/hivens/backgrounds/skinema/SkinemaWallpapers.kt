package dev.hivens.backgrounds.skinema

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import dev.hivens.audio.skinema.SkinemaGate
import dev.hivens.background.api.WallpaperMedia
import dev.hivens.background.api.WallpaperScene
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterSize
import dev.hivens.raster.api.Rasters
import dev.hivens.raster.image.toImageBitmap
import dev.hivens.skinema.libav.VideoDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

/** Every wallpaper skinema's decoder reads. */
internal object SkinemaWallpapers : WallpaperMedia {
    override val id: String = "skinema"
    override val label: String = "backgrounds.skinema.name"

    override fun reads(file: Path): Boolean = motionOf(file) != Motion.None

    @Composable
    override fun rememberPainter(scene: WallpaperScene): Painter? {
        var motion by remember(scene.file) { mutableStateOf<Motion?>(null) }
        LaunchedEffect(scene.file) { motion = withContext(Dispatchers.IO) { motionOf(scene.file) } }
        return when (motion) {
            Motion.Moves -> rememberClipPainter(scene)
            Motion.Stands -> rememberStillPainter(scene)
            Motion.None -> {
                LaunchedEffect(scene.file) { scene.failed() }
                null
            }
            null -> null
        }
    }

    override suspend fun fitted(file: Path, maxHeight: Int, folder: Path): Path =
        if (withContext(Dispatchers.IO) { motionOf(file) } == Motion.Moves) fittedVideo(file, maxHeight, folder) else file
}

/** What the decoder finds in a file. */
internal enum class Motion {
    /** It reads none of it. */
    None,

    /** One frame: a picture in a format the picture codec has not. No player is held for it. */
    Stands,

    Moves,
}

private val log = LoggerFactory.getLogger(SkinemaWallpapers::class.java)

/** By path and the time of the last change, since every asker opens the file anew. */
private val known = ConcurrentHashMap<Pair<Path, Long>, Motion>()

/** Blocks. The frames are counted and not converted. */
internal fun motionOf(file: Path): Motion {
    if (!SkinemaGate.enabled) return Motion.None
    val changed = runCatching { Files.getLastModifiedTime(file).toMillis() }.getOrNull() ?: return Motion.None
    return known.getOrPut(file to changed) {
        try {
            VideoDecoder.open(file).use { decoder ->
                when {
                    decoder.nextFrame(convert = false) == null -> Motion.None
                    decoder.nextFrame(convert = false) == null -> Motion.Stands
                    else -> Motion.Moves
                }
            }
        } catch (e: Exception) {
            log.debug("No decoder reads {}", file, e)
            Motion.None
        } catch (e: LinkageError) {
            // Natives that do not load fail as an Error, and there is nothing to play with then.
            log.warn("The decoder does not load", e)
            Motion.None
        }
    }
}

@Composable
private fun rememberStillPainter(scene: WallpaperScene): Painter? {
    var painter by remember(scene.file) { mutableStateOf<Painter?>(null) }
    LaunchedEffect(scene.file, scene.maxHeight) {
        painter = withContext(Dispatchers.IO) {
            stillOf(scene.file, scene.maxHeight)?.let { raster ->
                scene.pictured(raster.pixels, raster.width, raster.height)
                BitmapPainter(raster.toImageBitmap())
            }
        }
        if (painter == null) scene.failed()
    }
    return painter
}

/** The one picture in [file], no taller than [maxHeight] where that is known. Blocks. */
internal fun stillOf(file: Path, maxHeight: Int): Raster? {
    val frame = try {
        VideoDecoder.open(file).use { it.nextFrame() } ?: return null
    } catch (e: Exception) {
        log.error("The wallpaper {} could not be decoded", file, e)
        return null
    }
    val raster = Raster(frame.width, frame.height, frame.rgba.copyOf(frame.width * frame.height * 4))
    if (maxHeight <= 0 || raster.height <= maxHeight) return raster
    val width = (raster.width.toLong() * maxHeight / raster.height).toInt().coerceAtLeast(1)
    return Rasters.found?.scaled(raster, RasterSize(width, maxHeight)) ?: raster
}
