package dev.hivens.ui.skin3d

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

// Hoisted state for SkinView3D: orbit angles plus the pose playback head.
// External surfaces drive the character through this (the login scene turns
// it away while a password field is focused; the profile hero plays an idle
// cycle) without touching the view's internals. Animation lives ONLY here --
// one source of truth -- and the view owns the clock that feeds it.

// Pitch clamp so the model never flips fully upside down on a vertical drag.
private const val PITCH_LIMIT = 1.2f

private val ZOOM_RANGE = 0.7f..6f

@Stable
class SkinViewState(
    initialYaw: Float = 0.5f,
    initialPitch: Float = 0.08f,
    initialAnimation: PoseSource? = null,
) {
    internal val animator = PoseAnimator(initialAnimation ?: Pose.IDENTITY.asSource())

    var yaw: Float by mutableFloatStateOf(initialYaw)

    private val pitchState = mutableFloatStateOf(initialPitch.coerceIn(-PITCH_LIMIT, PITCH_LIMIT))
    var pitch: Float
        get() = pitchState.floatValue
        set(value) { pitchState.floatValue = value.coerceIn(-PITCH_LIMIT, PITCH_LIMIT) }

    /** Whether the figure is being turned by hand right now, for a caller that shows it in the pointer. */
    var dragging: Boolean by mutableStateOf(false)
        internal set

    /** How many times larger than its frame the figure is drawn, and how far its middle is moved for that, in pixels. */
    var zoom: Float by mutableFloatStateOf(1f)
        private set
    internal var shift: Offset by mutableStateOf(Offset.Zero)
        private set

    /** What is left to zoom by, as a power of e, so that a turn of the wheel glides rather than jumps. */
    internal var gliding: Float by mutableFloatStateOf(0f)
    internal var glideTo: Offset? = null

    /** Zooms by [factor], gliding there, towards the middle or towards [at] where the view is given a place in it. */
    fun zoomBy(factor: Float, at: Offset? = null) {
        gliding += ln(factor)
        glideTo = at
    }

    /** Glides back to the whole figure. */
    fun zoomOut() = zoomBy(1f / (zoom * exp(gliding)))

    /** One step of the way, in a view whose figure stands round [middle] when it is not zoomed. */
    internal fun glide(step: Float, middle: Offset) {
        // The last step back lands a hair off the figure's own size, and a caller asking whether it is zoomed hears yes.
        val next = (zoom * exp(step)).coerceIn(ZOOM_RANGE).let { if (step == gliding && abs(it - 1f) < 0.001f) 1f else it }
        val place = glideTo ?: (middle + shift)
        // What is under the pointer stays under it. Back at its own size the figure stands where it stood.
        shift = if (next <= 1f) Offset.Zero else place - middle - (place - middle - shift) * (next / zoom)
        if (next < zoom && next > 1f) shift *= (next - 1f) / (zoom - 1f)
        zoom = next
        gliding = if (next == ZOOM_RANGE.start || next == ZOOM_RANGE.endInclusive) 0f else gliding - step
    }

    /** Pose clock, ms. The view's frame loop writes it (scaled by the motion
     *  multiplier); the draw reads it, so a pose change invalidates exactly
     *  the draw and nothing recomposes. */
    internal var timeMs: Long by mutableLongStateOf(0L)

    /** Bumped on every retarget so the view relaunches a frame loop that had
     *  stopped on a settled pose. */
    internal var animationRevision: Int by mutableIntStateOf(0)

    /** Motion scale for the scene's own clock, pushed by the view each
     *  composition. 0 = motion off: retargets snap to their end state. */
    internal var motionMultiplier: Float = 1f

    /** Whether the last drawing was the picture of a figure at rest and not the figure itself. */
    internal var pictured: Boolean = false

    /** Tween into [animation] from whatever pose is currently on screen. */
    fun play(animation: PoseSource, transitionMs: Long = 280) {
        if (motionMultiplier <= 0f) {
            animator.snapTo(animation)
        } else {
            animator.play(animation, timeMs, transitionMs)
        }
        animationRevision++
    }

    /** Set a static pose immediately, no tween. */
    fun setPose(pose: Pose) {
        animator.snapTo(pose.asSource())
        animationRevision++
    }

    /** Turn the camera to [target] yaw along the shortest arc. Snaps when the
     *  style has motion off. */
    suspend fun animateYawTo(target: Float, durationMs: Int = 450) {
        val start = yaw
        val delta = shortestArc(start, target)
        if (motionMultiplier <= 0f) {
            yaw = start + delta
            return
        }
        val duration = (durationMs * motionMultiplier).toInt().coerceAtLeast(1)
        animate(0f, 1f, animationSpec = tween(duration)) { t, _ -> yaw = start + delta * t }
    }
}

@Composable
fun rememberSkinViewState(
    initialYaw: Float = 0.5f,
    initialPitch: Float = 0.08f,
    initialAnimation: PoseSource? = null,
): SkinViewState = remember { SkinViewState(initialYaw, initialPitch, initialAnimation) }
