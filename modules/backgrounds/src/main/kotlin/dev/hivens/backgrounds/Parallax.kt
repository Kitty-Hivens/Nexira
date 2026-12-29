package dev.hivens.backgrounds

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import dev.hivens.background.api.ScaleMode
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch

/** The extra scale that gives the parallax its room. */
internal fun parallaxScaleFor(intensity: Float): Float = 1f + intensity * 0.15f

/**
 * How far from the middle the wallpaper is pulled by a normalized (0..1) mouse position, as
 * a share of the room it has on each axis: half a window from the middle is the whole share.
 */
internal fun parallaxShareFor(mouse: Offset): Offset = Offset(0.5f - mouse.x, 0.5f - mouse.y)

/**
 * The pixels a [share] of the room comes to across [span] px of an axis at [intensity].
 *
 * A share of the window and not a fixed count of pixels: the room the headroom scale leaves
 * is itself a share of the window, so eighty pixels per unit of intensity was most of that
 * room on a small window and a fifth of it on a wide one. Measured across a 2545 px window,
 * the whole travel came to seventeen pixels, which is not movement anybody sees.
 *
 * It stops short of the room it has by a tenth, so a rounding cannot bring the edge of the
 * picture into the window.
 */
internal fun parallaxTranslationFor(share: Float, intensity: Float, span: Float): Float =
    share * (parallaxScaleFor(intensity) - 1f) * span * SHORT_OF_THE_EDGE

private const val SHORT_OF_THE_EDGE = 0.9f

/** The saturation's filter: -1 is grey, 0 is none, +1 is oversaturated. */
internal fun bgSaturationFilter(saturation: Float): ColorFilter? =
    saturation.takeIf { it != 0f }?.let {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1f + it) })
    }

internal fun bgContentScale(mode: ScaleMode): ContentScale = when (mode) {
    ScaleMode.COVER    -> ContentScale.Crop
    ScaleMode.CONTAIN  -> ContentScale.Fit
    ScaleMode.STRETCH  -> ContentScale.FillBounds
    ScaleMode.ORIGINAL -> ContentScale.None
    ScaleMode.TILE     -> ContentScale.None
}

internal fun bgAlignment(alignX: Float, alignY: Float): Alignment =
    Alignment { size, space, _ ->
        IntOffset(
            ((space.width - size.width) * alignX).toInt(),
            ((space.height - size.height) * alignY).toInt(),
        )
    }

internal class ParallaxOffset(val x: Animatable<Float, AnimationVector1D>, val y: Animatable<Float, AnimationVector1D>)

/**
 * The parallax translation, animated off-composition. Null when parallax is off.
 *
 * Parallax is a view transform over pixels that are already drawn, and
 * [graphicsLayer] applies it at composite time for free. What was not free was
 * asking the pointer for its position in the composable body: that is a snapshot
 * read during composition, so every mouse move recomposed this whole subtree, the
 * video player included. The spring runs in a coroutine now and the value is read
 * only where it is used.
 */
@Composable
internal fun rememberParallaxOffset(mouse: () -> Offset, intensity: Float): ParallaxOffset? {
    if (intensity <= 0f) return null
    val latestMouse by rememberUpdatedState(mouse)
    val offset = remember { ParallaxOffset(Animatable(0f), Animatable(0f)) }
    LaunchedEffect(intensity) {
        snapshotFlow { parallaxShareFor(latestMouse()) }
            // Each target is launched, not awaited. Animatable retargets through its
            // own mutex: the running animation is cancelled by the next animateTo and
            // the next one continues from the current value AND velocity.
            //
            // collectLatest here instead cancelled the whole coroutine on every
            // emission, and a moving pointer emits once a frame, so the spring was
            // cancelled before it was ever handed a frame and the offset stayed at
            // zero for as long as the pointer kept moving. It only travelled once the
            // pointer stopped, which is the opposite of what parallax is.
            .collect { target ->
                @Suppress("SuspiciousImplicitCoroutineScopeReceiverAccess")
                launch { offset.x.animateTo(target.x, PARALLAX_SPRING) }
                @Suppress("SuspiciousImplicitCoroutineScopeReceiverAccess")
                launch { offset.y.animateTo(target.y, PARALLAX_SPRING) }
            }
    }
    return offset
}

/**
 * How the wallpaper follows the pointer: about a quarter of a second to arrive, so it moves
 * while the hand is still moving. At a fifth of this stiffness it took a second, and a
 * second's ease chasing a target that moves every frame never resolved into a stroke the eye
 * could follow: the only movement anybody saw was the return after the pointer left the
 * window, which is the one case where the target moves the whole way in one step.
 */
private val PARALLAX_SPRING = spring<Float>(stiffness = 250f, dampingRatio = 0.8f)
