package dev.hivens.media.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterSize
import dev.hivens.raster.image.toImageBitmap
import dev.hivens.video.api.Video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * The colours of the picture on what it does not cover: a few dozen pixels of it, softened and drawn over the whole of the
 * bounds. They follow the picture a few times a second and drift to it, so a cut of the video does not flash the room.
 * Nothing where the picture of [size] covers everything.
 */
@Composable
internal fun Ambient(video: Video, size: RasterSize?, running: Boolean, modifier: Modifier) {
    if (size == null) return
    BoxWithConstraints(modifier) {
        val covered = constraints.maxWidth.toFloat() / constraints.maxHeight.coerceAtLeast(1) / (size.width.toFloat() / size.height)
        if (abs(covered - 1f) < BARE) return@BoxWithConstraints
        var light by remember(video) { mutableStateOf<ImageBitmap?>(null) }
        LaunchedEffect(video, running) {
            var shown: Raster? = null
            // A picture that stands is reached and then left alone.
            var left = if (running) Int.MAX_VALUE else STILL_STEPS
            while (left-- > 0) {
                val next = video.glance(EDGE)
                if (next != null) {
                    val mixed = withContext(Dispatchers.Default) { drifted(shown, softened(next)) }
                    shown = mixed
                    light = mixed.toImageBitmap()
                }
                delay(STEP_MS)
            }
        }
        light?.let {
            Image(it, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, alpha = DIM, filterQuality = FilterQuality.High)
        }
    }
}

/** [to] a part of the way from [from], which is what makes the light follow and not jump. */
internal fun drifted(from: Raster?, to: Raster): Raster {
    if (from == null || from.size != to.size) return to
    return Raster(to.width, to.height, ByteArray(to.pixels.size) { i ->
        val a = from.pixels[i].toInt() and 0xFF
        val b = to.pixels[i].toInt() and 0xFF
        // Away from zero, or the last few steps would never be made.
        val step = (b - a) * DRIFT
        (a + if (step > 0) ceil(step).toInt() else floor(step).toInt()).toByte()
    })
}

/** Each pixel the mean of its neighbours, [PASSES] times over, so that nothing of the picture is made out in it. */
internal fun softened(raster: Raster): Raster {
    var from = raster.pixels
    repeat(PASSES) {
        val out = ByteArray(from.size)
        for (y in 0 until raster.height) {
            for (x in 0 until raster.width) {
                for (c in 0..3) {
                    var sum = 0
                    for (dy in -1..1) for (dx in -1..1) {
                        val nx = (x + dx).coerceIn(0, raster.width - 1)
                        val ny = (y + dy).coerceIn(0, raster.height - 1)
                        sum += from[(ny * raster.width + nx) * 4 + c].toInt() and 0xFF
                    }
                    out[(y * raster.width + x) * 4 + c] = (sum / 9).toByte()
                }
            }
        }
        from = out
    }
    return Raster(raster.width, raster.height, from)
}

/** How far the two shapes may differ and still be one: a line of a pixel or two at the edge is no place for light. */
private const val BARE = 0.01f
private const val EDGE = 32
private const val PASSES = 3
private const val DRIFT = 0.3f
private const val DIM = 0.45f
private const val STEP_MS = 160L
private const val STILL_STEPS = 14
